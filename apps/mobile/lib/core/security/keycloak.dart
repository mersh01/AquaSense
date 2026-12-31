import 'dart:convert';
import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import '../deployment.dart';
import '../network/aqua_api.dart';

export '../deployment.dart' show DeploymentDefaults, DeploymentSettings;

class Keycloak {
  Keycloak({FlutterAppAuth oidc = const FlutterAppAuth(), DeploymentSettings? deployment})
      : _oidc = oidc,
        _deployment = deployment ?? DeploymentSettings();

  final FlutterAppAuth _oidc;
  final DeploymentSettings _deployment;
  final _store = const FlutterSecureStorage(
    aOptions: AndroidOptions(encryptedSharedPreferences: true),
    iOptions:
        IOSOptions(accessibility: KeychainAccessibility.unlocked_this_device),
  );
  static const _key = 'aquasense.session.v1';
  static const _scopes = ['openid', 'profile', 'email'];
  Map<String, dynamic> _state = {};
  Future<String>? _refreshing;
  Future<void> _writes = Future.value();
  int _epoch = 0;

  DeploymentSettings get deployment => _deployment;

  bool get unexpired =>
      (_state['expires'] as int? ?? 0) > DateTime.now().millisecondsSinceEpoch;
  bool matches(String access) => _state['access'] == access;
  Map<String, dynamic>? get scope => _state['scope'];

  Future<void> _persist() {
    final value = _state.isEmpty ? null : jsonEncode(_state);
    return _writes = _writes.catchError((_) {}).then((_) => value == null
        ? _store.delete(key: _key)
        : _store.write(key: _key, value: value));
  }

  Future<bool> restore() async {
    final raw = await _store.read(key: _key);
    if (raw == null) return false;
    final saved = jsonDecode(raw);
    if (saved['deployment'] != _deployment.deploymentKey) return false;
    _state = saved;
    return true;
  }

  Future<void> cacheScope(Map<String, dynamic>? value) {
    _state['scope'] = value;
    return _persist();
  }

  Future<void> login() async {
    final epoch = ++_epoch;
    // Do not force prompt=login — it can interrupt Keycloak "update password" flows.
    final response = await _oidc.authorizeAndExchangeCode(
        AuthorizationTokenRequest(_deployment.client, _deployment.redirect,
            issuer: _deployment.issuer,
            scopes: _scopes,
            allowInsecureConnections: _deployment.allowHttp));
    _state = {};
    await _accept(response, epoch);
  }

  Future<String> _accept(TokenResponse result, int epoch) async {
    final access = result.accessToken;
    final expires = result.accessTokenExpirationDateTime;
    if (_epoch != epoch ||
        access == null ||
        access.isEmpty ||
        expires == null ||
        !expires.isAfter(DateTime.now())) throw const ApiFailure(401);
    _state = {
      ..._state,
      'deployment': _deployment.deploymentKey,
      'access': access,
      'expires': expires.millisecondsSinceEpoch,
      'refresh': result.refreshToken ?? _state['refresh'],
      'id': result.idToken ?? _state['id'],
    };
    await _persist();
    if (epoch != _epoch) throw const ApiFailure(401);
    return access;
  }

  Future<String> token() async {
    if ((_state['expires'] as int? ?? 0) >
        DateTime.now().millisecondsSinceEpoch + 30000) return _state['access'];
    final refresh = _state['refresh'];
    if (refresh == null) throw const ApiFailure(401);
    return _refreshing ??=
        _refresh(refresh, _epoch).whenComplete(() => _refreshing = null);
  }

  Future<String> _refresh(String refresh, int epoch) async {
    try {
      final result = await _oidc.token(TokenRequest(
          _deployment.client, _deployment.redirect,
          issuer: _deployment.issuer,
          refreshToken: refresh,
          scopes: _scopes,
          allowInsecureConnections: _deployment.allowHttp));
      return await _accept(result, epoch);
    } catch (_) {
      throw const ApiFailure(401);
    }
  }

  Future<void> logout({required bool browser}) async {
    final id = _state['id'];
    ++_epoch;
    _state = {};
    _refreshing = null;
    await _persist();
    if (browser && id != null) {
      await _oidc.endSession(EndSessionRequest(
          idTokenHint: id,
          postLogoutRedirectUrl: _deployment.signedOut,
          issuer: _deployment.issuer,
          allowInsecureConnections: _deployment.allowHttp));
    }
  }
}

/// Legacy static access for tests.
abstract final class Deployment {
  static bool secure(String value) => DeploymentSettings.secure(value);
  static bool trusted(String value) => DeploymentSettings.trusted(value);
  static String get redirect => DeploymentDefaults.redirect;
  static String get signedOut => DeploymentDefaults.signedOut;
}