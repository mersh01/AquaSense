import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/session.dart';
import '../../core/widgets.dart';
import 'portal.dart';
import 'ticket_thread.dart';

String label(dynamic raw) {
  if (raw == null || raw == '') return 'Not available';
  final text = raw.toString().replaceAll('_', ' ').toLowerCase();
  return '${text[0].toUpperCase()}${text.substring(1)}';
}

String _date(dynamic value) {
  if (value == null) return 'Not recorded';
  final text = value.toString();
  // An invoice due date is a business date, not a UTC instant.
  if (!text.contains('T')) return text;
  final instant = DateTime.tryParse(text);
  return instant == null ? text : instant.toLocal().toString().substring(0, 16);
}

String _amount(Json row, String field) =>
    '${row[field] ?? '—'} ${row['currencyCode'] ?? ''}'.trim();

class RecordTile extends StatelessWidget {
  const RecordTile(this.source, this.row, {super.key, required this.update});
  final Resource source;
  final Json row;
  final bool update;

  @override
  Widget build(BuildContext context) {
    final connection = row['connection'] as Json?;
    final meter = row['meter'] as Json?;
    final (icon, title, subtitle) = switch (source) {
      Resource.meters => (
          Icons.speed,
          '${connection?['connectionNumber']} · ${meter?['serialNumber'] ?? 'No meter installed'}',
          [
            if (meter != null) label(meter['status']),
            connection?['serviceAddress']
          ].whereType<String>().join(' · '),
        ),
      Resource.invoices => (
          Icons.receipt_long_outlined,
          'Invoice ${row['invoiceNumber']} · ${label(row['status'])}',
          'Balance ${_amount(row, 'balanceDue')} · Due ${_date(row['dueDate'])}',
        ),
      Resource.payments => (
          Icons.payments_outlined,
          '${_amount(row, 'amount')} · ${label(row['status'])}',
          '${row['providerReference']} · ${_date(row['receivedAt'])}',
        ),
      Resource.requests => (
          Icons.build_outlined,
          label(row['issueType']),
          [
            label(row['status']),
            if (row['workOrderStatus'] != null)
              'Work: ${label(row['workOrderStatus'])}'
          ].join(' · '),
        ),
      Resource.tickets => (
          Icons.chat_bubble_outline,
          '${row['subject']}',
          '${row['ticketNumber']} · ${label(row['status'])}',
        ),
    };
    final statusTime = row['updatedAt'] ?? row['createdAt'];
    final showTime = statusTime != null &&
        (update || source == Resource.tickets || source == Resource.requests);
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: Icon(icon, color: Theme.of(context).colorScheme.primary),
      title: Text(title),
      subtitle: Text([
        if (subtitle.isNotEmpty) subtitle,
        if (showTime)
          '${row['updatedAt'] != null ? 'Updated' : 'Recorded'} ${_date(statusTime)}'
      ].join('\n')),
      trailing: const Icon(Icons.chevron_right),
      onTap: () => Navigator.push(
          context,
          MaterialPageRoute<void>(
            builder: (_) => Scaffold(
              appBar: AppBar(
                  title: Text(switch (source) {
                Resource.invoices => 'Invoice',
                Resource.payments => 'Payment record',
                Resource.meters => 'Meter details',
                Resource.requests => 'Service request',
                Resource.tickets => 'Support ticket',
              })),
              body: SafeArea(
                  child: switch (source) {
                Resource.meters => _Meter(connection!, meter),
                Resource.payments =>
                  ListView(padding: const EdgeInsets.all(16), children: [
                    SectionCard(
                        title: _amount(row, 'amount'),
                        child: _Facts({
                          'Status': label(row['status']),
                          'Provider': row['provider'],
                          'Reference': row['providerReference'],
                          'Received': _date(row['receivedAt']),
                          'Verified': _date(row['verifiedAt']),
                          'Transaction ID': row['id'],
                        })),
                  ]),
                _ => _Detail(source, row['id'] as String),
              }),
            ),
          )),
    );
  }
}

class _Facts extends StatelessWidget {
  const _Facts(this.fields);
  final Map<String, dynamic> fields;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final entry in fields.entries)
            if (entry.value != null)
              Padding(
                  padding: const EdgeInsets.symmetric(vertical: 6),
                  child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(entry.key,
                            style: Theme.of(context).textTheme.labelMedium),
                        SelectableText('${entry.value}',
                            style: Theme.of(context).textTheme.bodyLarge),
                      ])),
        ],
      );
}

class _Detail extends ConsumerWidget {
  const _Detail(this.source, this.id);
  final Resource source;
  final String id;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final query = detailProvider((source, id));
    return RefreshIndicator(
      onRefresh: () async {
        try {
          ref.invalidate(query);
          await ref.read(query.future);
        } catch (_) {
          // The watched provider renders the error below.
        }
      },
      child: ListView(
        padding: const EdgeInsets.all(16),
        physics: const AlwaysScrollableScrollPhysics(),
        children: [
          ref.watch(query).when(
                skipLoadingOnRefresh: false,
                loading: () => const LinearProgressIndicator(),
                error: (error, _) =>
                    ErrorNotice(error, () => ref.invalidate(query)),
                data: (row) => source == Resource.invoices
                    ? _Invoice(row)
                    : Column(children: [
                        SectionCard(
                          title: source == Resource.requests
                              ? label(row['issueType'])
                              : '${row['ticketNumber']} · ${row['subject']}',
                          child: _Facts({
                            'Status': label(row['status']),
                            if (row['category'] != null)
                              'Category': label(row['category']),
                            'Priority': label(row['priority']),
                            'Description': row['description'],
                            'Connection ID': row['serviceConnectionId'],
                            'Created': _date(row['createdAt']),
                            'Last update': _date(row['updatedAt']),
                            if (row['workOrderStatus'] != null)
                              'Work order': label(row['workOrderStatus']),
                            for (final entry in const {
                              'workOrderScheduledAt': 'Scheduled',
                              'workOrderCompletedAt': 'Completed',
                              'slaResponseDueAt': 'Response due',
                              'slaResolutionDueAt': 'Resolution due',
                              'firstRespondedAt': 'First response',
                              'resolvedAt': 'Resolved',
                              'closedAt': 'Closed',
                            }.entries)
                              if (row[entry.key] != null)
                                entry.value: _date(row[entry.key]),
                            'Reference': row['id'],
                          }),
                        ),
                        if (source == Resource.tickets)
                          TicketThread(
                              ticketId: id, status: '${row['status']}'),
                      ]),
              ),
        ],
      ),
    );
  }
}

class _Invoice extends StatelessWidget {
  const _Invoice(this.row);
  final Json row;

  @override
  Widget build(BuildContext context) => Column(children: [
        SectionCard(
            title: '${row['invoiceNumber']} · ${label(row['status'])}',
            child: _Facts({
              'Balance due': _amount(row, 'balanceDue'),
              'Issued': _date(row['issueDate']),
              'Due date': _date(row['dueDate']),
              'Measurement period':
                  '${_date(row['measuredFrom'])} – ${_date(row['measuredTo'])}',
              'Billable consumption':
                  '${row['billableConsumption']} ${row['consumptionUnit'] ?? ''}',
              'Tariff': row['tariffName'],
            })),
        SectionCard(
            title: 'Charges',
            child: Column(children: [
              for (final item in records(row['items']))
                ListTile(
                    contentPadding: EdgeInsets.zero,
                    title: Text('${item['description']}'),
                    subtitle: Text(
                        '${item['quantity']} × ${item['unitPrice']}\n${item['amount']} ${row['currencyCode']}')),
              const Divider(),
              _Facts({
                'Subtotal': _amount(row, 'subtotal'),
                'Tax': _amount(row, 'taxAmount'),
                'Total': _amount(row, 'totalAmount'),
                'Paid': _amount(row, 'paidAmount'),
              }),
            ])),
      ]);
}

class _Meter extends ConsumerStatefulWidget {
  const _Meter(this.connection, this.meter);
  final Json connection;
  final Json? meter;

  @override
  ConsumerState<_Meter> createState() => _MeterState();
}

class _MeterState extends ConsumerState<_Meter> {
  int days = 30;

  Widget _usage(Json meter) {
    final query = usageProvider((widget.connection['id'] as String, days));
    return SectionCard(
        title: 'Your water use',
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Wrap(spacing: 8, children: [
              for (final duration in [7, 30, 90, 365])
                ChoiceChip(
                    label: Text('$duration days'),
                    selected: duration == days,
                    onSelected: (_) => setState(() => days = duration)),
            ]),
            ref.watch(query).when(
                  skipLoadingOnRefresh: false,
                  loading: () => const LinearProgressIndicator(),
                  error: (error, _) =>
                      ErrorNotice(error, () => ref.invalidate(query)),
                  data: (data) {
                    if (data['installationId'] != meter['installationId']) {
                      return const EmptyNotice(
                          'The meter has changed. Return to your meters and refresh.');
                    }
                    final latest = data['latest'] as Json?;
                    final totals = data['consumption'] as Json;
                    final unit = totals['unit'] ?? '';
                    return _Facts({
                      'Latest register': latest == null
                          ? 'No eligible reading yet'
                          : '${latest['readingValue']} ${latest['readingUnit']} · ${_date(latest['measuredAt'])}',
                      'Period':
                          '${_date(totals['measuredFrom'])} – ${_date(totals['measuredTo'])}',
                      'Billable consumption':
                          totals['billableIntervalCount'] == 0
                              ? 'No billable intervals in this period'
                              : '${totals['billableConsumption']} $unit',
                      if (totals['anomalyIntervalCount'] != 0)
                        'Excluded volume':
                            '${totals['excludedAnomalyVolume']} $unit',
                    });
                  },
                ),
            TextButton.icon(
                onPressed: () => ref.invalidate(query),
                icon: const Icon(Icons.refresh),
                label: const Text('Refresh usage')),
          ],
        ));
  }

  @override
  Widget build(BuildContext context) {
    final meter = widget.meter;
    final connection = widget.connection;
    return ListView(padding: const EdgeInsets.all(16), children: [
      if (meter == null)
        const EmptyNotice('No meter installed on this connection.')
      else ...[
        if (ref.watch(sessionProvider).can(usagePermission)) _usage(meter),
        SectionCard(
            title: '${meter['serialNumber']}',
            child: _Facts({
              'Meter status': label(meter['status']),
              'Manufacturer': meter['manufacturer'],
              'Model': meter['modelName'],
              'Meter identifier': meter['externalDeviceId'],
              'Installation': label(meter['installationStatus']),
              'Installed': _date(meter['installedAt']),
              if (meter['installLatitude'] != null &&
                  meter['installLongitude'] != null)
                'Meter coordinates':
                    '${meter['installLatitude']}, ${meter['installLongitude']}',
            })),
      ],
      SectionCard(
          title: 'Connection ${connection['connectionNumber']}',
          child: _Facts({
            'Connection status': label(connection['status']),
            'Service address': connection['serviceAddress'] ?? 'Not recorded',
            if (connection['serviceLatitude'] != null &&
                connection['serviceLongitude'] != null)
              'Service coordinates':
                  '${connection['serviceLatitude']}, ${connection['serviceLongitude']}',
          })),
    ]);
  }
}
