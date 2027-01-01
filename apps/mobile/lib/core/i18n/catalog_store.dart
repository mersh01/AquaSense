import 'dart:convert';
import 'dart:io';

import 'package:path_provider/path_provider.dart';

class CachedCatalog {
  CachedCatalog({
    required this.language,
    required this.scope,
    required this.version,
    required this.translations,
  });

  final String language;
  final String scope;
  final String version;
  final Map<String, String> translations;

  Map<String, dynamic> toJson() => {
        'language': language,
        'scope': scope,
        'version': version,
        'translations': translations,
      };

  factory CachedCatalog.fromJson(Map<String, dynamic> json) => CachedCatalog(
        language: json['language'] as String,
        scope: json['scope'] as String,
        version: '${json['version'] ?? ''}',
        translations: Map<String, String>.from(json['translations'] as Map),
      );
}

abstract class CatalogStore {
  Future<CachedCatalog?> read(String scope, String language);
  Future<void> write(CachedCatalog catalog);
}

class MemoryCatalogStore implements CatalogStore {
  final _entries = <String, CachedCatalog>{};

  String _key(String scope, String language) => '$scope::$language';

  @override
  Future<CachedCatalog?> read(String scope, String language) async =>
      _entries[_key(scope, language)];

  @override
  Future<void> write(CachedCatalog catalog) async {
    _entries[_key(catalog.scope, catalog.language)] = catalog;
  }
}

class FileCatalogStore implements CatalogStore {
  FileCatalogStore({Future<Directory> Function()? directory})
      : _directory = directory ?? getApplicationDocumentsDirectory;

  final Future<Directory> Function() _directory;

  Future<File> _file(String scope, String language) async {
    final root = await _directory();
    final folder = Directory('${root.path}/i18n');
    if (!await folder.exists()) {
      await folder.create(recursive: true);
    }
    final safeScope = scope.replaceAll(RegExp(r'[^a-zA-Z0-9._-]'), '_');
    return File('${folder.path}/$safeScope-$language.json');
  }

  @override
  Future<CachedCatalog?> read(String scope, String language) async {
    try {
      final file = await _file(scope, language);
      if (!await file.exists()) return null;
      return CachedCatalog.fromJson(
          jsonDecode(await file.readAsString()) as Map<String, dynamic>);
    } catch (_) {
      return null;
    }
  }

  @override
  Future<void> write(CachedCatalog catalog) async {
    final file = await _file(catalog.scope, catalog.language);
    await file.writeAsString(jsonEncode(catalog.toJson()));
  }
}
