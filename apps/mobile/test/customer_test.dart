import 'package:aquasense_mobile/core/session.dart';
import 'package:aquasense_mobile/core/widgets.dart';
import 'package:aquasense_mobile/features/customer/conversation.dart';
import 'package:aquasense_mobile/features/customer/customer.dart';
import 'package:aquasense_mobile/features/customer/portal.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _Api extends Fake implements AquaApi {
  final reads = <String>[];
  final writes = <(String, Object?)>[];
  final responses = <String, Json>{};
  bool fail = false;

  @override
  Future<dynamic> get(String path, {Json? query}) async {
    reads.add(path);
    if (fail) throw const ApiFailure(403);
    if (path == 'me/portal/account') {
      return {
        'customer': {
          'fullName': 'Customer A',
          'customerNumber': 'A',
          'phone': '+251911111111',
        },
        'accounts': [],
        'connections': [
          {
            'id': 'mine',
            'connectionNumber': 'SC1',
            'serviceAddress': 'Hill Road'
          }
        ],
      };
    }
    if (responses.containsKey(path)) return responses[path];
    if (path.endsWith('/messages')) {
      return {
        'page': 0,
        'totalPages': 1,
        'content': [
          {
            'id': 'm1',
            'authorType': 'STAFF',
            'body': 'Please send a photo of the meter.',
            'hasPhoto': false,
          }
        ],
      };
    }
    final page = query?['page'] ?? 0;
    return {
      'page': page,
      'totalPages': 2,
      'content': [
        if (path == Resource.invoices.path)
          {
            'id': 'i',
            'invoiceNumber': 'BILL-$page',
            'status': 'ISSUED',
            'balanceDue': '9007199254740993.01',
            'currencyCode': 'ETB',
            'dueDate': '2026-12-30',
          },
      ]
    };
  }

  @override
  Future<dynamic> post(String path, {Object? data}) async {
    writes.add((path, data));
    return {'id': 'saved'};
  }

  @override
  Future<dynamic> patch(String path, {Object? data}) async {
    writes.add((path, data));
    return null;
  }
}

class _Session extends ChangeNotifier implements Session {
  _Session(this.api, this._grants);
  @override
  final _Api api;
  final Set<String> _grants;
  @override
  String tenantId = 'tenant';
  @override
  bool can(String code) => code == accountPermission || _grants.contains(code);

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

Future<void> _open(
    WidgetTester tester, _Api api, Widget body, Set<String> grants) async {
  await tester.pumpWidget(ProviderScope(
      overrides: [sessionProvider.overrideWith((_) => _Session(api, grants))],
      child: MaterialApp(theme: aquaTheme(), home: Scaffold(body: body))));
  await tester.pumpAndSettle();
}

Future<void> _tap(WidgetTester tester, String text) async {
  await tester.ensureVisible(find.text(text));
  await tester.pumpAndSettle();
  await tester.tap(find.text(text));
  await tester.pumpAndSettle();
}

void main() {
  test('validates contact changes and only adds GPS when selected', () {
    expect(validateContact('phone', 'bad'), isNotNull);
    expect(validateContact('phone', '+251 911 111 111'), isNull);
    expect(validateContact('email', 'invalid'), isNotNull);
    expect(validateContact('address', 'a\nb'), isNotNull);
    expect(requestDescription(address: 'A', contact: 'B', notes: ' C '),
        'Address: A\nContact: B\nNotes: C');
    expect(
        requestDescription(
            address: 'A', contact: 'B', notes: 'C', coordinates: '8.1, 39.1'),
        contains('GPS: 8.1, 39.1'));
    expect(
        issueTypes.keys,
        containsAll([
          'METER_INSTALLATION',
          'METER_REPLACEMENT',
          'METER_READING',
          'MAINTENANCE'
        ]));
  });

  test('unavailable capabilities never access the transport', () async {
    final api = _Api();
    final portal = Portal(api, (_) => false);
    await expectLater(
        portal.list(Resource.payments, 0, 5), throwsA(isA<ApiFailure>()));
    await expectLater(
        portal.updateContact({'phone': '123456'}), throwsA(isA<ApiFailure>()));
    expect(api.reads, isEmpty);
    expect(api.writes, isEmpty);
  });

  testWidgets('view-only profile hides edit and shows linked contact',
      (tester) async {
    await _open(tester, _Api(), const CustomerContactPanel(), {});
    expect(find.textContaining('+251911111111'), findsOneWidget);
    expect(find.text('Edit contact details'), findsNothing);
  });

  testWidgets('edits only changed fields and never posts a customer ID',
      (tester) async {
    final api = _Api();
    await _open(tester, api, const CustomerContactPanel(), {contactPermission});
    await _tap(tester, 'Edit contact details');
    await tester.enterText(find.byType(TextFormField).at(1), 'bad');
    await _tap(tester, 'Save changes');
    expect(find.text('Enter a valid email address.'), findsOneWidget);
    await tester.enterText(find.byType(TextFormField).at(1), 'new@example.com');
    await _tap(tester, 'Save changes');
    await _tap(tester, 'Confirm');
    expect(api.writes.single.$1, 'me/portal/account/contact');
    expect(api.writes.single.$2, {'email': 'new@example.com'});
  });

  testWidgets(
      'paginates exact invoice balances and shows no simulated checkout',
      (tester) async {
    final api = _Api();
    await _open(
        tester, api, const CustomerPage(tab: 3), {Resource.invoices.read});
    expect(find.textContaining('9007199254740993.01 ETB'), findsOneWidget);
    await tester.tap(find.byTooltip('Next invoices'));
    await tester.pumpAndSettle();
    expect(find.textContaining('BILL-1'), findsOneWidget);
    expect(find.textContaining('Pay now'), findsNothing);
    expect(api.writes, isEmpty);
  });

  testWidgets('meter usage uses connection ID, units and bounded server totals',
      (tester) async {
    final api = _Api();
    api.responses[Resource.meters.path] = {
      'page': 0,
      'totalPages': 1,
      'content': [
        {
          'connection': {
            'id': 'mine',
            'connectionNumber': 'SC1',
            'status': 'ACTIVE'
          },
          'meter': {
            'serialNumber': 'SN-1',
            'installationId': 'installation',
            'status': 'ACTIVE'
          },
        }
      ]
    };
    api.responses['me/portal/meters/mine/usage'] = {
      'installationId': 'installation',
      'latest': {'readingValue': '100.100', 'readingUnit': 'L'},
      'consumption': {
        'unit': 'L',
        'billableIntervalCount': 1,
        'billableConsumption': '10.100',
        'anomalyIntervalCount': 0
      },
    };
    await _open(tester, api, const CustomerPage(tab: 1), {usagePermission});
    await _tap(tester, 'SC1 · SN-1');
    expect(find.textContaining('100.100 L'), findsOneWidget);
    expect(find.text('10.100 L'), findsOneWidget);
    expect(api.reads.last, 'me/portal/meters/mine/usage');
  });

  testWidgets(
      'service form requires notes, confirms and sends linked request without GPS',
      (tester) async {
    final api = _Api();
    await _open(
        tester, api, const CustomerPage(tab: 2), {Resource.requests.create!});
    await _tap(tester, 'Request a meter or service');
    await _tap(tester, 'Submit request');
    expect(find.text('Enter notes.'), findsOneWidget);
    expect(api.writes, isEmpty);
    await tester.enterText(find.byType(TextFormField).last, 'At the gate');
    await _tap(tester, 'Submit request');
    await _tap(tester, 'Confirm');
    expect(api.writes.single.$1, 'me/portal/service-requests');
    expect(api.writes.single.$2, {
      'serviceConnectionId': 'mine',
      'priority': 'NORMAL',
      'issueType': 'METER_INSTALLATION',
      'description':
          'Address: Hill Road\nContact: +251911111111\nNotes: At the gate',
    });
  });

  testWidgets('ticket payload uses category and subject, not issueType',
      (tester) async {
    final api = _Api();
    await _open(
        tester, api, const CustomerPage(tab: 2), {Resource.tickets.create!});
    await _tap(tester, 'New support ticket');
    await tester.enterText(find.byType(TextFormField).first, 'Subject');
    await tester.enterText(find.byType(TextFormField).last, 'Please check');
    await _tap(tester, 'Open ticket');
    await _tap(tester, 'Confirm');
    expect(api.writes.single.$1, 'me/support/tickets');
    expect(api.writes.single.$2, {
      'serviceConnectionId': 'mine',
      'priority': 'NORMAL',
      'category': 'SERVICE',
      'subject': 'Subject',
      'description': 'Please check',
    });
  });

  testWidgets('notifications retry and poll only authorized sources',
      (tester) async {
    final api = _Api()..fail = true;
    await _open(
        tester, api, const CustomerPage(tab: 4), {Resource.tickets.read});
    expect(api.reads, ['me/support/tickets']);
    api.fail = false;
    await _tap(tester, 'Try again');
    expect(find.text('No support tickets here.'), findsOneWidget);
    await tester.pump(const Duration(minutes: 1));
    await tester.pumpAndSettle();
    expect(api.reads, List.filled(3, 'me/support/tickets'));
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('ticket reply stays local until confirmation and closed tickets cannot reply',
      (tester) async {
    final api = _Api();
    await _open(
        tester,
        api,
        const TicketConversation(ticketId: 't1', status: 'OPEN'),
        {Resource.tickets.read, Resource.tickets.create!});
    expect(find.text('Please send a photo of the meter.'), findsOneWidget);
    await tester.enterText(find.byType(TextField), 'The seal is intact.');
    await _tap(tester, 'Send reply');
    expect(api.writes, isEmpty);
    await _tap(tester, 'Cancel');
    expect(api.writes, isEmpty);
    await _tap(tester, 'Send reply');
    await _tap(tester, 'Confirm');
    expect(api.writes.single.$1, 'me/support/tickets/t1/messages');

    await _open(tester, _Api(),
        const TicketConversation(ticketId: 't1', status: 'CLOSED'), {
      Resource.tickets.read,
      Resource.tickets.create!
    });
    expect(find.text('This ticket is no longer open for replies.'),
        findsOneWidget);
    expect(find.text('Send reply'), findsNothing);
  });
}
