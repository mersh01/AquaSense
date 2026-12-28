import 'dart:async';
import 'package:flutter/foundation.dart';
import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'network/aqua_api.dart';
import 'security/keycloak.dart';
export 'network/aqua_api.dart';

enum Workspace { customer, technician }

enum Stage { busy, login, tenant, role, ready, error }

Set<Workspace> workspaces(Set<String> permissions) => {
      if (permissions.contains('portal.account.self.read')) Workspace.customer,
      if (permissions.containsAll(
          {'maintenance.workorder.read', 'maintenance.workorder.field'}))
        Workspace.technician,
    };

typedef EraseFieldData = Future<void> Function(String userId, String tenantId);
final sessionProvider =
    ChangeNotifierProvider<Session>((_) => Session(Keycloak()));

class Session extends ChangeNotifier {
  Session(this._keys, {this.erase});
  final Keycloak _keys;
  final EraseFieldData? erase;
  Stage stage = Stage.busy;
  String? message;
  String userId = '', fullName = '', email = '', tenantId = '';
  List<Map<String, dynamic>> tenants = [];
  Set<String> _permissions = {};
  Workspace? workspace;
  AquaApi? _client;
  Timer? _timer;
  bool offline = false;
  int _generation = 0;
  AquaApi get api => _client!;
  bool can(String code) => _permissions.contains(code);
  Set<Workspace> get roles => workspaces(_permissions);
  String get utility =>
      tenants.firstWhere((t) => t['tenantId'] == tenantId)['tenantName'];

  void _stage(Stage value, [String? error]) {
    stage = value;
    message = error;
    notifyListeners();
  }

  void _reset() {
    ++_generation;
    _timer?.cancel();
    _client?.close();
    _client = null;
    workspace = null;
    offline = false;
    _permissions = {};
    tenantId = '';
  }

  AquaApi _clientFor([String? tenant]) {
    final generation = _generation;
    return AquaApi(_keys.deployment.origin, () async {
      if (generation != _generation) throw const ApiFailure(401);
      try {
        return await _keys.token();
      } on ApiFailure {
        if (generation == _generation) unawaited(logout(expired: true));
        rethrow;
      }
    }, (token) {
      if (generation == _generation && _keys.matches(token)) {
        unawaited(logout(expired: true));
      }
    }, tenant: tenant);
  }

  Future<void> start({bool login = false, bool choose = false}) async {
    _reset();
    final generation = _generation;
    _stage(Stage.busy);
    if (!_keys.deployment.ready) {
      return _stage(Stage.login);
    }
    try {
      if (login) {
        await _keys.login();
      } else if (!await _keys.restore()) {
        return _stage(Stage.login);
      }
      _client = _clientFor();
      final profile = await api.get('users/me');
      if (profile['status'] != 'ACTIVE') throw const ApiFailure(403);
      userId = profile['id'];
      email = profile['email'] ?? '';
      fullName = profile['fullName'] ?? email;
      final memberships = await api.get('users/me/tenants') as List;
      tenants = memberships.cast<Map<String, dynamic>>();
      await _keys.cacheScope(null);
      if (generation != _generation) return;
      if (!choose && tenants.length == 1) {
        return selectTenant(tenants.single);
      }
      _stage(Stage.tenant);
    } on ApiFailure catch (e) {
      if (generation != _generation) return;
      final cached = _keys.scope;
      if (e.status == null && _keys.unexpired && cached != null && !choose) {
        userId = cached['user'];
        fullName = cached['name'];
        email = '';
        tenants = [cached['tenant']];
        tenantId = tenants.single['tenantId'];
        _permissions = Set<String>.from(cached['permissions']);
        _client?.close();
        _client = _clientFor(tenantId);
        offline = true;
        selectRole(Workspace.technician);
        return;
      }
      if (e.status != null) await _keys.cacheScope(null);
      _stage(Stage.error, e.toString());
    } on FlutterAppAuthUserCancelledException {
      if (generation == _generation) {
        _stage(
          Stage.login,
          'Sign-in was not completed. Finish login in the browser until AquaSense opens again, '
          'or clear the Keycloak user\'s required action "Update Password" (set a non-temporary password).',
        );
      }
    } on FlutterAppAuthPlatformException catch (e) {
      if (generation == _generation) {
        final detail = e.details.localizedDescription ??
            e.details.errorDescription ??
            e.message;
        _stage(
          Stage.login,
          detail ??
              'Sign-in failed. Check PC server address, Wi‑Fi, and that Keycloak allows '
              'redirect ${DeploymentDefaults.redirect}.',
        );
      }
    } catch (e) {
      if (generation == _generation) {
        _stage(
          login ? Stage.login : Stage.error,
          login
              ? 'Could not finish sign-in ($e). If Keycloak asked to change your password, '
                  'complete that in the browser, then try again.'
              : 'Could not open your account. Check your connection or sign in again.',
        );
      }
    }
  }

  Future<void> selectTenant(Map<String, dynamic> tenant) async {
    if (!tenants.contains(tenant)) return;
    _reset();
    _stage(Stage.busy);
    final generation = _generation;
    tenantId = tenant['tenantId'];
    _client = _clientFor(tenantId);
    try {
      final response = await api.get('users/me/permissions');
      if (response['tenantId'] != tenantId) throw const ApiFailure(403);
      _permissions = Set<String>.from(response['permissionCodes']);
      if (roles.contains(Workspace.technician)) {
        await _keys.cacheScope({
          'tenant': tenant,
          'user': userId,
          'name': fullName,
          'permissions': _permissions.toList()
        });
      }
      if (generation != _generation) return;
      if (roles.length == 1) {
        selectRole(roles.single);
      } else {
        _stage(Stage.role);
      }
    } catch (e) {
      if (generation == _generation) {
        _stage(Stage.error,
            e is ApiFailure ? '$e' : 'Could not load permissions.');
      }
    }
  }

  void selectRole(Workspace role) {
    if (!roles.contains(role) || (offline && role != Workspace.technician)) {
      return;
    }
    workspace = role;
    _timer?.cancel();
    _timer = Timer.periodic(const Duration(seconds: 20), (_) => checkExpiry());
    _stage(Stage.ready);
  }

  Future<void> checkExpiry() async {
    if (stage == Stage.ready && !_keys.unexpired) {
      try {
        await api.token();
      } on ApiFailure {
        // The scoped client has already closed the expired session.
      }
    }
  }

  Future<void> logout({bool expired = false}) async {
    final ids = tenants.map((t) => t['tenantId'] as String).toSet();
    final user = userId;
    _reset();
    _stage(Stage.busy);
    tenants = [];
    userId = fullName = email = '';
    var failed = false;
    try {
      await _keys.logout(browser: !expired);
    } catch (_) {
      failed = true;
    }
    if (!expired && user.isNotEmpty) {
      for (final tenant in ids) {
        try {
          await erase?.call(user, tenant);
        } catch (_) {
          failed = true;
        }
      }
    }
    _stage(
        Stage.login,
        failed
            ? 'Sign-out was incomplete. Check device storage and end your browser session.'
            : expired
                ? const ApiFailure(401).toString()
                : null);
  }

  @override
  void dispose() {
    _reset();
    super.dispose();
  }
}
