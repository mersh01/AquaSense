import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/session.dart';
import '../../core/widgets.dart';
import 'forms.dart';
import 'portal.dart';
import 'records.dart';

class CustomerPage extends ConsumerStatefulWidget {
  const CustomerPage({super.key, required this.tab});
  final int tab;

  @override
  ConsumerState<CustomerPage> createState() => _CustomerPageState();
}

class _CustomerPageState extends ConsumerState<CustomerPage>
    with WidgetsBindingObserver {
  final _pages = <Resource, int>{};
  Timer? _poll;
  bool _refreshing = false;
  bool get _updates => widget.tab == 4;
  bool get _home => widget.tab == 0;
  bool get _support => widget.tab == 2;
  bool _canCreate(Session session) =>
      _support &&
      (session.can(Resource.requests.create!) ||
          session.can(Resource.tickets.create!));

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _startPolling();
  }

  @override
  void didUpdateWidget(CustomerPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.tab != widget.tab) {
      _pages.clear();
      _startPolling();
    }
  }

  void _startPolling() {
    _poll?.cancel();
    if (_updates) {
      _poll = Timer.periodic(const Duration(minutes: 1), (_) {
        if (ModalRoute.of(context)?.isCurrent == true) _refresh();
      });
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _startPolling();
      if (ModalRoute.of(context)?.isCurrent == true) _refresh();
    } else {
      _poll?.cancel();
    }
  }

  @override
  void dispose() {
    _poll?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  List<PageKey> _keys(Session session) {
    const bills = [Resource.invoices, Resource.payments];
    const support = [Resource.requests, Resource.tickets];
    final sources = switch (widget.tab) {
      0 => const [Resource.invoices, Resource.meters, Resource.requests],
      1 => const [Resource.meters],
      2 => support,
      3 => bills,
      _ => const [...support, ...bills],
    };
    return [
      for (final source in sources)
        if (session.can(source.read))
          (
            source,
            _pages[source] ?? 0,
            _home
                ? 1
                : _updates
                    ? 3
                    : 5
          )
    ];
  }

  Future<void> _refresh() async {
    if (_refreshing) return;
    _refreshing = true;
    final session = ref.read(sessionProvider);
    final keys = _keys(session);
    try {
      await Future.wait<Object>([
        if (_home || _canCreate(session)) ref.refresh(accountProvider.future),
        for (final key in keys) ref.refresh(pagesProvider(key).future),
      ]);
    } catch (_) {
      // Errors appear in the corresponding card; other cards remain usable.
    } finally {
      _refreshing = false;
    }
  }

  Future<void> _create(Resource source, Json account) async {
    final saved = await Navigator.push<bool>(context,
        MaterialPageRoute(builder: (_) => SubmissionForm(source, account)));
    if (!mounted || saved != true) return;
    setState(() => _pages[source] = 0);
    ref.invalidate(pagesProvider);
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
        content: Text(source == Resource.tickets
            ? 'Support ticket opened.'
            : 'Service request submitted.')));
  }

  Widget _account(Session session) {
    final state = ref.watch(accountProvider);
    return state.when(
      skipLoadingOnRefresh: false,
      loading: () => const LinearProgressIndicator(),
      error: (error, _) =>
          ErrorNotice(error, () => ref.invalidate(accountProvider)),
      data: (account) {
        final connections = records(account['connections']);
        if (_support) {
          if (connections.isEmpty) {
            return const EmptyNotice(
                'A linked service connection is needed. Contact your utility to link one.');
          }
          return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (session.can(Resource.requests.create!))
                  FilledButton.icon(
                    onPressed: () => _create(Resource.requests, account),
                    icon: const Icon(Icons.add),
                    label: const Text('Request a meter or service'),
                  ),
                if (session.can(Resource.tickets.create!))
                  OutlinedButton.icon(
                    onPressed: () => _create(Resource.tickets, account),
                    icon: const Icon(Icons.support_agent),
                    label: const Text('New support ticket'),
                  ),
              ]);
        }
        final customer = account['customer'] as Json;
        final scheme = Theme.of(context).colorScheme;
        return Card(
            color: scheme.primaryContainer,
            child: Padding(
              padding: const EdgeInsets.all(20),
              child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Icon(Icons.water_drop_outlined, size: 32),
                    const SizedBox(height: 12),
                    Text('${customer['fullName']}',
                        style: Theme.of(context).textTheme.headlineSmall),
                    Text(
                        'Customer ${customer['customerNumber']} · ${label(customer['status'])}'),
                    for (final row in records(account['accounts']))
                      Padding(
                          padding: const EdgeInsets.only(top: 10),
                          child: Text(
                              'Account ${row['accountNumber']} · ${label(row['status'])}')),
                  ]),
            ));
      },
    );
  }

  Widget _section(PageKey key) {
    final source = key.$1;
    final provider = pagesProvider(key);
    final state = ref.watch(provider);
    final title = _home
        ? switch (source) {
            Resource.invoices => 'Latest invoice',
            Resource.meters => 'First meter connection',
            _ => 'Latest service request',
          }
        : source.title;
    return SectionCard(
        title: title,
        child: state.when(
          skipLoadingOnRefresh: false,
          loading: () => const LinearProgressIndicator(),
          error: (error, _) =>
              ErrorNotice(error, () => ref.invalidate(provider)),
          data: (page) => Column(children: [
            if (page.rows.isEmpty)
              EmptyNotice('No ${source.title.toLowerCase()} here.'),
            for (final row in page.rows)
              RecordTile(source, row, update: _updates),
            if (!_home && (page.total > 1 || page.page > 0))
              Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                IconButton(
                    tooltip: 'Previous ${source.title.toLowerCase()}',
                    icon: const Icon(Icons.chevron_left),
                    onPressed: page.page == 0
                        ? null
                        : () => setState(() => _pages[source] = page.page - 1)),
                Text('${page.page + 1} / ${page.total}'),
                IconButton(
                    tooltip: 'Next ${source.title.toLowerCase()}',
                    icon: const Icon(Icons.chevron_right),
                    onPressed: page.page + 1 >= page.total
                        ? null
                        : () => setState(() => _pages[source] = page.page + 1)),
              ]),
          ]),
        ));
  }

  @override
  Widget build(BuildContext context) {
    final session = ref.watch(sessionProvider);
    if (!session.can(accountPermission)) {
      return const EmptyNotice('Customer access is not available.');
    }
    final keys = _keys(session);
    final create = _canCreate(session);
    return RefreshIndicator(
        onRefresh: _refresh,
        child: ListView(
          padding: const EdgeInsets.all(16),
          physics: const AlwaysScrollableScrollPhysics(),
          children: [
            if (_home || create) _account(session),
            if (_updates && keys.isNotEmpty)
              const Text(
                  'Current statuses by category. Updates every minute while open.'),
            if (keys.isEmpty && !create)
              const EmptyNotice(
                  'No records are available with your permissions.'),
            for (final key in keys) _section(key),
          ],
        ));
  }
}

class CustomerContactPanel extends ConsumerWidget {
  const CustomerContactPanel({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    if (!session.can(accountPermission)) return const SizedBox.shrink();
    return SectionCard(
        title: 'Utility contact details',
        child: ref.watch(accountProvider).when(
              skipLoadingOnRefresh: false,
              loading: () => const LinearProgressIndicator(),
              error: (error, _) =>
                  ErrorNotice(error, () => ref.invalidate(accountProvider)),
              data: (account) {
                final customer = account['customer'] as Json;
                return Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(
                          '${customer['fullName']} · ${customer['customerNumber']}'),
                      for (final field in ['phone', 'email', 'address'])
                        Text(
                            '${label(field)}: ${customer[field] ?? 'Not recorded'}'),
                      if (session.can(contactPermission))
                        OutlinedButton(
                            onPressed: () async {
                              final saved = await Navigator.push<bool>(
                                  context,
                                  MaterialPageRoute(
                                      builder: (_) => ContactForm(customer)));
                              if (context.mounted && saved == true) {
                                ref.invalidate(accountProvider);
                              }
                            },
                            child: const Text('Edit contact details'))
                      else
                        const Padding(
                            padding: EdgeInsets.only(top: 10),
                            child: Text(
                                'Contact your utility to change these details.')),
                      TextButton(
                          onPressed: () => ref.invalidate(accountProvider),
                          child: const Text('Refresh details')),
                    ]);
              },
            ));
  }
}
