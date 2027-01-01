import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:http_parser/http_parser.dart';

import '../../core/i18n/i18n.dart';
import '../../core/session.dart';

typedef Json = Map<String, dynamic>;

const accountPermission = 'portal.account.self.read';
const usagePermission = 'portal.consumption.self.read';
const contactPermission = 'portal.account.self.contact';

enum Resource {
  meters('me/portal/meters', accountPermission, 'mobile.portal.meters'),
  tickets('me/support/tickets', 'support.ticket.self.read', 'mobile.portal.tickets',
      create: 'support.ticket.self.create'),
  requests('me/portal/service-requests', 'portal.request.self.read',
      'mobile.portal.requests',
      create: 'portal.request.self.create'),
  invoices('me/portal/invoices', 'portal.invoice.self.read', 'mobile.portal.invoices'),
  payments('me/portal/payments', 'portal.invoice.self.read', 'mobile.portal.payments');

  const Resource(this.path, this.read, this.titleKey, {this.create});
  final String path;
  final String read;
  final String titleKey;
  final String? create;
  String get title => t(titleKey);
}

Map<String, String> get issueTypes => {
      'METER_INSTALLATION': t('mobile.portal.issueInstall'),
      'METER_REPLACEMENT': t('mobile.portal.issueReplace'),
      'METER_READING': t('mobile.portal.issueReading'),
      'MAINTENANCE': t('mobile.portal.issueMaintenance'),
      'LEAK_REPORT': t('mobile.portal.issueLeak'),
      'METER_CHECK': t('mobile.portal.issueCheck'),
      'RECONNECTION': t('mobile.portal.issueReconnect'),
      'OTHER': t('mobile.portal.issueOther'),
    };

Map<String, String> get ticketCategories => {
      'SERVICE': t('support.categoryService'),
      'BILLING': t('support.categoryBilling'),
      'TECHNICAL': t('support.categoryTechnical'),
      'OTHER': t('support.categoryOther'),
    };

List<Json> records(dynamic values) => (values as List).cast<Json>();

class PortalPage {
  PortalPage(Json data)
      : rows = records(data['content']),
        page = data['page'] as int,
        total = data['totalPages'] as int;

  final List<Json> rows;
  final int page;
  final int total;
}

typedef PageKey = (Resource, int, int);
typedef DetailKey = (Resource, String);
typedef UsageKey = (String, int);

// The account and all its child queries live only for this scoped client.
final portalProvider = Provider.autoDispose((ref) {
  final session = ref.watch(sessionProvider);
  if (session.tenantId.isEmpty || !session.can(accountPermission)) {
    throw const ApiFailure(403);
  }
  return Portal(session.api, session.can);
});

final accountProvider = FutureProvider.autoDispose<Json>(
    (ref) => ref.watch(portalProvider).account());

final pagesProvider = FutureProvider.autoDispose.family<PortalPage, PageKey>(
    (ref, key) => ref.watch(portalProvider).list(key.$1, key.$2, key.$3));

final detailProvider = FutureProvider.autoDispose.family<Json, DetailKey>(
    (ref, key) => ref.watch(portalProvider).detail(key.$1, key.$2));

final usageProvider = FutureProvider.autoDispose.family<Json, UsageKey>(
    (ref, key) => ref.watch(portalProvider).usage(key.$1, key.$2));

class Portal {
  Portal(this._api, this._can);
  final AquaApi _api;
  final bool Function(String) _can;

  void _require(String? permission) {
    if (permission == null || !_can(permission)) throw const ApiFailure(403);
  }

  Future<Json> account() async {
    _require(accountPermission);
    return await _api.get('me/portal/account') as Json;
  }

  Future<PortalPage> list(Resource resource, int page, int size) async {
    _require(resource.read);
    final data =
        await _api.get(resource.path, query: {'page': page, 'size': size});
    return PortalPage(data as Json);
  }

  Future<Json> detail(Resource resource, String id) async {
    _require(resource.read);
    return await _api.get('${resource.path}/$id') as Json;
  }

  Future<Json> usage(String connectionId, int days) async {
    _require(usagePermission);
    return await _api.get('${Resource.meters.path}/$connectionId/usage',
        query: {'days': days}) as Json;
  }

  Future<void> submit(Resource resource, Json payload) async {
    _require(resource.create);
    await _api.post(resource.path, data: payload);
  }

  Future<void> updateContact(Map<String, String> fields) async {
    _require(contactPermission);
    await _api.patch('me/portal/account/contact', data: fields);
  }

  Future<Json> messages(String ticketId, int page) async {
    _require(Resource.tickets.read);
    return await _api.get('me/support/tickets/$ticketId/messages',
        query: {'page': page, 'size': 20}) as Json;
  }

  Future<void> reply(String ticketId, String operationId, String body,
      Uint8List? photo) async {
    _require(Resource.tickets.create);
    await _api.post('me/support/tickets/$ticketId/messages',
        data: FormData.fromMap({
          'operationId': operationId,
          'body': body,
          if (photo != null)
            'photo': MultipartFile.fromBytes(photo,
                filename: 'ticket.jpg', contentType: MediaType('image', 'jpeg')),
        }));
  }

  Future<Uint8List> messagePhoto(String ticketId, String messageId) async {
    _require(Resource.tickets.read);
    return _api.photo('me/support/tickets/$ticketId/messages/$messageId/photo');
  }
}

String requestDescription({
  required String address,
  required String contact,
  required String notes,
  String? coordinates,
}) =>
    [
      'Address: ${address.trim()}',
      'Contact: ${contact.trim()}',
      if (coordinates != null) 'GPS: $coordinates',
      'Notes: ${notes.trim()}',
    ].join('\n');

String? validateContact(String field, String value) {
  if (value.isEmpty) return t('mobile.portal.keepOriginal');
  if (field == 'phone' &&
      (value.length > 30 ||
          !RegExp(r'^\+?[0-9](?:[ .()\-]*[0-9]){5,14}$').hasMatch(value))) {
    return t('mobile.portal.invalidPhone');
  }
  if (field == 'email' &&
      (value.length > 255 ||
          !RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$').hasMatch(value))) {
    return t('mobile.portal.invalidEmail');
  }
  if (field == 'address' &&
      (value.length > 2000 || value.contains(RegExp(r'[\x00-\x1f\x7f]')))) {
    return t('mobile.portal.invalidText');
  }
  return null;
}
