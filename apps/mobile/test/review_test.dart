import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/features/review/reviews.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _EvidenceApi extends Fake implements AquaApi {
  final writes = <Object?>[];
  @override
  Future<dynamic> post(String path, {Object? data}) async {
    expect(path, 'me/portal/work-reviews/review/decision');
    writes.add(data);
    return {'status': 'REJECTED'};
  }
}

class _LinkedSession extends ChangeNotifier implements Session {
  _LinkedSession(this.edit);
  final bool edit;
  @override
  final _EvidenceApi api = _EvidenceApi();
  @override
  bool can(String code) => code == 'portal.request.self.create' && edit;
  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  Future<_LinkedSession> show(WidgetTester tester, {required bool edit}) async {
    final session = _LinkedSession(edit);
    await tester.pumpWidget(ProviderScope(
        overrides: [sessionProvider.overrideWith((_) => session)],
        child: const MaterialApp(
            home: WorkEvidence({
          'status': 'PENDING_REVIEW',
          'id': 'review',
          'photoCount': 0,
          'issueType': 'METER_INSTALLATION',
          'serialNumber': 'SN-1',
          'reading': '0.120000',
          'latitude': '9',
          'longitude': '38',
          'measuredAt': '2026-12-16T12:00:00Z'
        }))));
    return session;
  }

  testWidgets(
      'read-only review displays exact evidence without decision controls',
      (tester) async {
    await show(tester, edit: false);
    expect(find.textContaining('0.120000'), findsOneWidget);
    expect(find.text('Approve work'), findsNothing);
    expect(find.text('Reject work'), findsNothing);
  });

  testWidgets(
      'rejection requires reason and confirmation, never calls activation',
      (tester) async {
    final session = await show(tester, edit: true);
    final reject = find.text('Reject work');
    await tester.ensureVisible(reject);
    await tester.tap(reject);
    await tester.pump();
    expect(session.api.writes, isEmpty);
    await tester.enterText(find.byType(TextField), 'Seal missing');
    await tester.ensureVisible(reject);
    await tester.tap(reject);
    await tester.pumpAndSettle();
    expect(session.api.writes, isEmpty);
    await tester.tap(find.text('Confirm'));
    await tester.pumpAndSettle();
    expect(session.api.writes, [
      {'approve': false, 'reason': 'Seal missing'}
    ]);
  });
}
