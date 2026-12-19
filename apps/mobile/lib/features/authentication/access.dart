import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/security/keycloak.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';

class AccessScreen extends ConsumerWidget {
  const AccessScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    final stage = session.stage;
    return Scaffold(
        body: SafeArea(
            child: Center(
                child: SingleChildScrollView(
                    padding: const EdgeInsets.all(24),
                    child: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 460),
                        child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              const Icon(Icons.water_drop_rounded,
                                  size: 68, color: Color(0xff007D84)),
                              Text('AquaSense',
                                  textAlign: TextAlign.center,
                                  style: Theme.of(context)
                                      .textTheme
                                      .headlineLarge
                                      ?.copyWith(fontWeight: FontWeight.bold)),
                              const SizedBox(height: 28),
                              if (session.message != null)
                                EmptyNotice(session.message!),
                              if (stage == Stage.busy)
                                const Center(
                                    child: CircularProgressIndicator()),
                              if (stage == Stage.login)
                                SectionCard(
                                    title: 'Your water service',
                                    child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.stretch,
                                        children: [
                                          const Text(
                                              'Use your utility account for customer services or assigned field work.'),
                                          const SizedBox(height: 18),
                                          FilledButton.icon(
                                              onPressed: Deployment.ready
                                                  ? () =>
                                                      session.start(login: true)
                                                  : null,
                                              icon: const Icon(
                                                  Icons.lock_outline),
                                              label: const Text(
                                                  'Sign in with Keycloak')),
                                          const SizedBox(height: 18),
                                          const Text(
                                              'New account or forgotten password? Use Register or Forgot password on the secure sign-in page if available. Otherwise contact your utility to set up or recover access.'),
                                        ])),
                              if (stage == Stage.tenant)
                                SectionCard(
                                    title: 'Choose your utility',
                                    child: Column(children: [
                                      if (session.tenants.isEmpty)
                                        const EmptyNotice(
                                            'No active membership. Ask your utility to link your account.'),
                                      for (final t in session.tenants)
                                        ListTile(
                                            leading:
                                                const Icon(Icons.apartment),
                                            title: Text(t['tenantName']),
                                            subtitle: Text(t['tenantCode']),
                                            onTap: () =>
                                                session.selectTenant(t)),
                                    ])),
                              if (stage == Stage.role)
                                SectionCard(
                                    title: session.utility,
                                    child: Column(children: [
                                      if (session.roles.isEmpty)
                                        const EmptyNotice(
                                            'No mobile access for this utility. Contact your administrator.'),
                                      for (final role in session.roles)
                                        ListTile(
                                            title: Text(
                                                role == Workspace.customer
                                                    ? 'Customer'
                                                    : 'Technician'),
                                            trailing:
                                                const Icon(Icons.chevron_right),
                                            onTap: () =>
                                                session.selectRole(role)),
                                    ])),
                              if ([Stage.tenant, Stage.role, Stage.error]
                                  .contains(stage)) ...[
                                OutlinedButton(
                                    onPressed: () =>
                                        session.start(choose: true),
                                    child: const Text('Reload utilities')),
                                TextButton(
                                    onPressed: () => session.logout(),
                                    child: const Text('Sign out')),
                              ],
                            ]))))));
  }
}
