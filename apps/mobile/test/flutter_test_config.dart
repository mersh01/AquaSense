import 'dart:async';
import 'dart:io';

import 'package:aquasense_mobile/core/i18n/i18n.dart';
import 'package:aquasense_mobile/core/i18n/messages.dart';
import 'package:flutter_test/flutter_test.dart';

Future<void> testExecutable(FutureOr<void> Function() testMain) async {
  TestWidgetsFlutterBinding.ensureInitialized();
  final english = decodeCatalog(File('assets/messages/en.json').readAsStringSync());
  final controller = I18nController(english: english);
  await controller.loadBundledEnglish(File('assets/messages/en.json').readAsStringSync());
  i18nLookup = controller;
  await testMain();
}
