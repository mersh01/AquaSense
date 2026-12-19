import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/features/field/repository.dart';
import 'package:aquasense_mobile/features/field/vault.dart';
import 'package:aquasense_mobile/features/field/work.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';

Work order([String issue = 'REPAIR']) => Work({
      'id': 'job',
      'assignedTo': 'tech',
      'status': 'IN_PROGRESS',
      'updatedAt': '2026-12-19T13:00:00.123456Z',
      'issueType': issue,
      'address': 'West service yard',
    });

FieldDraft evidence(Work work) => FieldDraft.newFor(work)
  ..data.addAll({
    'confirmedAddress': work.address,
    'notes': 'Valve inspected',
    'photos': ['one'],
    'gps': {'latitude': 9.04, 'longitude': 38.74, 'accuracyMeters': 4},
    'serialNumber': 'S002',
    'confirmSerial': 'S002',
    'unitId': 'u',
    'reading': '99999999999999.123456',
    'oldReading': '12.000001',
    'replacementReason': 'Damaged housing',
    'measuredAt': '2026-12-19T13:12:00Z',
  });

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  test(
      'accept and start require distinct order states; terminal work is read only',
      () {
    final work = order();
    work.data['status'] = 'ASSIGNED';
    expect(work.permits('ACCEPT', null), isTrue);
    expect(work.permits('START', null), isFalse);
    work.data['acceptedAt'] = work.version;
    expect(work.permits('START', null), isTrue);
    expect(work.permits('ACCEPT', null), isFalse);
    for (final status in ['CANCELLED', 'COMPLETED']) {
      work.data['status'] = status;
      for (final action in ['NOTE', 'COMPLETE', 'SUBMIT', 'ACCEPT', 'START']) {
        expect(work.permits(action, null), isFalse);
      }
    }
  });

  test(
      'specialized submissions preserve decimal strings and omit server-owned links',
      () {
    for (final issue in [
      'METER_READING',
      'METER_INSTALLATION',
      'METER_REPLACEMENT'
    ]) {
      final work = order(issue);
      final draft = evidence(work);
      expect(work.permits('COMPLETE', null), isFalse);
      draft.prepare(work, null, 'SUBMIT');
      final body = draft.payload!;
      expect(body['reading'], '99999999999999.123456');
      expect(body['expectedUpdatedAt'], work.version);
      expect(body['unitId'], work.needsUnit ? 'u' : null);
      expect(body['oldReading'], work.replacement ? '12.000001' : null);
      expect(body['replacementReason'],
          work.replacement ? 'Damaged housing' : null);
      for (final key in [
        'deviceId',
        'serviceConnectionId',
        'address',
        'action',
        'confirmSerial'
      ]) {
        expect(body.containsKey(key), isFalse);
      }
    }
    final work = order();
    final draft = evidence(work)..prepare(work, null, 'SUBMIT');
    expect(draft.payload!.containsKey('reading'), isFalse);
    expect(draft.payload!.containsKey('serialNumber'), isFalse);
  });

  test('rejects incomplete evidence, serial mismatch and imprecise input', () {
    final work = order('METER_REPLACEMENT');
    for (final key in [
      'confirmedAddress',
      'notes',
      'gps',
      'unitId',
      'confirmSerial',
      'oldReading',
      'replacementReason'
    ]) {
      final draft = evidence(work);
      draft.data.remove(key);
      expect(
          () => draft.prepare(work, null, 'SUBMIT'), throwsA(isA<FieldIssue>()),
          reason: key);
      expect(draft.frozen, isFalse);
    }
    for (final value in [
      '-1',
      '1e5',
      '1.1234567',
      '12,44',
      'NaN',
      '123456789012345'
    ]) {
      final draft = evidence(work);
      draft.data['reading'] = value;
      expect(
          () => draft.prepare(work, null, 'SUBMIT'), throwsA(isA<FieldIssue>()),
          reason: value);
    }
    final draft = evidence(work);
    draft.photos.clear();
    expect(
        () => draft.prepare(work, null, 'SUBMIT'), throwsA(isA<FieldIssue>()));
  });

  test('only rejected reviews allow another submission', () {
    final work = order();
    for (final status in [
      'APPROVED',
      'PROCESSED',
      'PENDING_REVIEW',
      'SUBMITTED',
      'UNKNOWN'
    ]) {
      expect(work.permits('SUBMIT', {'status': status}), isFalse);
    }
    expect(work.permits('SUBMIT', {'status': 'REJECTED'}), isTrue);
    expect(work.permits('COMPLETE', {'status': 'REJECTED'}), isFalse);
    expect(work.permits('COMPLETE', null), isTrue);
  });

  group('encrypted field cache and explicit synchronization', () {
    late Directory root;
    late FieldVault vault;
    late Work current;
    late FieldRepository repo;
    late List<Json> posts;
    late List<String> uploads;
    late bool timeout;
    ApiFailure? failure;
    Json? review;
    FieldVault storage(String user, String tenant) =>
        FieldVault(user, tenant, directory: () async => root);
    FieldRepository connect(FieldVault store) => FieldRepository(
          user: 'tech',
          vault: store,
          authorized: () => true,
          can: (_) => true,
          get: (path, {query}) async {
            if (failure != null) throw failure!;
            if (path == 'me/work-orders/job') return current.data;
            if (path == 'me/field-work/job') {
              return review ?? (throw const ApiFailure(404));
            }
            expect(path, 'me/work-orders');
            expect(query, {'page': 0, 'size': 20});
            return {
              'content': [current.data],
              'totalElements': 1,
              'totalPages': 1
            };
          },
          upload: (bytes) async {
            uploads.add(utf8.decode(bytes));
            return 'aquasense-file://photo-${uploads.length}';
          },
          post: (path, {data}) async {
            posts.add(jsonDecode(jsonEncode(data)) as Json);
            if (timeout) throw const ApiFailure(null);
            if (path == 'me/field-work/job/submit') {
              return {'status': 'PENDING_REVIEW'};
            }
            expect(path, 'me/work-orders/job/actions');
            return current.data;
          },
        );
    setUp(() async {
      FlutterSecureStorage.setMockInitialValues({});
      root = await Directory.systemTemp.createTemp('aquasense-field');
      vault = storage('tech', 'utility');
      current = order();
      failure = null;
      review = null;
      posts = [];
      uploads = [];
      timeout = false;
      repo = connect(vault);
      await repo.list(0, null);
      await vault.writePhoto(
          'one', Uint8List.fromList(utf8.encode('private image bytes')));
    });
    tearDown(() async {
      await root.delete(recursive: true);
    });

    test(
        'offline restart preserves drafts and photos without plaintext or automatic upload',
        () async {
      await repo.save('job', evidence(current));
      failure = const ApiFailure(null);
      final restored = connect(storage('tech', 'utility'));
      final result = await restored.detail('job');
      expect(result.offline, isTrue);
      expect(result.draft!.text('notes'), 'Valve inspected');
      expect(utf8.decode(await restored.vault.photo('one')),
          'private image bytes');
      expect((await restored.list(0, null)).drafts, {'job'});
      expect(posts, isEmpty);
      expect(uploads, isEmpty);
      for (final file in root.listSync(recursive: true).whereType<File>()) {
        final raw = latin1.decode(await file.readAsBytes());
        for (final text in [
          'West service yard',
          'Valve inspected',
          'private image bytes'
        ]) {
          expect(raw, isNot(contains(text)));
        }
      }
      for (final other in [
        storage('other', 'utility'),
        storage('tech', 'other')
      ]) {
        expect(await other.read((index) => index), isEmpty);
        await expectLater(
            other.photo('one'), throwsA(isA<FileSystemException>()));
      }
    });

    test(
        'tampering fails closed; clearing removes keys and invalidates outstanding handles',
        () async {
      final file = root
          .listSync(recursive: true)
          .whereType<File>()
          .singleWhere((f) => f.path.endsWith('photo-one'));
      final bytes = await file.readAsBytes();
      bytes[bytes.length - 1] ^= 1;
      await file.writeAsBytes(bytes);
      await expectLater(vault.photo('one'), throwsA(anything));
      final old = storage('tech', 'utility');
      await vault.clear();
      expect(root.listSync(), isEmpty);
      expect(await const FlutterSecureStorage().readAll(), isEmpty);
      await expectLater(
          old.update((data) => data['stale'] = true), throwsStateError);
      expect(root.listSync(), isEmpty);
    });

    test('acknowledged photos and operation survive lost POST response',
        () async {
      final draft = evidence(current);
      timeout = true;
      await expectLater(
          repo.send(current, null, draft, 'NOTE'), throwsA(isA<ApiFailure>()));
      expect(uploads, ['private image bytes']);
      timeout = false;
      current.data['updatedAt'] = '2026-12-19T13:13:00Z';
      final restored = connect(storage('tech', 'utility'));
      final data = await restored.detail('job');
      expect(posts, hasLength(1));
      await restored.send(data.work, null, data.draft!, 'NOTE');
      expect(posts[0], posts[1]);
      expect(posts.last['expectedUpdatedAt'], '2026-12-19T13:00:00.123456Z');
      expect(uploads, hasLength(1));
      expect(await restored.draft('job'), isNull);
      await expectLater(
          vault.photo('one'), throwsA(isA<FileSystemException>()));
    });

    test(
        'offline send and stale revision stop before upload; revision requires a new ID',
        () async {
      final draft = evidence(current);
      failure = const ApiFailure(null);
      await expectLater(repo.send(current, null, draft, 'SUBMIT'),
          throwsA(isA<ApiFailure>()));
      failure = null;
      final old = current;
      current = order();
      current.data['updatedAt'] = '2026-12-19T14:00:00Z';
      await expectLater(
          repo.send(old, null, draft, 'SUBMIT'), throwsA(isA<FieldIssue>()));
      expect(posts, isEmpty);
      expect(uploads, isEmpty);
      final saved = (await repo.draft('job'))!;
      final revised = saved.revise(current);
      expect(saved.version, old.version);
      expect(revised.version, current.version);
      expect(revised.data['operationId'], isNot(saved.data['operationId']));
      expect(revised.data['confirmedAddress'], isNull);
      expect(revised.frozen, isFalse);
    });

    test('review rechecked before upload, rejected review may be resubmitted',
        () async {
      final draft = evidence(current);
      review = {'status': 'PENDING_REVIEW'};
      await expectLater(repo.send(current, null, draft, 'SUBMIT'),
          throwsA(isA<FieldIssue>()));
      expect(uploads, isEmpty);
      review = {'status': 'REJECTED'};
      expect(
          await repo.send(current, review, draft, 'SUBMIT'), 'PENDING_REVIEW');
      expect(posts.single['photoUris'], ['aquasense-file://photo-1']);
      expect(posts.single['measuredAt'], '2026-12-19T13:12:00Z');
    });

    for (final code in [401, 403, 404]) {
      test('HTTP $code quarantines drafts instead of serving stale data',
          () async {
        final draft = evidence(current);
        failure = ApiFailure(code);
        await expectLater(repo.send(current, null, draft, 'NOTE'),
            throwsA(isA<AccessLost>()));
        failure = const ApiFailure(null);
        expect((await repo.list(0, null)).orders, isEmpty);
        await expectLater(repo.detail('job'), throwsA(isA<FieldIssue>()));
        expect(uploads, isEmpty);
        failure = null;
        expect((await repo.detail('job')).draft?.action, 'NOTE');
      });
    }

    test('wrong assignee cannot view cached order or send evidence', () async {
      final draft = evidence(current);
      current.data['assignedTo'] = 'someone-else';
      await expectLater(
          repo.send(current, null, draft, 'NOTE'), throwsA(isA<AccessLost>()));
      expect(uploads, isEmpty);
      expect(posts, isEmpty);
      await expectLater(repo.draft('job'), throwsA(isA<AccessLost>()));
    });
  });
}
