import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../session.dart';
import 'i18n.dart';

class LanguagePicker extends ConsumerWidget {
  const LanguagePicker({super.key, this.compact = false});
  final bool compact;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final i18n = ref.watch(i18nProvider);
    final session = ref.watch(sessionProvider);
    final current = i18n.languages.any((language) => language.code == i18n.locale)
        ? i18n.locale
        : defaultLocaleSafe(i18n);
    return InputDecorator(
      decoration: InputDecoration(
        labelText: i18n.t('common.language'),
        isDense: compact,
      ),
      child: DropdownButtonHideUnderline(
        child: DropdownButton<String>(
          isExpanded: true,
          value: current,
          items: [
            for (final language in i18n.languages)
              DropdownMenuItem(value: language.code, child: Text(language.name)),
          ],
          onChanged: (value) {
            if (value == null) return;
            i18n.setLocale(value, session: session);
          },
        ),
      ),
    );
  }

  String defaultLocaleSafe(I18nController i18n) =>
      i18n.languages.isEmpty ? i18n.locale : i18n.languages.first.code;
}
