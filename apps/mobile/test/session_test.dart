import 'dart:async';
import 'package:aquasense_mobile/core/deployment.dart';
import 'package:aquasense_mobile/core/security/keycloak.dart';
import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/main.dart';
import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';

class _Browser extends Fake implements FlutterAppAuth {
  int requests = 0;
  final renewed = Completer<TokenResponse>();
  EndSessionRequest? logout;

  @override
  Future<AuthorizationTokenResponse> authorizeAndExchangeCode(
      AuthorizationTokenRequest request) async {
    expect(request.redirectUrl, Deployment.redirect);
    expect(request.clientSecret, isNull);
    return AuthorizationTokenResponse(
        'first',
        'refresh',
        DateTime.now().add(const Duration(seconds: 15)),
        'id',
        'Bearer',
        null,
        null,
        null);
  }

  @override
  Future<TokenResponse> token(TokenRequest request) {
    requests++;
    expect(request.refreshToken, 'refresh');
    return renewed.future;
  }

  void finish() => renewed.complete(TokenResponse(
      'second',
      'rotated',
      DateTime.now().add(const Duration(minutes: 3)),
      null,
      'Bearer',
      null,
      null));

  @override
  Future<EndSessionResponse> endSession(EndSessionRequest request) async {
    logout = request;
    return EndSessionResponse(null);
  }
}

final _testDeployment = DeploymentSettings.testing(
  api: 'https://example.org',
  issuer: 'https://example.org/realms/aquasense',
);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUp(() => FlutterSecureStorage.setMockInitialValues({}));
  test('role navigation cannot expand a tenant permission set', () {
    expect(workspaces({'maintenance.workorder.read'}), isEmpty);
    expect(workspaces({'portal.account.self.read'}), {Workspace.customer});
    expect(
        workspaces(
            {'maintenance.workorder.field', 'maintenance.workorder.read'}),
        {Workspace.technician});
    expect(allowedPath(Workspace.technician, '/meters'), isFalse);
    expect(allowedPath(Workspace.customer, '/tasks'), isFalse);
    expect(allowedPath(Workspace.technician, '/bills'), isFalse);
    expect(allowedPath(Workspace.customer, '/profile'), isTrue);
  });

  test('transport rejects cleartext deployment and untrusted request paths',
      () async {
    expect(Deployment.secure('http://example.org'), isFalse);
    expect(Deployment.secure('https://user@example.org'), isFalse);
    expect(Deployment.secure('https://example.org/realms/utility'), isTrue);
    expect(Deployment.trusted('http://example.org'), isFalse);
    expect(Deployment.trusted('https://example.org'), isTrue);
    final api = AquaApi(
        'https://example.org',
        () => throw StateError('no token'),
        (_) => fail('unexpected authentication'));
    await expectLater(
        api.get('https://elsewhere.test'), throwsA(isA<ApiFailure>()));
    api.close();
    await expectLater(api.get('me/work-orders'), throwsA(isA<ApiFailure>()));
  });

  test(
      'concurrent reads share one refresh, persist rotated session, and sign out',
      () async {
    final browser = _Browser();
    final keys = Keycloak(oidc: browser, deployment: _testDeployment);
    await keys.login();
    final tokens = Future.wait([keys.token(), keys.token()]);
    browser.finish();
    expect(await tokens, ['second', 'second']);
    expect(browser.requests, 1);
    final restored = Keycloak(oidc: browser, deployment: _testDeployment);
    expect(await restored.restore(), isTrue);
    expect(await restored.token(), 'second');
    await restored.logout(browser: true);
    expect(browser.logout?.idTokenHint, 'id');
    expect(browser.logout?.postLogoutRedirectUrl, Deployment.signedOut);
    expect(await Keycloak().restore(), isFalse);
  });

  test('an in-flight refresh cannot restore a signed-out identity', () async {
    final browser = _Browser();
    final keys = Keycloak(oidc: browser, deployment: _testDeployment);
    await keys.login();
    final pending = expectLater(keys.token(), throwsA(isA<ApiFailure>()));
    await keys.logout(browser: false);
    browser.finish();
    await pending;
    expect(await Keycloak().restore(), isFalse);
    expect(browser.logout, isNull);
  });
}
