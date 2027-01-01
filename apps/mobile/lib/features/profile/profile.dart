import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';
import '../../core/i18n/i18n.dart';
import '../../core/i18n/language_picker.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';
import '../authentication/server_host_panel.dart';
import '../customer/customer.dart';

class ProfilePage extends ConsumerWidget {
  const ProfilePage({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    ref.watch(i18nProvider);
    final deployment = ref.watch(deploymentSettingsProvider);
    final customer = session.workspace == Workspace.customer;
    return ListView(padding: const EdgeInsets.all(16), children: [
      SectionCard(
          title: session.fullName,
          child:
              Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(session.email),
            Text(t('mobile.profile.roleLine', {
              'utility': session.utility,
              'role': customer
                  ? t('public.mobile.customer')
                  : t('public.mobile.technician')
            })),
            TextButton.icon(
                icon: const Icon(Icons.open_in_new),
                label: Text(t('mobile.profile.manageAccount')),
                onPressed: () async {
                  try {
                    if (await launchUrl(
                        Uri.parse('${deployment.issuer}/account/'),
                        mode: LaunchMode.externalApplication)) return;
                  } catch (_) {/* No browser is installed. */}
                  if (context.mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
                        content: Text(t('mobile.profile.accountSettingsFailed'))));
                  }
                }),
          ])),
      const Padding(
          padding: EdgeInsets.symmetric(vertical: 8), child: LanguagePicker()),
      if (customer) const CustomerContactPanel(),
      if (deployment.configurable) ...[
        ListTile(
            leading: const Icon(Icons.lan_outlined),
            title: Text(t('mobile.profile.changePcAddress')),
            subtitle: Text(deployment.serverHost.isEmpty
                ? t('mobile.profile.setWhenWifiChanges')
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
          title: Text(t('mobile.profile.switchUtility')),
          onTap: () => session.start(choose: true)),
      OutlinedButton.icon(
          icon: const Icon(Icons.logout),
          label: Text(t('common.signOut')),
          onPressed: () async {
            if (await confirmAction(context, t('mobile.profile.signOutTitle'),
                t('mobile.profile.signOutBody'))) {
              await session.logout();
            }
          }),
    ]);
  }
}
