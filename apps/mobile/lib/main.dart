import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'core/security/keycloak.dart';
import 'core/session.dart';
import 'core/widgets.dart';
import 'features/authentication/access.dart';
import 'features/authentication/server_host_panel.dart';
import 'features/customer/customer.dart';
import 'features/field/field.dart';
import 'features/profile/profile.dart';
import 'features/review/reviews.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final deployment = DeploymentSettings();
  await deployment.load();
  runApp(ProviderScope(overrides: [
    deploymentSettingsProvider.overrideWith((ref) => deployment),
    sessionProvider.overrideWith(
      (_) => Session(Keycloak(deployment: deployment), erase: clearFieldData),
    ),
  ], child: const MainApp()));
}

class MainApp extends ConsumerStatefulWidget {
  const MainApp({super.key});
  @override
  ConsumerState<MainApp> createState() => _MainAppState();
}

class _MainAppState extends ConsumerState<MainApp> with WidgetsBindingObserver {
  late final GoRouter _router;
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    final session = ref.read(sessionProvider);
    _router = GoRouter(
      refreshListenable: session,
      redirect: (_, state) {
        final path = state.uri.path;
        if (session.stage != Stage.ready) return path == '/' ? null : '/';
        return allowedPath(session.workspace!, path) ? null : '/home';
      },
      routes: [
        GoRoute(path: '/', builder: (_, __) => const AccessScreen()),
        GoRoute(
            path: '/:tab',
            builder: (_, state) => _Shell(
                key: ValueKey(
                    '${session.userId}/${session.tenantId}/${session.workspace}'),
                path: state.uri.path)),
      ],
    );
    Future.microtask(session.start);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      ref.read(sessionProvider).checkExpiry();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _router.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => MaterialApp.router(
      title: 'AquaSense',
      debugShowCheckedModeBanner: false,
      theme: aquaTheme(),
      routerConfig: _router);
}

typedef _Tab = (String, String, IconData);
const _customer = <_Tab>[
  ('/home', 'Home', Icons.home_outlined),
  ('/meters', 'My meters', Icons.speed_outlined),
  ('/support', 'Support', Icons.support_agent),
  ('/bills', 'Bills & payments', Icons.receipt_long_outlined),
  ('/updates', 'Notifications', Icons.notifications_outlined),
  ('/profile', 'Profile', Icons.person_outline)
];
const _technician = <_Tab>[
  ('/home', 'Dashboard', Icons.home_outlined),
  ('/tasks', 'My tasks', Icons.task_alt),
  ('/maintenance', 'Maintenance', Icons.build_outlined),
  ('/updates', 'Notifications', Icons.notifications_outlined),
  ('/profile', 'Profile', Icons.person_outline)
];
List<_Tab> _tabs(Workspace role) =>
    role == Workspace.customer ? _customer : _technician;
bool allowedPath(Workspace role, String path) =>
    _tabs(role).any((t) => t.$1 == path);

class _Shell extends ConsumerWidget {
  const _Shell({super.key, required this.path});
  final String path;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    final role = session.workspace;
    if (role == null || !allowedPath(role, path)) {
      return const SizedBox.shrink();
    }
    final tabs = _tabs(role);
    final index = tabs.indexWhere((tab) => tab.$1 == path);
    final customer = role == Workspace.customer;
    final body = path == '/profile'
        ? const ProfilePage()
        : customer
            ? CustomerPage(key: ValueKey(path), tab: index)
            : FieldPage(key: ValueKey(path), tab: index);
    return Scaffold(
      appBar: AppBar(
          leading: const Icon(Icons.water_drop_outlined),
          titleSpacing: 0,
          title:
              Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(tabs[index].$2),
            Text(session.utility, style: const TextStyle(fontSize: 12))
          ]),
          actions: [
            if (customer && session.can('portal.request.self.read'))
              IconButton(
                  tooltip: 'Work reviews',
                  icon: const Icon(Icons.fact_check_outlined),
                  onPressed: () => Navigator.push(
                      context,
                      MaterialPageRoute(
                          builder: (_) => const ReviewsScreen()))),
            if (path != '/updates')
              IconButton(
                  tooltip: 'Notifications',
                  onPressed: () => context.go('/updates'),
                  icon: const Icon(Icons.notifications_outlined)),
          ]),
      body: SafeArea(
          child: Column(children: [
        if (session.offline)
          MaterialBanner(
              content: const Text('Offline • saved assignments only'),
              actions: [
                TextButton(
                    onPressed: () => session.start(),
                    child: const Text('Reconnect'))
              ]),
        if (customer &&
            path == '/updates' &&
            session.can('portal.request.self.read'))
          ListTile(
              title: const Text('Review completed work'),
              leading: const Icon(Icons.fact_check_outlined),
              trailing: const Icon(Icons.chevron_right),
              onTap: () => Navigator.push(context,
                  MaterialPageRoute(builder: (_) => const ReviewsScreen()))),
        Expanded(child: body),
      ])),
      bottomNavigationBar: NavigationBar(
          labelBehavior: NavigationDestinationLabelBehavior.onlyShowSelected,
          selectedIndex: index,
          onDestinationSelected: (i) => context.go(tabs[i].$1),
          destinations: [
            for (final tab in tabs)
              NavigationDestination(
                  tooltip: tab.$2,
                  icon: Icon(tab.$3),
                  label: switch (tab.$1) {
                    '/updates' => 'Updates',
                    '/bills' => 'Bills',
                    '/maintenance' => 'Service',
                    '/home' => 'Home',
                    '/meters' => 'Meters',
                    _ => tab.$2
                  })
          ]),
    );
  }
}
