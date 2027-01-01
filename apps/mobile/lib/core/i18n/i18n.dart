import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../deployment.dart';
import '../session.dart';
import 'catalog_store.dart';
import 'messages.dart';

class LanguageOption {
  const LanguageOption(this.code, this.name);
  final String code;
  final String name;
}

class I18nController extends ChangeNotifier {
  I18nController({
    CatalogStore? store,
    FlutterSecureStorage? preferences,
    Dio? dio,
    Map<String, String>? english,
  })  : _store = store ?? FileCatalogStore(),
        _preferences = preferences ??
            const FlutterSecureStorage(
              aOptions: AndroidOptions(encryptedSharedPreferences: true),
            ),
        _dio = dio ?? Dio(),
        _english = english ?? {} {
    _messages = Map<String, String>.from(_english);
  }

  final CatalogStore _store;
  final FlutterSecureStorage _preferences;
  final Dio _dio;
  Map<String, String> _english;
  Map<String, String> _messages = {};
  String locale = defaultLocale;
  List<LanguageOption> languages = const [LanguageOption('en', 'English')];
  String? _tenantId;
  String? _origin;
  Future<String> Function()? _token;
  bool _ready = false;

  bool get ready => _ready;
  Map<String, String> get english => _english;

  String t(String key, [Map<String, Object?>? parameters]) {
    final template = _messages[key] ?? _english[key] ?? key;
    return interpolate(template, parameters);
  }

  Future<void> loadBundledEnglish([String? source]) async {
    final json = source ?? await rootBundle.loadString('assets/messages/en.json');
    _english = decodeCatalog(json);
    _messages = Map<String, String>.from(_english);
    _ready = true;
    notifyListeners();
  }

  Future<void> restoreLocale() async {
    try {
      final saved = normalizeLocale(await _preferences.read(key: languageStorageKey));
      if (saved != null) locale = saved;
    } catch (_) {
      locale = defaultLocale;
    }
    await _applyCachedOrEnglish();
  }

  void bindDeployment(DeploymentSettings deployment) {
    _origin = deployment.ready ? deployment.origin : null;
  }

  Future<void> bindSession(Session session) async {
    _tenantId = session.tenantId.isEmpty ? null : session.tenantId;
    final signedIn = session.stage == Stage.ready ||
        session.stage == Stage.tenant ||
        session.stage == Stage.role;
    _token = signedIn && session.tenantId.isNotEmpty
        ? () => session.api.token()
        : signedIn
            ? () => session.api.token()
            : null;
    if (signedIn) {
      try {
        final profileLanguage = normalizeLocale(
            (await session.api.get('users/me') as Map)['preferredLanguage'] as String?);
        if (profileLanguage != null) {
          locale = profileLanguage;
          await _preferences.write(key: languageStorageKey, value: locale);
        }
      } catch (_) {
        // Keep the saved device language when the profile cannot be read.
      }
    }
    await refresh();
  }

  Future<void> setLocale(String language, {Session? session}) async {
    final next = normalizeLocale(language) ?? defaultLocale;
    locale = next;
    try {
      await _preferences.write(key: languageStorageKey, value: locale);
    } catch (_) {}
    await _applyCachedOrEnglish();
    if (session != null && session.stage == Stage.ready) {
      try {
        await session.api.patch('users/me', data: {'preferredLanguage': locale});
      } catch (_) {}
    }
    await refresh();
  }

  Future<void> refresh() async {
    await _loadLanguages();
    await _downloadCatalog();
  }

  Future<void> _loadLanguages() async {
    try {
      if (_tenantId != null && _token != null && _origin != null) {
        final response = await _authorizedGet('translations/languages');
        final rows = (response as List).cast<Map<String, dynamic>>();
        languages = [
          for (final row in rows)
            if (row['enabled'] != false)
              LanguageOption('${row['code']}', '${row['name'] ?? row['code']}')
        ];
      } else if (_origin != null) {
        final response = await _dio.get<List<dynamic>>(
          '$_origin/api/v1/public/languages',
          options: Options(headers: {'Accept': 'application/json'}),
        );
        languages = [
          for (final row in response.data ?? const [])
            LanguageOption('${row['code']}', '${row['name'] ?? row['code']}')
        ];
      }
      if (languages.every((language) => language.code != locale)) {
        languages = [...languages, LanguageOption(locale, locale)];
      }
      if (languages.isEmpty) {
        languages = const [LanguageOption('en', 'English')];
      }
      notifyListeners();
    } catch (_) {
      if (languages.every((language) => language.code != locale)) {
        languages = [
          const LanguageOption('en', 'English'),
          if (locale != 'en') LanguageOption(locale, locale),
        ];
        notifyListeners();
      }
    }
  }

  Future<void> _downloadCatalog() async {
    final scope = _tenantId ?? 'public';
    try {
      final Map<String, dynamic> body;
      if (_tenantId != null && _token != null) {
        body = Map<String, dynamic>.from(
            await _authorizedGet('translations', query: {'language': locale}) as Map);
      } else if (_origin != null) {
        final response = await _dio.get<Map<String, dynamic>>(
          '$_origin/api/v1/public/translations',
          queryParameters: {'language': locale},
        );
        body = response.data ?? {};
      } else {
        await _applyCachedOrEnglish();
        return;
      }
      final translations = Map<String, String>.from(body['translations'] as Map? ?? {});
      await _store.write(CachedCatalog(
        language: locale,
        scope: scope,
        version: '${body['version'] ?? ''}',
        translations: translations,
      ));
      _messages = mergeCatalog(_english, translations);
      notifyListeners();
    } catch (_) {
      await _applyCachedOrEnglish();
    }
  }

  Future<void> _applyCachedOrEnglish() async {
    final cached = await _store.read(_tenantId ?? 'public', locale) ??
        await _store.read('public', locale);
    _messages = cached == null
        ? Map<String, String>.from(_english)
        : mergeCatalog(_english, cached.translations);
    notifyListeners();
  }

  Future<dynamic> _authorizedGet(String path, {Map<String, dynamic>? query}) async {
    final token = await _token!();
    final response = await _dio.get<dynamic>(
      '$_origin/api/v1/$path',
      queryParameters: query,
      options: Options(headers: {
        'Authorization': 'Bearer $token',
        if (_tenantId != null) 'X-Tenant-ID': _tenantId,
        'Accept': 'application/json',
      }),
    );
    return response.data;
  }
}

final i18nProvider =
    ChangeNotifierProvider<I18nController>((_) => i18nLookup ?? I18nController());

String t(String key, [Map<String, Object?>? parameters]) =>
    i18nLookup?.t(key, parameters) ?? key;

I18nController? i18nLookup;
