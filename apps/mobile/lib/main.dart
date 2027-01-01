import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'core/i18n/i18n.dart';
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
  final i18n = I18nController();
  await i18n.loadBundledEnglish();
  await i18n.restoreLocale();
  i18n.bindDeployment(deployment);
  i18nLookup = i18n;
  runApp(ProviderScope(overrides: [
    deploymentSettingsProvider.overrideWith((ref) => deployment),
    i18nProvider.overrideWith((_) => i18n),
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
    final i18n = ref.read(i18nProvider);
    session.addListener(() {
      i18n.bindDeployment(ref.read(deploymentSettingsProvider));
      unawaitedBind(i18n, session);
    });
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
    Future.microtask(() async {
      await i18n.refresh();
      await session.start();
    });
  }

  void unawaitedBind(I18nController i18n, Session session) {
    i18n.bindSession(session);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      ref.read(sessionProvider).checkExpiry();
      ref.read(i18nProvider).refresh();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _router.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final i18n = ref.watch(i18nProvider);
    return MaterialApp.router(
        title: t('public.app.name'),
        debugShowCheckedModeBanner: false,
        locale: Locale(i18n.locale),
        supportedLocales: const [Locale('en'), Locale('am'), Locale('om')],
        localizationsDelegates: const [
          GlobalMaterialLocalizations.delegate,
          GlobalWidgetsLocalizations.delegate,
          GlobalCupertinoLocalizations.delegate,
        ],
        theme: aquaTheme(),
        routerConfig: _router);
  }
}

typedef _Tab = (String, String, IconData);
List<_Tab> _customer() => [
      ('/home', t('mobile.nav.home'), Icons.home_outlined),
      ('/meters', t('mobile.nav.meters'), Icons.speed_outlined),
      ('/support', t('support.title'), Icons.support_agent),
      ('/bills', t('mobile.nav.bills'), Icons.receipt_long_outlined),
      ('/updates', t('mobile.nav.updates'), Icons.notifications_outlined),
      ('/profile', t('mobile.nav.profile'), Icons.person_outline)
    ];
List<_Tab> _technician() => [
      ('/home', t('nav.dashboard'), Icons.home_outlined),
      ('/tasks', t('mobile.nav.tasks'), Icons.task_alt),
      ('/maintenance', t('maintenance.title'), Icons.build_outlined),
      ('/updates', t('mobile.nav.updates'), Icons.notifications_outlined),
      ('/profile', t('mobile.nav.profile'), Icons.person_outline)
    ];
List<_Tab> _tabs(Workspace role) =>
    role == Workspace.customer ? _customer() : _technician();
bool allowedPath(Workspace role, String path) =>
    _tabs(role).any((tab) => tab.$1 == path);

class _Shell extends ConsumerWidget {
  const _Shell({super.key, required this.path});
  final String path;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    ref.watch(i18nProvider);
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
                  tooltip: t('mobile.reviews.title'),
                  icon: const Icon(Icons.fact_check_outlined),
                  onPressed: () => Navigator.push(
                      context,
                      MaterialPageRoute(
                          builder: (_) => const ReviewsScreen()))),
            if (path != '/updates')
              IconButton(
                  tooltip: t('mobile.nav.updates'),
                  onPressed: () => context.go('/updates'),
                  icon: const Icon(Icons.notifications_outlined)),
          ]),
      body: SafeArea(
          child: Column(children: [
        if (session.offline)
          MaterialBanner(
              content: Text(t('mobile.offline.banner')),
              actions: [
                TextButton(
                    onPressed: () => session.start(),
                    child: Text(t('mobile.offline.reconnect')))
              ]),
        if (customer &&
            path == '/updates' &&
            session.can('portal.request.self.read'))
          ListTile(
              title: Text(t('mobile.reviews.reviewCompleted')),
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
                    '/updates' => t('mobile.nav.updatesShort'),
                    '/bills' => t('mobile.nav.billsShort'),
                    '/maintenance' => t('mobile.nav.service'),
                    '/home' => t('mobile.nav.home'),
                    '/meters' => t('mobile.nav.metersShort'),
                    _ => tab.$2
                  })
          ]),
    );
  }
}
