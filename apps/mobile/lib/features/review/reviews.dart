import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/i18n/i18n.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';

const _path = 'me/portal/work-reviews';
typedef _Row = Map<String, dynamic>;

class ReviewsScreen extends ConsumerStatefulWidget {
  const ReviewsScreen({super.key});
  @override
  ConsumerState<ReviewsScreen> createState() => _ReviewsState();
}

class _ReviewsState extends ConsumerState<ReviewsScreen> {
  late Future<dynamic> _request;
  int _page = 0;
  @override
  void initState() {
    super.initState();
    _load();
  }

  void _load() {
    _request = ref.read(sessionProvider).api.get(_path, query: {'page': _page});
  }

  void _refresh() => setState(_load);

  @override
  Widget build(BuildContext context) => Scaffold(
      appBar: AppBar(title: Text(t('mobile.reviews.title')), actions: [
        IconButton(
            onPressed: _refresh,
            icon: const Icon(Icons.refresh),
            tooltip: t('mobile.reviews.refresh'))
      ]),
      body: FutureBuilder(
          future: _request,
          builder: (context, snapshot) {
            if (snapshot.connectionState != ConnectionState.done) {
              return const Center(child: CircularProgressIndicator());
            }
            if (snapshot.hasError) {
              return Center(child: ErrorNotice(snapshot.error!, _refresh));
            }
            final rows = (snapshot.data['content'] as List).cast<_Row>();
            return ListView(padding: const EdgeInsets.all(16), children: [
              if (rows.isEmpty)
                EmptyNotice(t('mobile.reviews.none')),
              for (final row in rows)
                Card(
                    child: ListTile(
                        title: Text(_title(row)),
                        subtitle: Text('${_status(row)}\n${_time(row)}'),
                        trailing: const Icon(Icons.chevron_right),
                        onTap: () async {
                          await Navigator.push(
                              context,
                              MaterialPageRoute(
                                  builder: (_) => WorkEvidence(row)));
                          if (mounted) _refresh();
                        })),
              Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                TextButton(
                    onPressed: _page > 0
                        ? () {
                            _page--;
                            _refresh();
                          }
                        : null,
                    child: Text(t('mobile.field.previous'))),
                Text(t('mobile.reviews.page', {'page': _page + 1})),
                TextButton(
                    onPressed: _page + 1 < snapshot.data['totalPages']
                        ? () {
                            _page++;
                            _refresh();
                          }
                        : null,
                    child: Text(t('mobile.field.next'))),
              ]),
            ]);
          }));
}

String _title(_Row row) => switch (row['issueType'].toString().toUpperCase()) {
      'METER_INSTALLATION' => t('mobile.portal.issueInstall'),
      'METER_REPLACEMENT' => t('mobile.portal.issueReplace'),
      'METER_READING' => t('mobile.portal.issueReading'),
      'MAINTENANCE' => t('mobile.portal.issueMaintenance'),
      'LEAK_REPORT' => t('mobile.portal.issueLeak'),
      'METER_CHECK' => t('mobile.portal.issueCheck'),
      'RECONNECTION' => t('mobile.portal.issueReconnect'),
      'OTHER' => t('mobile.portal.issueOther'),
      _ => row['issueType'].toString().replaceAll('_', ' '),
    };
String _time(_Row row) =>
    DateTime.parse(row['measuredAt']).toLocal().toString().split('.').first;
String _status(_Row row) => switch (row['status']) {
      'PENDING_REVIEW' => t('mobile.reviews.needed'),
      'REJECTED' => t('mobile.reviews.returned'),
      'APPROVED' => t('mobile.reviews.approved'),
      'PROCESSED' => t('mobile.reviews.processed'),
      'SUBMITTED' => t('mobile.reviews.readingSubmitted'),
      _ => t('mobile.reviews.checkUtility'),
    };

class WorkEvidence extends ConsumerStatefulWidget {
  const WorkEvidence(this.row, {super.key});
  final Map<String, dynamic> row;
  @override
  ConsumerState<WorkEvidence> createState() => _EvidenceState();
}

class _EvidenceState extends ConsumerState<WorkEvidence> {
  final _reason = TextEditingController();
  bool _sending = false;
  String? _error;
  late final List<Future<Uint8List>> _photos;
  @override
  void initState() {
    super.initState();
    _photos = List.generate(widget.row['photoCount'], (i) => _photo(i));
  }

  Future<Uint8List> _photo(int index) => ref
      .read(sessionProvider)
      .api
      .photo('$_path/${widget.row['id']}/photos/$index');
  @override
  void dispose() {
    _reason.dispose();
    super.dispose();
  }

  Future<void> _decide(bool approve) async {
    final reason = _reason.text.trim();
    if (!approve && reason.isEmpty) {
      setState(() => _error = t('mobile.reviews.explain'));
      return;
    }
    final ok = await confirmAction(
        context,
        approve ? t('mobile.reviews.approveTitle') : t('mobile.reviews.rejectTitle'),
        approve ? t('mobile.reviews.approveBody') : reason);
    if (!ok || !mounted || _sending) return;
    setState(() {
      _sending = true;
      _error = null;
    });
    try {
      final result = await ref.read(sessionProvider).api.post(
          '$_path/${widget.row['id']}/decision',
          data: {'approve': approve, if (!approve) 'reason': reason});
      if (!mounted) return;
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(_status(result))));
      Navigator.pop(context);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _sending = false;
        _error = e is ApiFailure ? '$e' : t('mobile.reviews.refreshDecision');
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final row = widget.row;
    final canDecide =
        ref.read(sessionProvider).can('portal.request.self.create') &&
            row['status'] == 'PENDING_REVIEW';
    return Scaffold(
        appBar: AppBar(title: Text(t('mobile.reviews.details'))),
        body: ListView(padding: const EdgeInsets.all(16), children: [
          SectionCard(
              title: _title(row),
              child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(_status(row),
                        style: Theme.of(context).textTheme.titleMedium),
                    Text(_time(row)),
                    for (final entry in {
                      'serialNumber': t('mobile.reviews.meter'),
                      'model': t('mobile.reviews.model'),
                      'oldReading': t('mobile.reviews.previousMeter'),
                      'reading': t('mobile.reviews.reading'),
                      'replacementReason': t('mobile.reviews.replaceReason'),
                      'readingStatus': t('mobile.reviews.readingStatus'),
                      'notes': t('mobile.reviews.notes'),
                      'reason': t('mobile.reviews.correction'),
                    }.entries)
                      if (row[entry.key] != null)
                        Text(t('mobile.reviews.detailLine', {
                          'label': entry.value,
                          'value': row[entry.key]
                        })),
                    SelectableText(t('mobile.reviews.gps', {
                      'lat': row['latitude'],
                      'lng': row['longitude']
                    })),
                  ])),
          for (var i = 0; i < _photos.length; i++)
            SizedBox(
                height: 260,
                child: FutureBuilder<Uint8List>(
                    future: _photos[i],
                    builder: (context, snapshot) {
                      if (snapshot.hasError) {
                        return ErrorNotice(snapshot.error!,
                            () => setState(() => _photos[i] = _photo(i)));
                      }
                      if (!snapshot.hasData) {
                        return const Center(child: CircularProgressIndicator());
                      }
                      return InteractiveViewer(
                          child: Image.memory(snapshot.data!,
                              fit: BoxFit.contain,
                              semanticLabel:
                                  t('mobile.reviews.photo', {'n': i + 1}),
                              errorBuilder: (_, __, ___) =>
                                  EmptyNotice(t('mobile.reviews.cannotDisplay'))));
                    })),
          if (canDecide) ...[
            const SizedBox(height: 16),
            FilledButton(
                onPressed: _sending ? null : () => _decide(true),
                child: Text(t('mobile.reviews.approve'))),
            const SizedBox(height: 18),
            TextField(
                controller: _reason,
                maxLength: 1000,
                maxLines: 3,
                enabled: !_sending,
                decoration:
                    InputDecoration(labelText: t('mobile.reviews.rejectReason'))),
            OutlinedButton(
                onPressed: _sending ? null : () => _decide(false),
                child: Text(t('mobile.reviews.reject'))),
            if (_sending) const LinearProgressIndicator(),
            if (_error != null) EmptyNotice(_error!),
          ],
        ]));
  }
}
