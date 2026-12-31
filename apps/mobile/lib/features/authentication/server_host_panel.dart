import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/deployment.dart';
import '../../core/brand.dart';

final deploymentSettingsProvider =
    ChangeNotifierProvider<DeploymentSettings>((ref) {
  throw StateError('deploymentSettingsProvider must be overridden in main()');
});

/// Lets technicians point the app at a developer PC when Wi‑Fi changes.
class ServerHostPanel extends ConsumerStatefulWidget {
  const ServerHostPanel({
    super.key,
    required this.onSaved,
  });

  final VoidCallback onSaved;

  @override
  ConsumerState<ServerHostPanel> createState() => _ServerHostPanelState();
}

class _ServerHostPanelState extends ConsumerState<ServerHostPanel> {
  late final TextEditingController _controller;
  String? _error;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    final deployment = ref.read(deploymentSettingsProvider);
    _controller = TextEditingController(text: deployment.serverHost);
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    setState(() {
      _error = null;
      _saving = true;
    });
    try {
      await ref
          .read(deploymentSettingsProvider)
          .saveServerHost(_controller.text);
      widget.onSaved();
    } on FormatException catch (e) {
      setState(() => _error = e.message);
    } catch (_) {
      setState(() => _error = 'Could not save server address.');
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final deployment = ref.watch(deploymentSettingsProvider);
    if (!deployment.configurable) return const SizedBox.shrink();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          'Developer PC on your Wi‑Fi',
          style: Theme.of(context).textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w600,
                color: AquaColors.ink,
              ),
        ),
        const SizedBox(height: 6),
        const Text(
          'Enter your computer’s IPv4 on this network (same Wi‑Fi as the phone). '
          'API uses port 8080 and sign-in uses 8180.\n\n'
          'After a new Wi‑Fi changes your PC’s IP, you must also run on the PC '
          '(PowerShell, repo): apps/mobile/scripts/sync-keycloak-lan-host.ps1 '
          'and restart the backend — Keycloak keeps the old IP until you do.',
          style: TextStyle(color: AquaColors.body, fontSize: 13, height: 1.45),
        ),
        const SizedBox(height: 10),
        TextField(
          controller: _controller,
          keyboardType: TextInputType.url,
          textInputAction: TextInputAction.done,
          autocorrect: false,
          decoration: InputDecoration(
            labelText: 'PC address',
            hintText: 'e.g. 192.168.11.32',
            errorText: _error,
            border: const OutlineInputBorder(),
          ),
          onSubmitted: (_) => _save(),
        ),
        const SizedBox(height: 10),
        FilledButton(
          onPressed: _saving ? null : _save,
          style: FilledButton.styleFrom(
            backgroundColor: AquaColors.brand,
            padding: const EdgeInsets.symmetric(vertical: 14),
          ),
          child: _saving
              ? const SizedBox(
                  height: 18,
                  width: 18,
                  child: CircularProgressIndicator(
                    strokeWidth: 2,
                    color: Colors.white,
                  ),
                )
              : const Text('Save server address'),
        ),
        if (DeploymentDefaults.origin.isNotEmpty) ...[
          const SizedBox(height: 8),
          TextButton(
            onPressed: _saving
                ? null
                : () async {
                    await ref.read(deploymentSettingsProvider).clearServerHost();
                    _controller.text =
                        ref.read(deploymentSettingsProvider).serverHost;
                    widget.onSaved();
                  },
            child: Text(
              'Reset to ${DeploymentDefaults.origin}',
              style: const TextStyle(fontSize: 12),
            ),
          ),
        ],
        if (deployment.ready)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(
              'API: ${deployment.origin}\nSign-in: ${deployment.issuer}',
              style: const TextStyle(color: AquaColors.muted, fontSize: 12, height: 1.35),
            ),
          ),
      ],
    );
  }
}