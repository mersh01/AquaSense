import 'dart:convert';
import 'dart:typed_data';

import 'package:aquasense_mobile/core/session.dart';

import 'vault.dart';
import 'work.dart';

typedef FieldPageData = ({
  List<Work> orders,
  int pages,
  int total,
  bool offline,
  Set<String> drafts,
  Json summary,
});
typedef FieldDetail = ({
  Work work,
  Json? review,
  FieldDraft? draft,
  bool offline,
});

class FieldRepository {
  FieldRepository({
    required this.user,
    required this.vault,
    required this.get,
    required this.post,
    required this.upload,
    required this.authorized,
    required this.can,
  });
  final String user;
  final FieldVault vault;
  final Future<dynamic> Function(String, {Map<String, dynamic>? query}) get;
  final Future<dynamic> Function(String, {Object? data}) post;
  final Future<String> Function(Uint8List) upload;
  final bool Function() authorized;
  final bool Function(String code) can;
  static const size = 20;

  bool get canUpload => can('file.upload');
  bool get canSearch => can('inventory.serial.read') && can('device.read');
  bool canSubmit(Work work) =>
      canUpload &&
      (!work.meter ||
          (work.needsUnit
              ? canSearch
              : can('device.read') && can('telemetry.manual.submit')));

  void _check() {
    vault.checkActive();
    if (!authorized()) throw const AccessLost();
  }

  // A negative authorization result must never be converted into offline
  // success. Retain encrypted drafts, inaccessible until reauthorized.
  Future<T> _guard<T>(String? id, Future<T> Function() run) async {
    try {
      _check();
      final result = await run();
      _check();
      return result;
    } on ApiFailure catch (error) {
      if (![401, 403, 404].contains(error.status)) rethrow;
      await _quarantine(error.status == 401 ? null : id);
      throw const AccessLost();
    } on AccessLost {
      await _quarantine(id);
      rethrow;
    }
  }

  Future<void> _quarantine(String? id) => vault.update((index) {
        index.removeWhere((key, _) =>
            id == null ? key.startsWith('order/') : key == 'order/$id');
      });

  Set<String> _drafts(Json index) => {
        for (final key in index.keys)
          if (key.startsWith('draft/') &&
              index.containsKey('order/${key.substring(6)}'))
            key.substring(6),
      };

  Future<FieldPageData> list(int page, String? status, {bool local = false}) =>
      _guard(null, () async {
        if (!local) {
          try {
            final result = await get('me/work-orders', query: {
              'page': page,
              'size': size,
              if (status != null) 'status': status,
            }) as Json;
            final orders =
                (result['content'] as List).cast<Json>().map(Work.new).toList();
            for (final work in orders) {
              work.verify(user);
            }
            _check();
            await vault.update((index) {
              if (status == null && page == 0 && result['totalPages'] <= 1) {
                final visible =
                    orders.map((order) => 'order/${order.id}').toSet();
                index.removeWhere((key, _) =>
                    key.startsWith('order/') && !visible.contains(key));
              }
              for (final work in orders) {
                final key = 'order/${work.id}';
                final previous = index.remove(key) as Json?;
                index[key] = {
                  'work': work.data,
                  if (previous != null &&
                      previous['work']['updatedAt'] == work.version)
                    'review': previous['review'],
                };
              }
              // Retain recent assignments plus all orders with unfinished work.
              final evictable = index.keys
                  .where((key) =>
                      key.startsWith('order/') &&
                      !index.containsKey('draft/${key.substring(6)}'))
                  .toList();
              for (final key in evictable
                  .take(evictable.length > 100 ? evictable.length - 100 : 0)) {
                index.remove(key);
              }
            });
            return (
              orders: orders,
              pages: result['totalPages'] as int,
              summary: (result['summary'] as Json?) ?? <String, dynamic>{},
              total: result['totalElements'] as int,
              offline: false,
              drafts: await vault.read(_drafts)
            );
          } on ApiFailure catch (e) {
            if (e.status != null) rethrow;
          }
        }
        return vault.read((index) {
          final drafts = _drafts(index);
          final cached = index.entries
              .where((entry) => entry.key.startsWith('order/'))
              .map((entry) => Work(entry.value['work']))
              .where((work) =>
                  (status == null || work.status == status) &&
                  (!local || drafts.contains(work.id)))
              .toList()
              .reversed
              .toList();
          for (final work in cached) {
            work.verify(user);
          }
          return (
            orders: cached.skip(page * size).take(size).toList(),
            summary: <String, dynamic>{},
            pages: (cached.length / size).ceil(),
            total: cached.length,
            offline: true,
            drafts: drafts
          );
        });
      });

  Future<FieldDetail> detail(String id, {bool requireOnline = false}) =>
      _guard(id, () async {
        final pathId = Uri.encodeComponent(id);
        try {
          final work = Work(await get('me/work-orders/$pathId') as Json);
          work.verify(user, id);
          _check();
          Json? review;
          try {
            review = await get('me/field-work/$pathId') as Json;
            if (review['status'] is! String) {
              throw const FieldIssue('Unable to verify review status.');
            }
          } on ApiFailure catch (e) {
            if (e.status != 404) rethrow;
          }
          _check();
          await vault.update((index) {
            index['order/$id'] = {'work': work.data, 'review': review};
          });
          return (
            work: work,
            review: review,
            draft: await draft(id),
            offline: false
          );
        } on ApiFailure catch (e) {
          if (e.status != null || requireOnline) rethrow;
          final entry =
              await vault.read((index) => index['order/$id'] as Json?);
          if (entry == null) {
            throw const FieldIssue(
                'No offline copy. Reconnect to open this assignment.');
          }
          final work = Work(entry['work']);
          work.verify(user, id);
          return (
            work: work,
            review: entry['review'] as Json?,
            draft: await draft(id),
            offline: true
          );
        }
      });

  Future<List<Json>> meters(String id, String query) => _guard(id, () async {
        final result = await get(
            'me/field-work/${Uri.encodeComponent(id)}/meters',
            query: {'q': query.trim()}) as List;
        return result.cast<Json>();
      });

  Future<FieldDraft?> draft(String id) => vault.read((index) {
        _check();
        if (!index.containsKey('order/$id')) throw const AccessLost();
        final value = index['draft/$id'] as Json?;
        return value == null ? null : FieldDraft.fromJson(value);
      });

  Future<void> save(String id, FieldDraft draft) {
    final snapshot = jsonDecode(jsonEncode(draft.data));
    return vault.update((index) {
      _check();
      if (!index.containsKey('order/$id')) throw const AccessLost();
      index['draft/$id'] = snapshot;
    });
  }

  Future<void> discard(String id, FieldDraft draft) async {
    await vault.update((index) {
      _check();
      index.remove('draft/$id');
    });
    for (final photo in draft.photos) {
      await vault.removePhoto(photo);
    }
  }

  /// Invoked only from a confirmed send/retry. Stage the exact request before
  /// the first network call and checkpoint every acknowledged upload.
  Future<String> send(
          Work work, Json? review, FieldDraft draft, String action) =>
      _guard(work.id, () async {
        final id = work.id;
        // Only an already attempted action may request its original receipt
        // despite a changed revision. The server checks the UUID and original
        // request before its optimistic lock. Never replay a reviewed submission.
        final receipt = draft.frozen &&
            draft.action == action &&
            action != 'SUBMIT' &&
            draft.data['attempted'] == true;
        if ((action == 'SUBMIT' && !canSubmit(work)) ||
            (draft.photos.isNotEmpty && !canUpload)) {
          throw const FieldIssue('Required field permissions are unavailable.');
        }
        if (!receipt) draft.prepare(work, review, action);
        await save(id, draft);
        final fresh = await detail(id, requireOnline: true);
        if (fresh.review != null && fresh.review!['status'] != 'REJECTED') {
          throw const FieldIssue(
              'This submission is already recorded. Refresh to see its status.');
        }
        if (!receipt) draft.check(fresh.work, fresh.review, action);
        if (action == 'SUBMIT' &&
            draft.data['confirmedAddress'] != fresh.work.address) {
          throw const FieldIssue(
              'The service address changed. Refresh and reconfirm it.');
        }
        final payload = draft.payload!;
        final uris = payload['photoUris'] as List?;
        if (uris != null) {
          for (final photo in draft.photos.skip(uris.length)) {
            final bytes = await vault.photo(photo);
            _check();
            final uri = await upload(bytes);
            if (uri.isEmpty) {
              throw const FieldIssue('Photo upload was not acknowledged.');
            }
            uris.add(uri);
            await save(id, draft);
          }
        }
        draft.data['attempted'] = true;
        await save(id, draft);
        _check();
        final encoded = Uri.encodeComponent(id);
        final result = await post(
            action == 'SUBMIT'
                ? 'me/field-work/$encoded/submit'
                : 'me/work-orders/$encoded/actions',
            data: payload) as Json;
        final status = result['status'] as String;
        if (action != 'SUBMIT') Work(result).verify(user, id);
        _check();
        await vault.update((index) {
          if (!receipt || fresh.work.version == draft.version) {
            index['order/$id'] = {
              'work': action == 'SUBMIT' ? fresh.work.data : result,
              'review': action == 'SUBMIT' ? result : fresh.review,
            };
          }
          final history = index['sync'] as List? ?? [];
          history.add({
            'order': id,
            'operationId': payload['operationId'],
            'action': action,
            'status': status,
            'at': DateTime.now().toUtc().toIso8601String()
          });
          index['sync'] = history
              .skip(history.length > 50 ? history.length - 50 : 0)
              .toList();
          index.remove('draft/$id');
        });
        for (final photo in draft.photos) {
          await vault.removePhoto(photo);
        }
        return status;
      });
}
