import 'package:flutter/material.dart';
import 'brand.dart';
import 'i18n/i18n.dart';
import 'network/aqua_api.dart';

ThemeData aquaTheme() {
  final palette = ColorScheme.fromSeed(seedColor: AquaColors.brand)
      .copyWith(primary: AquaColors.brand, onSurface: AquaColors.ink);
  return ThemeData(
    useMaterial3: true,
    colorScheme: palette,
    scaffoldBackgroundColor: const Color(0xffF2F7F9),
    appBarTheme: const AppBarTheme(
        backgroundColor: AquaColors.ink, foregroundColor: Colors.white),
    inputDecorationTheme: const InputDecorationTheme(
        border: OutlineInputBorder(), filled: true, fillColor: Colors.white),
    filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
            minimumSize: const Size(80, 50),
            shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(14)))),
    cardTheme: CardTheme(
        elevation: 0,
        color: Colors.white,
        margin: const EdgeInsets.symmetric(vertical: 6),
        shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(18),
            side: const BorderSide(color: Color(0xffDCE8EB)))),
  );
}

class SectionCard extends StatelessWidget {
  const SectionCard({super.key, this.title, required this.child});
  final String? title;
  final Widget child;
  @override
  Widget build(BuildContext context) => Card(
      child: Padding(
          padding: const EdgeInsets.all(16),
          child:
              Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            if (title != null)
              Padding(
                  padding: const EdgeInsets.only(bottom: 12),
                  child: Text(title!,
                      style: Theme.of(context).textTheme.titleMedium)),
            child,
          ])));
}

class EmptyNotice extends StatelessWidget {
  const EmptyNotice(this.message, {super.key});
  final String message;
  @override
  Widget build(BuildContext context) => Padding(
      padding: const EdgeInsets.all(20),
      child: Text(message, textAlign: TextAlign.center));
}

class ErrorNotice extends StatelessWidget {
  const ErrorNotice(this.error, this.retry, {super.key});
  final Object error;
  final VoidCallback retry;
  @override
  Widget build(BuildContext context) =>
      Column(mainAxisSize: MainAxisSize.min, children: [
        EmptyNotice(error is ApiFailure || error is String
            ? '$error'
            : t('mobile.errors.unableToLoad')),
        OutlinedButton.icon(
            onPressed: retry,
            icon: const Icon(Icons.refresh),
            label: Text(t('mobile.errors.tryAgain')))
      ]);
}

Future<bool> confirmAction(
        BuildContext context, String title, String message) async =>
    await showDialog<bool>(
        context: context,
        builder: (context) =>
            AlertDialog(title: Text(title), content: Text(message), actions: [
              TextButton(
                  onPressed: () => Navigator.pop(context, false),
                  child: Text(t('common.cancel'))),
              FilledButton(
                  onPressed: () => Navigator.pop(context, true),
                  child: Text(t('common.confirm'))),
            ])) ??
    false;
