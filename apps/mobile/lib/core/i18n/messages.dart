import 'dart:convert';

const defaultLocale = 'en';
const languageStorageKey = 'aquasense.language';

final _placeholder = RegExp(r'\{([a-zA-Z0-9_]+)\}');
final _localePattern = RegExp(r'^[a-z]{2}$');

String? normalizeLocale(String? value) {
  if (value == null) return null;
  var normalized = value.trim().toLowerCase();
  if (normalized.isEmpty) return null;
  final comma = normalized.indexOf(',');
  if (comma >= 0) normalized = normalized.substring(0, comma);
  final semicolon = normalized.indexOf(';');
  if (semicolon >= 0) normalized = normalized.substring(0, semicolon);
  if (normalized.length > 2 && normalized[2] == '-') {
    normalized = normalized.substring(0, 2);
  }
  return _localePattern.hasMatch(normalized) ? normalized : null;
}

Map<String, String> flattenMessages(Map<String, dynamic> tree, [String prefix = '']) {
  final flat = <String, String>{};
  tree.forEach((key, value) {
    final path = prefix.isEmpty ? key : '$prefix.$key';
    if (value is String) {
      flat[path] = value;
    } else if (value is Map) {
      flat.addAll(flattenMessages(Map<String, dynamic>.from(value), path));
    }
  });
  return flat;
}

String placeholders(String value) {
  final names = _placeholder.allMatches(value).map((match) => match.group(1)!).toList()
    ..sort();
  return names.join(',');
}

Map<String, String> mergeCatalog(
    Map<String, String> english, Map<String, String> overlay) {
  final merged = Map<String, String>.from(english);
  overlay.forEach((key, value) {
    final base = english[key];
    if (base == null || value.trim().isEmpty) return;
    if (placeholders(base) != placeholders(value)) return;
    merged[key] = value;
  });
  return merged;
}

String interpolate(String template, [Map<String, Object?>? parameters]) {
  if (parameters == null || parameters.isEmpty) return template;
  return template.replaceAllMapped(_placeholder, (match) {
    final value = parameters[match.group(1)];
    return value == null ? match.group(0)! : '$value';
  });
}

Map<String, String> decodeCatalog(String source) =>
    flattenMessages(jsonDecode(source) as Map<String, dynamic>);
