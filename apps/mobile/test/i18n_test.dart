import 'dart:io';

import 'package:aquasense_mobile/core/i18n/catalog_store.dart';
import 'package:aquasense_mobile/core/i18n/i18n.dart';
import 'package:aquasense_mobile/core/i18n/messages.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  final english = decodeCatalog(File('assets/messages/en.json').readAsStringSync());

  test('bundled English catalog has stable keys and matching web copy', () {
    final web = decodeCatalog(File('../web/messages/en.json').readAsStringSync());
    expect(english.keys.toSet(), web.keys.toSet());
    expect(english['public.signIn.title'], 'Sign in');
    expect(english['mobile.nav.home'], 'Home');
    for (final entry in english.entries) {
      expect(entry.key, matches(RegExp(r'^[a-z][a-zA-Z0-9]*(\.[a-zA-Z0-9]+)+$')));
      expect(entry.value.trim(), isNotEmpty);
      expect(entry.value.contains('<'), isFalse);
    }
  });

  test('referenced mobile keys exist in the English catalog', () {
    final missing = <String>{};
    final pattern = RegExp(r"""t\(\s*'([a-z][a-zA-Z0-9]*(?:\.[a-zA-Z0-9]+)+)'""");
    for (final file in Directory('lib').listSync(recursive: true).whereType<File>()) {
      if (!file.path.endsWith('.dart')) continue;
      for (final match in pattern.allMatches(file.readAsStringSync())) {
        if (!english.containsKey(match.group(1))) {
          missing.add('${match.group(1)} (${file.path})');
        }
      }
    }
    expect(missing, isEmpty);
  });

  test('overlay keeps English when placeholders change', () {
    final merged = mergeCatalog(english, {
      'public.signIn.welcome': 'Welcome, {name}',
      'public.signIn.title': 'ግባ',
      'mobile.nav.home': '',
      'unknown.key': 'Nope',
    });
    expect(merged['public.signIn.welcome'], english['public.signIn.welcome']);
    expect(merged['public.signIn.title'], 'ግባ');
    expect(merged['mobile.nav.home'], 'Home');
    expect(merged.containsKey('unknown.key'), isFalse);
  });

  test('cached translations remain available offline', () async {
    final store = MemoryCatalogStore();
    await store.write(CachedCatalog(
      language: 'am',
      scope: 'public',
      version: '2',
      translations: {'public.signIn.title': 'ግባ'},
    ));
    final i18n = I18nController(store: store, english: english);
    await i18n.loadBundledEnglish(File('assets/messages/en.json').readAsStringSync());
    i18n.locale = 'am';
    await i18n.refresh();
    expect(i18n.t('public.signIn.title'), 'ግባ');
    expect(i18n.t('mobile.nav.home'), 'Home');
  });
}
