import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/i18n/i18n.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';
import 'portal.dart';
import 'ticket_thread.dart';

String label(dynamic raw) {
  if (raw == null || raw == '') return t('mobile.portal.notRecorded');
  final text = raw.toString().replaceAll('_', ' ').toLowerCase();
  return '${text[0].toUpperCase()}${text.substring(1)}';
}

String _date(dynamic value) {
  if (value == null) return t('mobile.portal.notRecorded');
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
          '${connection?['connectionNumber']} · ${meter?['serialNumber'] ?? t('mobile.records.noMeter')}',
          [
            if (meter != null) label(meter['status']),
            connection?['serviceAddress']
          ].whereType<String>().join(' · '),
        ),
      Resource.invoices => (
          Icons.receipt_long_outlined,
          t('mobile.records.invoiceLine', {
            'number': row['invoiceNumber'],
            'status': label(row['status'])
          }),
          t('mobile.records.balanceDueLine', {
            'amount': _amount(row, 'balanceDue'),
            'date': _date(row['dueDate'])
          }),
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
              t('mobile.records.workLine',
                  {'status': label(row['workOrderStatus'])})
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
          row['updatedAt'] != null
              ? t('mobile.records.updated', {'date': _date(statusTime)})
              : t('mobile.records.recorded', {'date': _date(statusTime)})
      ].join('\n')),
      trailing: const Icon(Icons.chevron_right),
      onTap: () => Navigator.push(
          context,
          MaterialPageRoute<void>(
            builder: (_) => Scaffold(
              appBar: AppBar(
                  title: Text(switch (source) {
                Resource.invoices => t('mobile.records.invoice'),
                Resource.payments => t('mobile.records.payment'),
                Resource.meters => t('mobile.records.meterDetails'),
                Resource.requests => t('mobile.records.serviceRequest'),
                Resource.tickets => t('mobile.records.supportTicket'),
              })),
              body: SafeArea(
                  child: switch (source) {
                Resource.meters => _Meter(connection!, meter),
                Resource.payments =>
                  ListView(padding: const EdgeInsets.all(16), children: [
                    SectionCard(
                        title: _amount(row, 'amount'),
                        child: _Facts({
                          t('mobile.records.status'): label(row['status']),
                          t('mobile.records.provider'): row['provider'],
                          t('mobile.records.reference'): row['providerReference'],
                          t('mobile.records.received'): _date(row['receivedAt']),
                          t('mobile.records.verified'): _date(row['verifiedAt']),
                          t('mobile.records.transactionId'): row['id'],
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
                            t('mobile.records.status'): label(row['status']),
                            if (row['category'] != null)
                              t('mobile.records.category'): label(row['category']),
                            t('mobile.records.priority'): label(row['priority']),
                            t('mobile.records.description'): row['description'],
                            t('mobile.records.connectionId'):
                                row['serviceConnectionId'],
                            t('mobile.records.created'): _date(row['createdAt']),
                            t('mobile.records.lastUpdate'):
                                _date(row['updatedAt']),
                            if (row['workOrderStatus'] != null)
                              t('mobile.records.workOrder'):
                                  label(row['workOrderStatus']),
                            for (final entry in {
                              'workOrderScheduledAt': t('mobile.records.scheduled'),
                              'workOrderCompletedAt': t('mobile.records.completed'),
                              'slaResponseDueAt': t('mobile.records.responseDue'),
                              'slaResolutionDueAt':
                                  t('mobile.records.resolutionDue'),
                              'firstRespondedAt': t('mobile.records.firstResponse'),
                              'resolvedAt': t('mobile.records.resolved'),
                              'closedAt': t('mobile.records.closed'),
                            }.entries)
                              if (row[entry.key] != null)
                                entry.value: _date(row[entry.key]),
                            t('mobile.records.reference'): row['id'],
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
              t('mobile.records.balanceDue'): _amount(row, 'balanceDue'),
              t('mobile.records.issued'): _date(row['issueDate']),
              t('mobile.records.dueDate'): _date(row['dueDate']),
              t('mobile.records.measurementPeriod'): t('mobile.records.periodRange', {
                'from': _date(row['measuredFrom']),
                'to': _date(row['measuredTo'])
              }),
              t('mobile.records.billableConsumption'):
                  t('mobile.records.consumptionLine', {
                'value': row['billableConsumption'],
                'unit': row['consumptionUnit'] ?? ''
              }),
              t('mobile.records.tariff'): row['tariffName'],
            })),
        SectionCard(
            title: t('mobile.records.charges'),
            child: Column(children: [
              for (final item in records(row['items']))
                ListTile(
                    contentPadding: EdgeInsets.zero,
                    title: Text('${item['description']}'),
                    subtitle: Text(t('mobile.records.chargeLine', {
                      'quantity': item['quantity'],
                      'price': item['unitPrice'],
                      'amount': item['amount'],
                      'currency': row['currencyCode']
                    }))),
              const Divider(),
              _Facts({
                t('mobile.records.subtotal'): _amount(row, 'subtotal'),
                t('mobile.records.tax'): _amount(row, 'taxAmount'),
                t('mobile.records.total'): _amount(row, 'totalAmount'),
                t('mobile.records.paid'): _amount(row, 'paidAmount'),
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
        title: t('mobile.records.waterUse'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Wrap(spacing: 8, children: [
              for (final duration in [7, 30, 90, 365])
                ChoiceChip(
                    label: Text(t('mobile.records.days', {'count': duration})),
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
                      return EmptyNotice(t('mobile.records.meterChanged'));
                    }
                    final latest = data['latest'] as Json?;
                    final totals = data['consumption'] as Json;
                    final unit = totals['unit'] ?? '';
                    return _Facts({
                      t('mobile.records.latestRegister'): latest == null
                          ? t('mobile.records.noReading')
                          : t('mobile.records.readingLine', {
                              'value': latest['readingValue'],
                              'unit': latest['readingUnit'],
                              'date': _date(latest['measuredAt'])
                            }),
                      t('mobile.records.period'): t('mobile.records.periodRange', {
                        'from': _date(totals['measuredFrom']),
                        'to': _date(totals['measuredTo'])
                      }),
                      t('mobile.records.billableConsumption'):
                          totals['billableIntervalCount'] == 0
                              ? t('mobile.records.noIntervals')
                              : t('mobile.records.consumptionLine', {
                                  'value': totals['billableConsumption'],
                                  'unit': unit
                                }),
                      if (totals['anomalyIntervalCount'] != 0)
                        t('mobile.records.excludedVolume'):
                            t('mobile.records.consumptionLine', {
                          'value': totals['excludedAnomalyVolume'],
                          'unit': unit
                        }),
                    });
                  },
                ),
            TextButton.icon(
                onPressed: () => ref.invalidate(query),
                icon: const Icon(Icons.refresh),
                label: Text(t('mobile.records.refreshUsage'))),
          ],
        ));
  }

  @override
  Widget build(BuildContext context) {
    final meter = widget.meter;
    final connection = widget.connection;
    return ListView(padding: const EdgeInsets.all(16), children: [
      if (meter == null)
        EmptyNotice(t('mobile.records.noMeterOnConnection'))
      else ...[
        if (ref.watch(sessionProvider).can(usagePermission)) _usage(meter),
        SectionCard(
            title: '${meter['serialNumber']}',
            child: _Facts({
              t('mobile.records.meterStatus'): label(meter['status']),
              t('mobile.records.manufacturer'): meter['manufacturer'],
              t('mobile.records.model'): meter['modelName'],
              t('mobile.records.meterIdentifier'): meter['externalDeviceId'],
              t('mobile.records.installation'):
                  label(meter['installationStatus']),
              t('mobile.records.installed'): _date(meter['installedAt']),
              if (meter['installLatitude'] != null &&
                  meter['installLongitude'] != null)
                t('mobile.records.meterCoordinates'):
                    t('mobile.records.coordinates', {
                  'lat': meter['installLatitude'],
                  'lng': meter['installLongitude']
                }),
            })),
      ],
      SectionCard(
          title: t('mobile.records.connectionTitle',
              {'number': connection['connectionNumber']}),
          child: _Facts({
            t('mobile.records.connectionStatus'): label(connection['status']),
            t('mobile.records.serviceAddress'):
                connection['serviceAddress'] ?? t('mobile.portal.notRecorded'),
            if (connection['serviceLatitude'] != null &&
                connection['serviceLongitude'] != null)
              t('mobile.records.serviceCoordinates'):
                  t('mobile.records.coordinates', {
                'lat': connection['serviceLatitude'],
                'lng': connection['serviceLongitude']
              }),
          })),
    ]);
  }
}
