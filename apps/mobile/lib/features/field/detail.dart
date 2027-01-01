import 'dart:async';

import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/core/widgets.dart';
import 'package:aquasense_mobile/core/i18n/i18n.dart';
import 'package:flutter/material.dart';
import 'package:uuid/uuid.dart';

import 'capture.dart';
import 'repository.dart';
import 'vault.dart';
import 'work.dart';

String label(String code) {
  if (code.isEmpty) return t('mobile.field.workOrder');
  return switch (code.toUpperCase()) {
    'ASSIGNED' => t('mobile.field.statusAssigned'),
    'IN_PROGRESS' => t('mobile.field.statusInProgress'),
    'COMPLETED' => t('mobile.field.statusCompleted'),
    'CANCELLED' => t('mobile.field.statusCancelled'),
    'SCHEDULED' => t('mobile.field.statusScheduled'),
    'DRAFTS' => t('mobile.field.statusDrafts'),
    'REJECTED' => t('mobile.field.statusRejected'),
    'SUBMITTED' => t('mobile.field.statusSubmitted'),
    'PENDING_REVIEW' => t('mobile.field.statusPending'),
    'METER_INSTALLATION' => t('mobile.portal.issueInstall'),
    'METER_REPLACEMENT' => t('mobile.portal.issueReplace'),
    'METER_READING' => t('mobile.portal.issueReading'),
    'MAINTENANCE' => t('mobile.portal.issueMaintenance'),
    'LEAK_REPORT' => t('mobile.portal.issueLeak'),
    'METER_CHECK' => t('mobile.portal.issueCheck'),
    'RECONNECTION' => t('mobile.portal.issueReconnect'),
    'OTHER' => t('mobile.portal.issueOther'),
    'LOW' => t('support.priorityLow'),
    'NORMAL' => t('support.priorityNormal'),
    'HIGH' => t('support.priorityHigh'),
    'URGENT' => t('support.priorityUrgent'),
    _ => code[0].toUpperCase() +
        code.substring(1).replaceAll('_', ' ').toLowerCase(),
  };
}

String localTime(BuildContext context, String instant) {
  final time = DateTime.tryParse(instant)?.toLocal();
  if (time == null) return t('mobile.field.timeUnavailable');
  final strings = MaterialLocalizations.of(context);
  return '${strings.formatMediumDate(time)} • ${strings.formatTimeOfDay(TimeOfDay.fromDateTime(time))}';
}

String fieldMessage(Object error) => error is ApiFailure || error is FieldIssue
    ? error.toString()
    : t('mobile.field.stepFailed');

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
        if (!await confirmAction(context, t('mobile.field.reviseTitle'),
            t('mobile.field.reviseBody'))) {
          return;
        }
        draft = draft.revise(detail!.work);
        meters = null;
        search = '';
        await _save();
      });

  Future<void> _discard() => _run(() async {
        if (!await confirmAction(context, t('mobile.field.discardTitle'),
            t('mobile.field.discardBody'))) {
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
            t('mobile.field.confirmAction', {'title': title}),
            '${t('mobile.field.sendUpdate')}${action == 'SUBMIT' ? ' ${t('mobile.field.submitValidated')}' : ''}')) {
          return;
        }
        if (!mounted) return;
        final status =
            await widget.repo.send(current.work, current.review, draft, action);
        if (!mounted) return;
        saved = false;
        notice = t('mobile.field.acknowledged', {'status': label(status)});
        await _load();
      });

  String _actionTitle(String value) => switch (value) {
        'ACCEPT' => t('mobile.field.accept'),
        'START' => t('mobile.field.start'),
        'NOTE' => t('mobile.field.note'),
        'COMPLETE' => t('mobile.field.complete'),
        'SUBMIT' => detail?.review?['status'] == 'REJECTED'
            ? t('mobile.field.resubmit')
            : t('mobile.field.submit'),
        _ => label(value),
      };

  @override
  Widget build(BuildContext context) {
    final current = detail;
    return PopScope(
        canPop: !busy && !dirty,
        child: Scaffold(
          appBar: AppBar(title: Text(t('mobile.field.workOrder')), actions: [
            IconButton(
                onPressed: busy ? null : _refresh,
                tooltip: t('mobile.field.refreshAssignment'),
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
                            t('mobile.field.leaveTitle'),
                            t('mobile.field.leaveBody'));
                        if (leave && mounted) Navigator.of(this.context).pop();
                      },
                      child: Text(t('mobile.field.leave'))),
                TextButton(
                    onPressed: busy ? null : _refresh,
                    child: Text(dirty ? t('mobile.field.retrySave') : t('mobile.field.refresh'))),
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
            SectionCard(
                child: Text(
                    t('mobile.offline.copyHint'))),
          _summary(work),
          if (review != null)
            SectionCard(
                title: t('mobile.field.review', {'status': label(review['status'])}),
                child: Text(review['reason'] ??
                    (blocked
                        ? t('mobile.field.noFurther')
                        : t('mobile.field.correct')))),
          if (changed || draft.frozen)
            SectionCard(
                title: changed ? t('mobile.field.revisionConflict') : t('mobile.field.pendingUpdate'),
                child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(changed
                          ? t('mobile.field.assignmentChanged')
                          : t('mobile.field.checkStatus')),
                      if (pending != null) Text(_actionTitle(pending)),
                      if (canRetry)
                        FilledButton(
                            onPressed: () => _send(pending),
                            child: Text(t('mobile.field.retryOriginal'))),
                      if (!blocked &&
                          (work.active || work.assigned) &&
                          !current.offline)
                        OutlinedButton(
                            onPressed: _revise,
                            child: Text(t('mobile.field.reviseCurrent'))),
                    ])),
          if (!locked || saved || draft.frozen) ...[
            KeyedSubtree(
                key: ValueKey(draft.data['operationId']),
                child: _form(work, review, locked)),
            if (dirty || saved)
              Row(children: [
                Expanded(
                    child: Text(dirty ? t('mobile.field.notSaved') : t('mobile.field.savedOnDevice'))),
                if (!dirty)
                  TextButton(
                      onPressed: _discard, child: Text(t('mobile.field.discardDraft'))),
              ]),
          ],
        ]);
  }

  Widget _summary(Work work) {
    final data = work.data;
    return SectionCard(
        title: t('mobile.field.typeStatus',
            {'type': label(work.type), 'status': label(work.status)}),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          if (data['priority'] != null)
            Text(t('mobile.field.priority', {'priority': label(data['priority'])})),
          if (data['scheduledAt'] != null)
            Text(t('mobile.field.scheduled',
                {'time': localTime(context, data['scheduledAt'])})),
          if (work.accepted)
            Text(t('mobile.field.acceptedAt',
                {'time': localTime(context, data['acceptedAt'])})),
          Text(t('mobile.field.updated',
              {'time': localTime(context, work.version)})),
          const Divider(),
          Text(work.address.isEmpty
              ? t('mobile.field.noAddress')
              : work.address),
          if (data['siteLatitude'] != null && data['siteLongitude'] != null)
            Text('${data['siteLatitude']}, ${data['siteLongitude']}'),
          if (work.address.isNotEmpty ||
              (data['siteLatitude'] != null && data['siteLongitude'] != null))
            TextButton.icon(
                onPressed: () => _run(() async {
                      if (await confirmAction(context, t('mobile.field.openMaps'),
                          t('mobile.field.shareLocation'))) {
                        await openMap(work);
                      }
                    }),
                icon: const Icon(Icons.directions),
                label: Text(t('mobile.field.directions'))),
          if (data['description'] != null) Text(data['description']),
          if (data['notes'] != null)
            Text(t('mobile.field.orderNotes', {'notes': data['notes']})),
          ExpansionTile(
              title: Text(t('mobile.field.references')),
              tilePadding: EdgeInsets.zero,
              children: [
                for (final item in {
                  'id': t('mobile.field.order'),
                  'maintenanceRequestId': t('mobile.field.request'),
                  'serviceConnectionId': t('mobile.field.connection'),
                  'deviceId': t('mobile.field.device')
                }.entries)
                  if (data[item.key] != null)
                    Text(t('mobile.field.referenceLine',
                        {'label': item.value, 'value': data[item.key]})),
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
            title: Text(t('mobile.field.requestReview')),
            value: submit,
            onChanged: locked ? null : (value) => _change('review', value)),
      if (submit && (work.active || locked))
        SectionCard(
            title: t('mobile.field.confirmSite'),
            child: CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: work.address.isNotEmpty &&
                    draft.data['confirmedAddress'] == work.address,
                title: Text(work.address.isEmpty
                    ? t('mobile.field.addressMissing')
                    : t('mobile.field.atAddress', {'address': work.address})),
                onChanged: locked || work.address.isEmpty
                    ? null
                    : (v) => _change(
                        'confirmedAddress', v == true ? work.address : null))),
      if (submit && work.active && !allowSubmit && !locked)
        SectionCard(
            child: Text(
                t('mobile.field.needPermission'))),
      if (work.meter && (work.active || locked)) _meter(work, locked),
      SectionCard(
          title: t('mobile.field.evidence'),
          child:
              Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            _text('notes', t('mobile.field.inspectionNotes'), locked, lines: 4, max: 2000),
            if (gps != null)
              Text(gps['accuracyMeters'] == null
                  ? t('mobile.field.gps',
                      {'lat': gps['latitude'], 'lng': gps['longitude']})
                  : t('mobile.field.gpsAccuracy', {
                      'lat': gps['latitude'],
                      'lng': gps['longitude'],
                      'accuracy': gps['accuracyMeters']
                    })),
            if (!locked)
              OutlinedButton.icon(
                  onPressed: _location,
                  icon: const Icon(Icons.my_location),
                  label: Text(gps == null ? t('mobile.field.captureGps') : t('mobile.field.updateGps'))),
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
                  label: Text(t('mobile.field.takePhoto'))),
          ])),
      if (!locked) ...[
        OutlinedButton.icon(
            onPressed: () => _run(() async {
                  await _save();
                  notice = t('mobile.field.draftSaved');
                }),
            icon: const Icon(Icons.save_outlined),
            label: Text(t('mobile.field.saveDraft'))),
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
      title: t('mobile.field.meterDetails'),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (work.needsUnit) ...[
          if (!locked && widget.repo.canSearch) ...[
            TextFormField(
                initialValue: search,
                maxLength: 150,
                onChanged: (text) => search = text,
                decoration:
                    InputDecoration(labelText: t('mobile.field.searchSerial'))),
            OutlinedButton.icon(
                onPressed: () => _run(() async {
                      meters = await widget.repo.meters(widget.id, search);
                    }),
                icon: const Icon(Icons.search),
                label: Text(t('mobile.field.findMeters'))),
            if (meters?.isEmpty == true)
              EmptyNotice(t('mobile.field.noMeters')),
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
              ? t('mobile.field.noMeterSelected')
              : t('mobile.field.selectedMeter', {
                  'serial': draft.text('serialNumber'),
                  'unit': draft.text('model')
                })),
        ] else
          _text('serialNumber', t('mobile.field.installedSerial'), locked, max: 150),
        const SizedBox(height: 12),
        _text('confirmSerial', t('mobile.field.reenterSerial'), locked, max: 150),
        if (work.replacement) ...[
          _text('oldReading', t('mobile.field.finalReading'), locked,
              decimal: true),
          _text('replacementReason', t('mobile.field.replaceReason'), locked,
              lines: 2, max: 1000),
        ],
        _text(
            'reading',
            work.needsUnit ? t('mobile.field.initialReading') : t('mobile.field.meterReading'),
            locked,
            decimal: true),
        if (draft.data['measuredAt'] != null)
          Text(t('mobile.field.measured',
              {'time': localTime(context, draft.data['measuredAt'])})),
      ]));
}
