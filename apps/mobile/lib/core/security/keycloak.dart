import 'dart:convert';
import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import '../network/aqua_api.dart';

class Deployment {
  static const origin = String.fromEnvironment('AQUASENSE_API');
  static const issuer = String.fromEnvironment('AQUASENSE_ISSUER');
  static const client = String.fromEnvironment('AQUASENSE_CLIENT',
      defaultValue: 'aquasense-mobile');
  /// Required for phones hitting a local ERP/Keycloak over Wi‑Fi during development.
  static const allowHttp =
      bool.fromEnvironment('AQUASENSE_ALLOW_HTTP', defaultValue: false);
  static const redirect = 'com.aquasense.mobile:/oauthredirect';
  static const signedOut = 'com.aquasense.mobile:/signedout';

  static bool secure(String value) {
    final uri = Uri.tryParse(value);
    return uri != null &&
        uri.scheme == 'https' &&
        uri.host.isNotEmpty &&
        uri.userInfo.isEmpty &&
        !uri.hasQuery &&
        !uri.hasFragment &&
        !value.endsWith('/');
  }

  static bool trusted(String value) {
    final uri = Uri.tryParse(value);
    if (uri == null ||
        uri.host.isEmpty ||
        uri.userInfo.isNotEmpty ||
        uri.hasQuery ||
        uri.hasFragment ||
        value.endsWith('/')) {
      return false;
    }
    if (uri.scheme == 'https') return true;
    return allowHttp && uri.scheme == 'http';
  }

  static bool get ready =>
      trusted(origin) && trusted(issuer) && client.isNotEmpty;
}

class Keycloak {
  Keycloak({FlutterAppAuth oidc = const FlutterAppAuth()}) : _oidc = oidc;
  final FlutterAppAuth _oidc;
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

  bool get unexpired =>
      (_state['expires'] as int? ?? 0) > DateTime.now().millisecondsSinceEpoch;
  bool matches(String access) => _state['access'] == access;
  Map<String, dynamic>? get scope => _state['scope'];
  String get deployment =>
      '${Deployment.origin}|${Deployment.issuer}|${Deployment.client}';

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
    if (saved['deployment'] != deployment) return false;
    _state = saved;
    return true;
  }

  Future<void> cacheScope(Map<String, dynamic>? value) {
    _state['scope'] = value;
    return _persist();
  }

  Future<void> login() async {
    final epoch = ++_epoch;
    final response = await _oidc.authorizeAndExchangeCode(
        AuthorizationTokenRequest(Deployment.client, Deployment.redirect,
            issuer: Deployment.issuer,
            scopes: _scopes,
            promptValues: ['login']));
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
      'deployment': deployment,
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
          Deployment.client, Deployment.redirect,
          issuer: Deployment.issuer, refreshToken: refresh, scopes: _scopes));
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
          postLogoutRedirectUrl: Deployment.signedOut,
          issuer: Deployment.issuer));
    }
  }
}
