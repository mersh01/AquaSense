import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';
import '../authentication/server_host_panel.dart';
import '../customer/customer.dart';

class ProfilePage extends ConsumerWidget {
  const ProfilePage({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    final deployment = ref.watch(deploymentSettingsProvider);
    final customer = session.workspace == Workspace.customer;
    return ListView(padding: const EdgeInsets.all(16), children: [
      SectionCard(
          title: session.fullName,
          child:
              Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(session.email),
            Text(
                '${session.utility} • ${customer ? 'Customer' : 'Technician'}'),
            TextButton.icon(
                icon: const Icon(Icons.open_in_new),
                label: const Text('Manage Keycloak account'),
                onPressed: () async {
                  try {
                    if (await launchUrl(
                        Uri.parse('${deployment.issuer}/account/'),
                        mode: LaunchMode.externalApplication)) return;
                  } catch (_) {/* No browser is installed. */}
                  if (context.mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
                        content: Text('Could not open account settings.')));
                  }
                }),
          ])),
      if (customer) const CustomerContactPanel(),
      if (deployment.configurable) ...[
        ListTile(
            leading: const Icon(Icons.lan_outlined),
            title: const Text('Change developer PC address'),
            subtitle: Text(deployment.serverHost.isEmpty
                ? 'Set when your Wi‑Fi network changes'
                : deployment.serverHost),
            onTap: () async {
              if (!context.mounted) return;
              await showModalBottomSheet<void>(
                context: context,
                isScrollControlled: true,
                showDragHandle: true,
                builder: (ctx) => Padding(
                  padding: EdgeInsets.fromLTRB(
                      24, 0, 24, 24 + MediaQuery.viewInsetsOf(ctx).bottom),
                  child: ServerHostPanel(
                    onSaved: () {
                      Navigator.pop(ctx);
                      session.logout();
                    },
                  ),
                ),
              );
            }),
      ],
      ListTile(
          leading: const Icon(Icons.switch_account_outlined),
          title: const Text('Switch utility or workspace'),
          onTap: () => session.start(choose: true)),
      OutlinedButton.icon(
          icon: const Icon(Icons.logout),
          label: const Text('Sign out'),
          onPressed: () async {
            if (await confirmAction(context, 'Sign out?',
                'This removes local field drafts and photos, including any that have not been uploaded.')) {
              await session.logout();
            }
          }),
    ]);
  }
}
