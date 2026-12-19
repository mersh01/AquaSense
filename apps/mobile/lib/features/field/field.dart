import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/core/widgets.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'detail.dart';
import 'repository.dart';
import 'vault.dart';
import 'work.dart';

export 'vault.dart' show clearFieldData;

final _repository = Provider.autoDispose<FieldRepository?>((ref) {
  final session = ref.watch(sessionProvider);
  final user = session.userId;
  final tenant = session.tenantId;
  bool authorized() =>
      user.isNotEmpty &&
      tenant.isNotEmpty &&
      session.userId == user &&
      session.tenantId == tenant &&
      session.roles.contains(Workspace.technician) &&
      session.workspace == Workspace.technician;
  if (!authorized()) return null;
  final api = session.api;
  return FieldRepository(
      user: user,
      vault: FieldVault(user, tenant),
      authorized: authorized,
      can: session.can,
      get: api.get,
      post: api.post,
      upload: api.upload);
});

class FieldPage extends ConsumerWidget {
  const FieldPage({super.key, required this.tab});
  final int tab;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final repo = ref.watch(_repository);
    if (repo == null) return const EmptyNotice('Technician access required.');
    return _Orders(
        key: ValueKey((repo, tab)),
        repo: repo,
        tab: tab,
        name: ref.watch(sessionProvider).fullName);
  }
}

class _Orders extends StatefulWidget {
  const _Orders(
      {super.key, required this.repo, required this.tab, required this.name});
  final FieldRepository repo;
  final int tab;
  final String name;

  @override
  State<_Orders> createState() => _OrdersState();
}

class _OrdersState extends State<_Orders> {
  int page = 0;
  String? status;
  bool drafts = false;
  late Future<FieldPageData> request;

  @override
  void initState() {
    super.initState();
    if (widget.tab == 2) status = 'IN_PROGRESS';
    request = widget.repo.list(page, status);
  }

  Future<void> _load() async {
    setState(() => request = widget.repo.list(page, status, local: drafts));
    // The FutureBuilder owns errors, including errors during pull-to-refresh.
    await request.then<void>((_) {}, onError: (Object _) {});
  }

  void _filter(String? filter) {
    drafts = filter == 'DRAFTS';
    status = drafts ? null : filter;
    page = 0;
    _load();
  }

  Future<void> _open(Work work) async {
    final repo = widget.repo;
    await Navigator.push<void>(
        context,
        MaterialPageRoute(
            builder: (context) => Consumer(builder: (context, ref, _) {
                  if (ref.watch(_repository) != repo) {
                    return const Scaffold(
                        body: SafeArea(
                            child: EmptyNotice('Field session closed.')));
                  }
                  return OrderDetail(repo: repo, id: work.id);
                })));
    if (mounted) await _load();
  }

  @override
  Widget build(BuildContext context) => FutureBuilder<FieldPageData>(
        future: request,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            return Center(
                child: ErrorNotice(fieldMessage(snapshot.error!), _load));
          }
          final result = snapshot.requireData;
          final dashboard = widget.tab == 0;
          final updates = widget.tab == 3;
          final scheme = Theme.of(context).colorScheme;
          return RefreshIndicator(
              onRefresh: _load,
              child: ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 32),
                children: [
                  if (dashboard)
                    Card(
                        color: scheme.primary,
                        child: Padding(
                          padding: const EdgeInsets.all(20),
                          child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(widget.name,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleLarge
                                        ?.copyWith(color: scheme.onPrimary)),
                                const SizedBox(height: 14),
                                Text(
                                    result.offline
                                        ? 'On this device'
                                        : 'My workload',
                                    style: TextStyle(color: scheme.onPrimary)),
                                const SizedBox(height: 6),
                                Wrap(spacing: 12, runSpacing: 8, children: [
                                  for (final value in [
                                    'ASSIGNED',
                                    'IN_PROGRESS',
                                    'COMPLETED'
                                  ])
                                    if (result.summary[value] != null)
                                      ActionChip(
                                          label: Text(
                                              '${result.summary[value]} ${label(value)}'),
                                          onPressed: () => _filter(value)),
                                  ActionChip(
                                      avatar: const Icon(Icons.edit_note),
                                      label: Text(
                                          '${result.drafts.length} drafts'),
                                      onPressed: () => _filter('DRAFTS')),
                                ]),
                              ]),
                        )),
                  if (widget.tab == 2)
                    const SectionCard(
                        title: 'Inspections & maintenance',
                        child: Text(
                            'Open an order to record site evidence, readings or a repair. Start assigned work from My tasks.')),
                  if (updates)
                    const SectionCard(
                        title: 'Assignment updates',
                        child: Text(
                            'Latest status for each assigned order. Pull down to refresh.')),
                  if (!updates)
                    SingleChildScrollView(
                        scrollDirection: Axis.horizontal,
                        child: Row(children: [
                          for (final value in <String?>[
                            null,
                            'DRAFTS',
                            'ASSIGNED',
                            'IN_PROGRESS',
                            'COMPLETED',
                            'CANCELLED',
                            'SCHEDULED'
                          ])
                            Padding(
                                padding: const EdgeInsets.only(right: 8),
                                child: ChoiceChip(
                                    label: Text(
                                        value == null ? 'All' : label(value)),
                                    selected:
                                        (drafts ? 'DRAFTS' : status) == value,
                                    onSelected: (_) => _filter(value))),
                        ])),
                  if (result.offline)
                    SectionCard(
                        child: Text(drafts
                            ? 'Saved on this device. Open a draft to review and send.'
                            : 'Offline • showing saved assignments only. No changes are sent automatically.')),
                  Row(children: [
                    Expanded(
                        child: Text(
                            '${result.total} ${updates ? 'updates' : 'orders'}',
                            style: Theme.of(context).textTheme.titleMedium)),
                    IconButton(
                        onPressed: _load,
                        icon: const Icon(Icons.refresh),
                        tooltip: 'Refresh'),
                  ]),
                  if (result.orders.isEmpty)
                    EmptyNotice(
                        drafts ? 'No saved drafts.' : 'No assignments here.'),
                  for (final work in result.orders)
                    Card(
                        child: ListTile(
                      onTap: () => _open(work),
                      contentPadding: const EdgeInsets.symmetric(
                          horizontal: 14, vertical: 8),
                      leading: CircleAvatar(
                          backgroundColor: scheme.primaryContainer,
                          child: Icon(
                              updates
                                  ? Icons.notifications_none
                                  : work.meter
                                      ? Icons.speed
                                      : Icons.build_outlined,
                              color: scheme.onPrimaryContainer)),
                      title:
                          Text('${label(work.type)} • ${label(work.status)}'),
                      subtitle: Text([
                        if (updates)
                          'Updated ${localTime(context, work.version)}',
                        if (work.address.isNotEmpty) work.address,
                        if (!updates && work.data['scheduledAt'] != null)
                          localTime(context, work.data['scheduledAt']),
                        if (work.data['priority'] != null)
                          '${label(work.data['priority'])} priority',
                        if (work.assigned && work.accepted) 'Accepted',
                        if (result.drafts.contains(work.id)) 'Draft on device',
                      ].join('\n')),
                      trailing: const Icon(Icons.chevron_right),
                    )),
                  if (result.pages > 1 || page > 0)
                    Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          IconButton(
                              tooltip: 'Previous',
                              onPressed: page > 0
                                  ? () {
                                      page--;
                                      _load();
                                    }
                                  : null,
                              icon: const Icon(Icons.arrow_back)),
                          Text('Page ${page + 1} of ${result.pages}'),
                          IconButton(
                              tooltip: 'Next',
                              onPressed: page + 1 < result.pages
                                  ? () {
                                      page++;
                                      _load();
                                    }
                                  : null,
                              icon: const Icon(Icons.arrow_forward)),
                        ]),
                ],
              ));
        },
      );
}
