import 'package:aquasense_mobile/features/field/detail.dart';
import 'package:aquasense_mobile/features/field/repository.dart';
import 'package:aquasense_mobile/features/field/vault.dart';
import 'package:aquasense_mobile/features/field/work.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _DetailSource extends FieldRepository {
  _DetailSource(this.work, {this.review, bool uploadAllowed = true})
      : super(
          user: 'tech',
          vault: FieldVault('tech', 'utility'),
          authorized: () => true,
          can: (code) => code != 'file.upload' || uploadAllowed,
          get: (path, {query}) async => throw UnimplementedError(),
          upload: (bytes) async => throw UnimplementedError(),
          post: (path, {data}) async => throw UnimplementedError(),
        );
  final Work work;
  final Json? review;
  FieldDraft? saved;
  final sent = <String>[];

  @override
  Future<FieldDetail> detail(String id, {bool requireOnline = false}) async =>
      (work: work, review: review, draft: saved, offline: true);

  @override
  Future<void> save(String id, FieldDraft draft) async {
    saved = draft;
  }

  @override
  Future<String> send(
      Work work, Json? review, FieldDraft draft, String action) async {
    sent.add(action);
    return work.status;
  }
}

Work _work(String type) => Work({
      'id': 'job',
      'issueType': type,
      'updatedAt': '2026-12-19T12:00:00Z',
      'address': 'Pump station',
      'serviceConnectionId': 'service',
      'status': 'IN_PROGRESS',
    });

Future<void> _show(WidgetTester tester, _DetailSource source) async {
  await tester.binding.setSurfaceSize(const Size(390, 2400));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester
      .pumpWidget(MaterialApp(home: OrderDetail(repo: source, id: 'job')));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets(
      'offline edits save locally and cancelling confirmation sends nothing',
      (tester) async {
    final source = _DetailSource(_work('REPAIR'));
    await _show(tester, source);
    expect(find.textContaining('Offline copy'), findsOneWidget);
    await tester.enterText(find.byKey(const ValueKey('notes')), 'Valve sealed');
    await tester.pump(const Duration(milliseconds: 400));
    await tester.pumpAndSettle();
    expect(source.saved?.text('notes'), 'Valve sealed');
    expect(source.sent, isEmpty);
    await tester.tap(find.text('Complete maintenance'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();
    expect(source.sent, isEmpty);
    await tester.tap(find.text('Send inspection note'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Confirm'));
    await tester.pumpAndSettle();
    expect(source.sent, ['NOTE']);
  });

  testWidgets(
      'meter replacement offers review with evidence but never generic completion',
      (tester) async {
    await _show(
        tester,
        _DetailSource(_work('METER_REPLACEMENT'),
            review: {'status': 'REJECTED', 'reason': 'Serial unreadable'}));
    expect(find.text('Serial unreadable'), findsOneWidget);
    expect(find.text('Resubmit field work'), findsOneWidget);
    expect(find.text('Complete maintenance'), findsNothing);
    expect(find.byKey(const ValueKey('oldReading')), findsOneWidget);
    expect(find.text('Find available meters'), findsOneWidget);
  });

  testWidgets('existing review suppresses further edits and submission',
      (tester) async {
    await _show(
        tester,
        _DetailSource(_work('METER_INSTALLATION'),
            review: {'status': 'PENDING_REVIEW'}));
    expect(find.text('Field review • Pending review'), findsOneWidget);
    expect(find.byType(TextFormField), findsNothing);
    expect(find.text('Submit field work'), findsNothing);
    expect(find.text('Complete maintenance'), findsNothing);
  });

  testWidgets(
      'missing upload permission hides photo and field submission actions',
      (tester) async {
    await _show(
        tester, _DetailSource(_work('METER_READING'), uploadAllowed: false));
    expect(find.text('Submit field work'), findsNothing);
    expect(find.text('Take photo'), findsNothing);
    expect(find.textContaining('Additional permission'), findsOneWidget);
  });
}
