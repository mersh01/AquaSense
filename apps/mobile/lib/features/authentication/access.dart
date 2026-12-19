import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_svg/flutter_svg.dart';

import '../../core/brand.dart';
import '../../core/security/keycloak.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';

class AccessScreen extends ConsumerStatefulWidget {
  const AccessScreen({super.key});

  @override
  ConsumerState<AccessScreen> createState() => _AccessScreenState();
}

class _AccessScreenState extends ConsumerState<AccessScreen> {
  bool? _apiOnline;

  @override
  void initState() {
    super.initState();
    _probeApi();
  }

  Future<void> _probeApi() async {
    if (!Deployment.ready) {
      if (mounted) setState(() => _apiOnline = null);
      return;
    }
    try {
      final response = await Dio(BaseOptions(
        connectTimeout: const Duration(seconds: 6),
        receiveTimeout: const Duration(seconds: 6),
      )).get<Map<String, dynamic>>('${Deployment.origin}/actuator/health');
      if (!mounted) return;
      setState(() => _apiOnline = response.data?['status'] == 'UP');
    } catch (_) {
      if (mounted) setState(() => _apiOnline = false);
    }
  }

  bool get _signInLayout {
    final stage = ref.watch(sessionProvider).stage;
    return stage == Stage.busy || stage == Stage.login;
  }

  @override
  Widget build(BuildContext context) {
    final session = ref.watch(sessionProvider);
    return Scaffold(
      backgroundColor: Colors.white,
      body: _signInLayout
          ? _SignInPage(
              session: session,
              apiOnline: _apiOnline,
              onRetryHealth: _probeApi,
            )
          : SafeArea(
              child: SingleChildScrollView(
                padding: const EdgeInsets.fromLTRB(28, 20, 28, 24),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 520),
                  child: _PostSignInPanel(session: session),
                ),
              ),
            ),
    );
  }
}

/// Mobile web sign-in: hero on top (square edges), copy and footer on one screen.
class _SignInPage extends StatelessWidget {
  const _SignInPage({
    required this.session,
    required this.apiOnline,
    required this.onRetryHealth,
  });
  final Session session;
  final bool? apiOnline;
  final VoidCallback onRetryHealth;

  @override
  Widget build(BuildContext context) {
    final height = MediaQuery.sizeOf(context).height;
    final heroHeight = (height * 0.30).clamp(200.0, 290.0);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SizedBox(
          height: heroHeight,
          width: double.infinity,
          child: SvgPicture.asset(
            'assets/reservoir.svg',
            fit: BoxFit.cover,
            alignment: const Alignment(0, -0.06),
          ),
        ),
        Expanded(
          child: SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(28, 18, 28, 20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Align(
                    alignment: Alignment.centerLeft,
                    child: AquaBrand(),
                  ),
                  const Spacer(),
                  _SignInCopy(session: session),
                  const SizedBox(height: 22),
                  _SignInActions(
                    session: session,
                    apiOnline: apiOnline,
                    onRetryHealth: onRetryHealth,
                  ),
                  const Spacer(flex: 2),
                  if (apiOnline != null)
                    _ApiStatus(online: apiOnline!),
                ],
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _SignInCopy extends StatelessWidget {
  const _SignInCopy({required this.session});
  final Session session;

  @override
  Widget build(BuildContext context) {
    final height = MediaQuery.sizeOf(context).height;
    final titleSize = (height * 0.048).clamp(32.0, 42.0);
    final message = session.message;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          'Water management',
          style: Theme.of(context).textTheme.labelSmall?.copyWith(
                color: AquaColors.overline,
                fontWeight: FontWeight.w600,
                letterSpacing: 2.8,
              ),
        ),
        const SizedBox(height: 10),
        Text(
          'Welcome to\nAquaSense',
          style: Theme.of(context).textTheme.headlineLarge?.copyWith(
                color: AquaColors.ink,
                fontWeight: FontWeight.w600,
                height: 1.08,
                letterSpacing: -1.2,
                fontSize: titleSize,
              ),
        ),
        const SizedBox(height: 16),
        const Text(
          'Sign in to manage your water services, monitor your network, or view your account.',
          maxLines: 3,
          overflow: TextOverflow.ellipsis,
          style: TextStyle(
            color: AquaColors.body,
            fontSize: 16,
            height: 1.65,
          ),
        ),
        if (message != null) ...[
          const SizedBox(height: 12),
          Text(
            message,
            style: const TextStyle(color: Color(0xff9a3412), fontSize: 14),
          ),
        ],
      ],
    );
  }
}

class _SignInActions extends StatefulWidget {
  const _SignInActions({
    required this.session,
    required this.apiOnline,
    required this.onRetryHealth,
  });
  final Session session;
  final bool? apiOnline;
  final VoidCallback onRetryHealth;

  @override
  State<_SignInActions> createState() => _SignInActionsState();
}

class _SignInActionsState extends State<_SignInActions> {
  bool _pending = false;

  Future<void> _signIn() async {
    if (_pending || !Deployment.ready) return;
    setState(() => _pending = true);
    try {
      await widget.session.start(login: true);
    } finally {
      if (mounted) setState(() => _pending = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (widget.session.stage == Stage.busy)
          const Center(child: CircularProgressIndicator())
        else
          _SignInButton(
            pending: _pending,
            enabled: Deployment.ready,
            onPressed: _signIn,
          ),
        const SizedBox(height: 14),
        const Row(
          children: [
            Icon(Icons.verified_user_outlined,
                size: 17, color: AquaColors.muted),
            SizedBox(width: 8),
            Text('Secure single sign-on',
                style: TextStyle(color: AquaColors.muted, fontSize: 14)),
          ],
        ),
        if (widget.apiOnline == false) ...[
          const SizedBox(height: 16),
          ErrorNotice(
            'Cannot reach the water services API. Check your connection.',
            widget.onRetryHealth,
          ),
        ],
      ],
    );
  }
}

class _SignInButton extends StatelessWidget {
  const _SignInButton({
    required this.pending,
    required this.enabled,
    required this.onPressed,
  });
  final bool pending;
  final bool enabled;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) => Material(
        color: enabled ? AquaColors.brand : AquaColors.brand.withOpacity(0.45),
        borderRadius: BorderRadius.circular(14),
        elevation: 2,
        shadowColor: const Color(0x1a0c4a6e),
        child: InkWell(
          onTap: enabled && !pending ? onPressed : null,
          borderRadius: BorderRadius.circular(14),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 18),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    pending ? 'Connecting…' : 'Sign in',
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 16,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
                if (pending)
                  const SizedBox(
                      width: 20,
                      height: 20,
                      child: CircularProgressIndicator(
                          strokeWidth: 2, color: Colors.white))
                else
                  const Icon(Icons.arrow_forward, color: Colors.white),
              ],
            ),
          ),
        ),
      );
}

class _ApiStatus extends StatelessWidget {
  const _ApiStatus({required this.online});
  final bool online;

  @override
  Widget build(BuildContext context) => Row(
        children: [
          Container(
            width: 8,
            height: 8,
            decoration: BoxDecoration(
              color: online ? const Color(0xff10b981) : const Color(0xfff59e0b),
              shape: BoxShape.circle,
            ),
          ),
          const SizedBox(width: 8),
          Text(
            online
                ? 'Water services API online'
                : 'Water services API unavailable',
            style: const TextStyle(color: AquaColors.muted, fontSize: 12),
          ),
        ],
      );
}

class _PostSignInPanel extends StatelessWidget {
  const _PostSignInPanel({required this.session});
  final Session session;

  @override
  Widget build(BuildContext context) {
    final stage = session.stage;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const AquaBrand(),
        const SizedBox(height: 24),
        if (stage == Stage.tenant)
          SectionCard(
            title: 'Choose your utility',
            child: Column(children: [
              if (session.tenants.isEmpty)
                const EmptyNotice(
                    'No active membership. Ask your utility to link your account.'),
              for (final t in session.tenants)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.apartment, color: AquaColors.brand),
                  title: Text(t['tenantName']),
                  subtitle: Text(t['tenantCode']),
                  onTap: () => session.selectTenant(t),
                ),
            ]),
          ),
        if (stage == Stage.role)
          SectionCard(
            title: session.utility,
            child: Column(children: [
              const Text('How would you like to use AquaSense?',
                  style: TextStyle(color: AquaColors.body)),
              const SizedBox(height: 8),
              if (session.roles.isEmpty)
                const EmptyNotice(
                    'No mobile access for this utility. Contact your administrator.'),
              for (final role in session.roles)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(
                      role == Workspace.customer
                          ? Icons.home_outlined
                          : Icons.engineering_outlined,
                      color: AquaColors.brand),
                  title: Text(
                      role == Workspace.customer ? 'Customer' : 'Technician'),
                  trailing: const Icon(Icons.chevron_right),
                  onTap: () => session.selectRole(role),
                ),
            ]),
          ),
        if (stage == Stage.error && session.message != null)
          ErrorNotice(session.message!, () => session.start(choose: true)),
        if ([Stage.tenant, Stage.role, Stage.error].contains(stage)) ...[
          const SizedBox(height: 16),
          OutlinedButton(
              onPressed: () => session.start(choose: true),
              child: const Text('Reload utilities')),
          TextButton(
              onPressed: () => session.logout(),
              child: const Text('Sign out')),
        ],
      ],
    );
  }
}