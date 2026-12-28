import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Compile-time defaults from `--dart-define` (production or local file).
class DeploymentDefaults {
  static const origin = String.fromEnvironment('AQUASENSE_API');
  static const issuer = String.fromEnvironment('AQUASENSE_ISSUER');
  static const client = String.fromEnvironment(
    'AQUASENSE_CLIENT',
    defaultValue: 'aquasense-mobile',
  );
  static const allowHttp =
      bool.fromEnvironment('AQUASENSE_ALLOW_HTTP', defaultValue: false);
  static const redirect = 'com.aquasense.mobile:/oauthredirect';
  static const signedOut = 'com.aquasense.mobile:/signedout';
}

/// Active API + Keycloak URLs. On dev builds (`AQUASENSE_ALLOW_HTTP`), [serverHost]
/// can be changed on the device when you move to a new Wi‑Fi network.
class DeploymentSettings extends ChangeNotifier {
  DeploymentSettings({FlutterSecureStorage? store})
      : _store = store ??
            const FlutterSecureStorage(
              aOptions: AndroidOptions(encryptedSharedPreferences: true),
            );

  static const _storageKey = 'aquasense.server.v1';

  final FlutterSecureStorage _store;
  String? _serverHost;
  String? _testApi;
  String? _testIssuer;
  bool _loaded = false;

  bool get loaded => _loaded;

  /// User-editable server when HTTP dev builds or compile-time URLs are empty.
  bool get configurable =>
      DeploymentDefaults.allowHttp ||
      (DeploymentDefaults.origin.isEmpty && DeploymentDefaults.issuer.isEmpty);

  String get serverHost => _serverHost ?? '';

  String get origin {
    if (_testApi != null) return _testApi!;
    if (_serverHost != null && _serverHost!.isNotEmpty) {
      return 'http://$_serverHost:8080';
    }
    return DeploymentDefaults.origin;
  }

  String get issuer {
    if (_testIssuer != null) return _testIssuer!;
    if (_serverHost != null && _serverHost!.isNotEmpty) {
      return 'http://$_serverHost:8180/realms/aquasense';
    }
    return DeploymentDefaults.issuer;
  }

  String get client => DeploymentDefaults.client;
  bool get allowHttp => DeploymentDefaults.allowHttp;
  String get redirect => DeploymentDefaults.redirect;
  String get signedOut => DeploymentDefaults.signedOut;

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

  static bool trusted(String value, {bool? allowHttp}) {
    final httpOk = allowHttp ?? DeploymentDefaults.allowHttp;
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
    return httpOk && uri.scheme == 'http';
  }

  bool get ready =>
      trusted(origin, allowHttp: allowHttp) &&
      trusted(issuer, allowHttp: allowHttp) &&
      client.isNotEmpty;

  String get deploymentKey => '$origin|$issuer|$client';

  /// For unit tests only.
  factory DeploymentSettings.testing({
    required String api,
    required String issuer,
  }) {
    final settings = DeploymentSettings();
    settings._testApi = api;
    settings._testIssuer = issuer;
    settings._loaded = true;
    return settings;
  }

  Future<void> load() async {
    if (_loaded) return;
    final raw = await _store.read(key: _storageKey);
    if (raw != null) {
      try {
        final json = jsonDecode(raw) as Map<String, dynamic>;
        final host = json['host'];
        if (host is String && host.isNotEmpty) {
          _serverHost = _normalizeHost(host);
        }
      } catch (_) {
        await _store.delete(key: _storageKey);
      }
    }
    if ((_serverHost == null || _serverHost!.isEmpty) &&
        DeploymentDefaults.origin.isNotEmpty) {
      _serverHost = _normalizeHost(DeploymentDefaults.origin);
    }
    _loaded = true;
    notifyListeners();
  }

  Future<void> saveServerHost(String input) async {
    final host = _normalizeHost(input);
    if (host.isEmpty) {
      throw const FormatException('Enter your PC IPv4 address or hostname.');
    }
    _validateHost(host);
    _serverHost = host;
    _testApi = null;
    _testIssuer = null;
    await _store.write(
      key: _storageKey,
      value: jsonEncode({'host': host}),
    );
    notifyListeners();
  }

  Future<void> clearServerHost() async {
    _serverHost = null;
    _testApi = null;
    _testIssuer = null;
    await _store.delete(key: _storageKey);
    if (DeploymentDefaults.origin.isNotEmpty) {
      _serverHost = _normalizeHost(DeploymentDefaults.origin);
    }
    notifyListeners();
  }

  static String _normalizeHost(String input) {
    var value = input.trim();
    if (value.isEmpty) return '';
    if (value.contains('://')) {
      final uri = Uri.tryParse(value);
      if (uri != null && uri.host.isNotEmpty) {
        return uri.host;
      }
    }
    // Strip accidental port or path suffix.
    final slash = value.indexOf('/');
    if (slash > 0) value = value.substring(0, slash);
    final colon = value.indexOf(':');
    if (colon > 0) value = value.substring(0, colon);
    return value.trim();
  }

  static void _validateHost(String host) {
    final ipv4 = RegExp(
      r'^(?:\d{1,3}\.){3}\d{1,3}$',
    );
    final name = RegExp(
      r'^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$',
    );
    if (!ipv4.hasMatch(host) && !name.hasMatch(host)) {
      throw const FormatException('Enter a valid IPv4 address or hostname.');
    }
    if (ipv4.hasMatch(host)) {
      for (final part in host.split('.')) {
        final n = int.parse(part);
        if (n > 255) {
          throw const FormatException('Enter a valid IPv4 address.');
        }
      }
    }
  }
}