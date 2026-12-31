import 'package:aquasense_mobile/core/deployment.dart';
import 'package:aquasense_mobile/core/brand.dart';
import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/features/authentication/access.dart';
import 'package:aquasense_mobile/features/authentication/server_host_panel.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _IdleSession extends ChangeNotifier implements Session {
  @override
  Stage stage = Stage.login;
  @override
  String? message;
  @override
  List<Map<String, dynamic>> tenants = [];
  @override
  String utility = '';

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  testWidgets('sign-in screen mirrors web welcome copy and button',
      (tester) async {
    final session = _IdleSession()..stage = Stage.login;
    await tester.pumpWidget(ProviderScope(
        overrides: [
          sessionProvider.overrideWith((_) => session),
          deploymentSettingsProvider.overrideWith((_) => DeploymentSettings()),
        ],
        child: const MaterialApp(home: AccessScreen())));
    await tester.pump();
    expect(find.text('Water management'), findsOneWidget);
    expect(find.textContaining('Welcome to'), findsOneWidget);
    expect(find.text('Sign in'), findsOneWidget);
    expect(find.text('Secure single sign-on'), findsOneWidget);
    expect(find.byType(AquaBrand), findsOneWidget);
    expect(find.byType(SingleChildScrollView), findsOneWidget);
    expect(
        find.textContaining('Configure the HTTPS API'), findsNothing);
  });

  testWidgets('tenant selection keeps branded shell after sign-in',
      (tester) async {
    final session = _IdleSession()..stage = Stage.tenant;
    session.tenants = [
      {'tenantId': 't1', 'tenantName': 'Demo Utility', 'tenantCode': 'DEMO'}
    ];
    await tester.pumpWidget(ProviderScope(
        overrides: [
          sessionProvider.overrideWith((_) => session),
          deploymentSettingsProvider.overrideWith((_) => DeploymentSettings()),
        ],
        child: const MaterialApp(home: AccessScreen())));
    await tester.pump();
    expect(find.text('Choose your utility'), findsOneWidget);
    expect(find.text('Demo Utility'), findsOneWidget);
    expect(find.text('Sign in'), findsNothing);
  });
}