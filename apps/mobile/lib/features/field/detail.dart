import 'dart:async';

import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/core/widgets.dart';
import 'package:flutter/material.dart';
import 'package:uuid/uuid.dart';

import 'capture.dart';
import 'repository.dart';
import 'vault.dart';
import 'work.dart';

String label(String code) {
  if (code.isEmpty) return 'Work order';
  return code[0].toUpperCase() +
      code.substring(1).replaceAll('_', ' ').toLowerCase();
}

String localTime(BuildContext context, String instant) {
  final time = DateTime.tryParse(instant)?.toLocal();
  if (time == null) return 'Time unavailable';
  final strings = MaterialLocalizations.of(context);
  return '${strings.formatMediumDate(time)} • ${strings.formatTimeOfDay(TimeOfDay.fromDateTime(time))}';
}

String fieldMessage(Object error) => error is ApiFailure || error is FieldIssue
    ? error.toString()
    : 'Could not complete this step. Check secure storage and try again.';

class OrderDetail extends StatefulWidget {
  const OrderDetail({super.key, required this.repo, required this.id});
  final FieldRepository repo;
  final String id;
  @override
  State<OrderDetail> createState() => _OrderDetailState();
}

class _OrderDetailState extends State<OrderDetail> with WidgetsBindingObserver {
  FieldDetail? detail;
  late FieldDraft draft;
  String? error;
  String? notice;
  bool busy = false;
  bool saved = false;
  bool dirty = false;
  Timer? debounce;
  int edit = 0;
  String search = '';
  List<Json>? meters;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refresh();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state != AppLifecycleState.resumed && debounce?.isActive == true) {
      unawaited(_save().catchError(_failure));
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    debounce?.cancel();
    super.dispose();
  }

  void _failure(Object e) {
    if (!mounted) return;
    setState(() {
      error = fieldMessage(e);
      if (e is AccessLost) {
        detail = null;
        dirty = false;
        debounce?.cancel();
      }
    });
  }

  Future<void> _run(Future<void> Function() operation) async {
    if (busy) return;
    FocusManager.instance.primaryFocus?.unfocus();
    setState(() {
      busy = true;
      error = null;
      notice = null;
    });
    try {
      if (dirty) await _save();
      if (mounted) await operation();
    } catch (e) {
      _failure(e);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> _load() async {
    detail = null;
    final loaded = await widget.repo.detail(widget.id);
    if (!mounted) return;
    detail = loaded;
    draft = loaded.draft ?? FieldDraft.newFor(loaded.work);
    saved = loaded.draft != null;
    meters = null;
    search = '';
    edit++;
  }

  Future<void> _refresh() => _run(_load);

  Future<void> _save() async {
    debounce?.cancel();
    final revision = edit;
    dirty = true;
    await widget.repo.save(widget.id, draft);
    if (mounted && edit == revision) {
      setState(() {
        dirty = false;
        saved = true;
      });
    }
  }

  void _change(String key, dynamic value) {
    setState(() {
      draft.data[key] = value;
      if (key == 'reading' || key == 'oldReading') {
        draft.data['measuredAt'] = DateTime.now().toUtc().toIso8601String();
      }
      dirty = true;
      edit++;
      notice = null;
      error = null;
    });
    debounce?.cancel();
    debounce = Timer(const Duration(milliseconds: 350), () async {
      try {
        await _save();
      } catch (e) {
        _failure(e);
      }
    });
  }

  Future<void> _photo() => _run(() async {
        final bytes = await capturePhoto();
        if (bytes == null || !mounted) return;
        final id = const Uuid().v4();
        await widget.repo.vault.writePhoto(id, bytes);
        draft.photos.add(id);
        await _save();
      });

  Future<void> _remove(String id) => _run(() async {
        draft.photos.remove(id);
        await _save();
        await widget.repo.vault.removePhoto(id);
      });

  Future<void> _location() => _run(() async {
        draft.data['gps'] = await capturePosition();
        await _save();
      });

  Future<void> _revise() => _run(() async {
        if (!await confirmAction(context, 'Create a revised draft?',
            'Check that the previous attempt was not accepted. A new operation will keep notes, readings and site evidence. Confirm the site and meter again.')) {
          return;
        }
        draft = draft.revise(detail!.work);
        meters = null;
        search = '';
        await _save();
      });

  Future<void> _discard() => _run(() async {
        if (!await confirmAction(context, 'Discard local draft?',
            'Delete these notes and photos from this device? This cannot undo a server update.')) {
          return;
        }
        await widget.repo.discard(widget.id, draft);
        draft = FieldDraft.newFor(detail!.work);
        saved = false;
        meters = null;
        search = '';
      });

  Future<void> _send(String action) => _run(() async {
        final current = detail!;
        final title = _actionTitle(action);
        if (!await confirmAction(
            context,
            '$title?',
            'Send this update, including any notes, location and photos, to the utility? '
                '${action == 'SUBMIT' ? 'The server will validate the submission. This does not activate a meter.' : ''}')) {
          return;
        }
        if (!mounted) return;
        final status =
            await widget.repo.send(current.work, current.review, draft, action);
        if (!mounted) return;
        saved = false;
        notice = 'Update acknowledged • ${label(status)}';
        await _load();
      });

  String _actionTitle(String value) => switch (value) {
        'ACCEPT' => 'Accept assignment',
        'START' => 'Start work',
        'NOTE' => 'Send inspection note',
        'COMPLETE' => 'Complete maintenance',
        'SUBMIT' => detail?.review?['status'] == 'REJECTED'
            ? 'Resubmit field work'
            : 'Submit field work',
        _ => label(value),
      };

  @override
  Widget build(BuildContext context) {
    final current = detail;
    return PopScope(
        canPop: !busy && !dirty,
        child: Scaffold(
          appBar: AppBar(title: const Text('Work order'), actions: [
            IconButton(
                onPressed: busy ? null : _refresh,
                tooltip: 'Refresh assignment',
                icon: const Icon(Icons.refresh)),
          ]),
          body: SafeArea(
              child: Column(children: [
            if (busy && ModalRoute.of(context)?.isCurrent == true)
              const LinearProgressIndicator(),
            if (notice != null)
              Padding(padding: const EdgeInsets.all(12), child: Text(notice!)),
            if (error != null && current != null)
              MaterialBanner(content: Text(error!), actions: [
                if (dirty && !busy)
                  TextButton(
                      onPressed: () async {
                        final leave = await confirmAction(
                            context,
                            'Leave without saving?',
                            'Recent changes could not be saved and will be lost.');
                        if (leave && mounted) Navigator.of(this.context).pop();
                      },
                      child: const Text('Leave')),
                TextButton(
                    onPressed: busy ? null : _refresh,
                    child: Text(dirty ? 'Retry save' : 'Refresh')),
              ]),
            if (current == null && error != null)
              Expanded(child: Center(child: ErrorNotice(error!, _refresh))),
            if (current != null)
              Expanded(
                  child:
                      AbsorbPointer(absorbing: busy, child: _content(current))),
          ])),
        ));
  }

  Widget _content(FieldDetail current) {
    final work = current.work;
    final review = current.review;
    final changed = draft.version != work.version;
    final blocked = review != null && review['status'] != 'REJECTED';
    final locked =
        changed || draft.frozen || blocked || !(work.active || work.assigned);
    final pending = draft.action;
    final canRetry = pending != null &&
        !blocked &&
        ((!changed && work.permits(pending, review)) ||
            (pending != 'SUBMIT' && draft.data['attempted'] == true));
    return ListView(
        padding: const EdgeInsets.fromLTRB(16, 10, 16, 32),
        children: [
          if (current.offline)
            const SectionCard(
                child: Text(
                    'Offline copy • save a draft here, then reconnect to send.')),
          _summary(work),
          if (review != null)
            SectionCard(
                title: 'Field review • ${label(review['status'])}',
                child: Text(review['reason'] ??
                    (blocked
                        ? 'No further submission is available.'
                        : 'Correct and resubmit the work.'))),
          if (changed || draft.frozen)
            SectionCard(
                title: changed ? 'Revision conflict' : 'Pending update',
                child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(changed
                          ? 'The assignment changed since this draft was started. Compare the latest information before continuing.'
                          : 'Check the current status before retrying. Nothing will send automatically.'),
                      if (pending != null) Text(_actionTitle(pending)),
                      if (canRetry)
                        FilledButton(
                            onPressed: () => _send(pending),
                            child: const Text('Retry original update')),
                      if (!blocked &&
                          (work.active || work.assigned) &&
                          !current.offline)
                        OutlinedButton(
                            onPressed: _revise,
                            child: const Text('Revise against current order')),
                    ])),
          if (!locked || saved || draft.frozen) ...[
            KeyedSubtree(
                key: ValueKey(draft.data['operationId']),
                child: _form(work, review, locked)),
            if (dirty || saved)
              Row(children: [
                Expanded(
                    child: Text(dirty ? 'Not yet saved' : 'Saved on device')),
                if (!dirty)
                  TextButton(
                      onPressed: _discard, child: const Text('Discard draft')),
              ]),
          ],
        ]);
  }

  Widget _summary(Work work) {
    final data = work.data;
    return SectionCard(
        title: '${label(work.type)} • ${label(work.status)}',
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          if (data['priority'] != null)
            Text('${label(data['priority'])} priority'),
          if (data['scheduledAt'] != null)
            Text('Scheduled ${localTime(context, data['scheduledAt'])}'),
          if (work.accepted)
            Text('Accepted ${localTime(context, data['acceptedAt'])}'),
          Text('Updated ${localTime(context, work.version)}'),
          const Divider(),
          Text(work.address.isEmpty
              ? 'No service address on file'
              : work.address),
          if (data['siteLatitude'] != null && data['siteLongitude'] != null)
            Text('${data['siteLatitude']}, ${data['siteLongitude']}'),
          if (work.address.isNotEmpty ||
              (data['siteLatitude'] != null && data['siteLongitude'] != null))
            TextButton.icon(
                onPressed: () => _run(() async {
                      if (await confirmAction(context, 'Open maps?',
                          'Share this site location with the maps app?')) {
                        await openMap(work);
                      }
                    }),
                icon: const Icon(Icons.directions),
                label: const Text('Directions')),
          if (data['description'] != null) Text(data['description']),
          if (data['notes'] != null) Text('Order notes: ${data['notes']}'),
          ExpansionTile(
              title: const Text('References'),
              tilePadding: EdgeInsets.zero,
              children: [
                for (final item in const {
                  'id': 'Order',
                  'maintenanceRequestId': 'Request',
                  'serviceConnectionId': 'Connection',
                  'deviceId': 'Device'
                }.entries)
                  if (data[item.key] != null)
                    Text('${item.value}: ${data[item.key]}'),
              ]),
        ]));
  }

  Widget _form(Work work, Json? review, bool locked) {
    final gps = draft.data['gps'] as Json?;
    final submit = work.meter ||
        review != null ||
        draft.data['review'] == true ||
        draft.action == 'SUBMIT';
    final choices = ['ACCEPT', 'START', 'NOTE', submit ? 'SUBMIT' : 'COMPLETE']
        .where((action) => work.permits(action, review));
    final allowSubmit = widget.repo.canSubmit(work);
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      if (work.active &&
          !work.meter &&
          review == null &&
          work.data['serviceConnectionId'] != null)
        SwitchListTile(
            title: const Text('Request customer review'),
            value: submit,
            onChanged: locked ? null : (value) => _change('review', value)),
      if (submit && (work.active || locked))
        SectionCard(
            title: 'Confirm the service site',
            child: CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: work.address.isNotEmpty &&
                    draft.data['confirmedAddress'] == work.address,
                title: Text(work.address.isEmpty
                    ? 'Address missing. Contact dispatch.'
                    : 'I am at ${work.address}'),
                onChanged: locked || work.address.isEmpty
                    ? null
                    : (v) => _change(
                        'confirmedAddress', v == true ? work.address : null))),
      if (submit && work.active && !allowSubmit && !locked)
        const SectionCard(
            child: Text(
                'Additional permission is needed to submit this field work. Contact dispatch.')),
      if (work.meter && (work.active || locked)) _meter(work, locked),
      SectionCard(
          title: 'Inspection & evidence',
          child:
              Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            _text('notes', 'Inspection notes', locked, lines: 4, max: 2000),
            if (gps != null)
              Text('GPS: ${gps['latitude']}, ${gps['longitude']}'
                  '${gps['accuracyMeters'] == null ? '' : ' ± ${gps['accuracyMeters']} m'}'),
            if (!locked)
              OutlinedButton.icon(
                  onPressed: _location,
                  icon: const Icon(Icons.my_location),
                  label: Text(gps == null ? 'Capture GPS' : 'Update GPS')),
            Wrap(spacing: 8, runSpacing: 8, children: [
              for (final id in draft.photos)
                PhotoTile(
                    key: ValueKey(id),
                    vault: widget.repo.vault,
                    id: id,
                    remove: locked ? null : () => _remove(id)),
            ]),
            if (!locked && widget.repo.canUpload && draft.photos.length < 8)
              OutlinedButton.icon(
                  onPressed: _photo,
                  icon: const Icon(Icons.add_a_photo_outlined),
                  label: const Text('Take photo')),
          ])),
      if (!locked) ...[
        OutlinedButton.icon(
            onPressed: () => _run(() async {
                  await _save();
                  notice = 'Draft saved on this device.';
                }),
            icon: const Icon(Icons.save_outlined),
            label: const Text('Save draft')),
        for (final action in choices)
          if ((action != 'SUBMIT' || allowSubmit) &&
              (action != 'NOTE' || !work.active || !submit))
            Padding(
                padding: const EdgeInsets.only(top: 8),
                child: FilledButton(
                    onPressed: () => _send(action),
                    child: Text(_actionTitle(action)))),
      ],
    ]);
  }

  Widget _text(String key, String title, bool locked,
          {int lines = 1, int? max, bool decimal = false}) =>
      Padding(
          padding: const EdgeInsets.only(bottom: 12),
          child: TextFormField(
            key: ValueKey(key),
            initialValue: draft.data[key],
            readOnly: locked,
            autocorrect: false,
            enableSuggestions: false,
            maxLines: lines,
            maxLength: max,
            keyboardType: decimal
                ? const TextInputType.numberWithOptions(decimal: true)
                : lines > 1
                    ? TextInputType.multiline
                    : TextInputType.text,
            decoration: InputDecoration(labelText: title),
            onChanged: (text) => _change(key, text),
          ));

  Widget _meter(Work work, bool locked) => SectionCard(
      title: 'Meter details',
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (work.needsUnit) ...[
          if (!locked && widget.repo.canSearch) ...[
            TextFormField(
                initialValue: search,
                maxLength: 150,
                onChanged: (text) => search = text,
                decoration:
                    const InputDecoration(labelText: 'Search by meter serial')),
            OutlinedButton.icon(
                onPressed: () => _run(() async {
                      meters = await widget.repo.meters(widget.id, search);
                    }),
                icon: const Icon(Icons.search),
                label: const Text('Find available meters')),
            if (meters?.isEmpty == true)
              const EmptyNotice('No matching meters.'),
            for (final meter in meters ?? <Json>[])
              ListTile(
                  title: Text(meter['serialNumber']),
                  subtitle: Text(meter['model'] ?? ''),
                  onTap: () => _run(() async {
                        draft.data['unitId'] = meter['unitId'];
                        draft.data['serialNumber'] = meter['serialNumber'];
                        draft.data['model'] = meter['model'];
                        meters = null;
                        await _save();
                      })),
          ],
          Text(draft.text('unitId').isEmpty
              ? 'No meter selected. Search requires a connection.'
              : 'Selected: ${draft.text('serialNumber')} • ${draft.text('model')}'),
        ] else
          _text('serialNumber', 'Installed meter serial', locked, max: 150),
        const SizedBox(height: 12),
        _text('confirmSerial', 'Re-enter physical serial', locked, max: 150),
        if (work.replacement) ...[
          _text('oldReading', 'Removed meter final reading', locked,
              decimal: true),
          _text('replacementReason', 'Reason for replacement', locked,
              lines: 2, max: 1000),
        ],
        _text(
            'reading',
            work.needsUnit ? 'New meter initial reading' : 'Meter reading',
            locked,
            decimal: true),
        if (draft.data['measuredAt'] != null)
          Text('Measured ${localTime(context, draft.data['measuredAt'])}'),
      ]));
}
