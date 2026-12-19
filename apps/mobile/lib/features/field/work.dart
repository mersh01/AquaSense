import 'package:uuid/uuid.dart';

import 'vault.dart';

class FieldIssue implements Exception {
  const FieldIssue(this.message);
  final String message;
  @override
  String toString() => message;
}

class AccessLost extends FieldIssue {
  const AccessLost()
      : super('Access unavailable. Reconnect and verify your assignment.');
}

class Work {
  Work(this.data);
  final Json data;

  String get id => data['id'] as String;
  String get version => data['updatedAt'] as String;
  String get status => data['status'] as String;
  String get type => (data['issueType'] as String? ?? '').trim().toUpperCase();
  String get address => (data['address'] as String?)?.trim() ?? '';
  bool get replacement => type == 'METER_REPLACEMENT';
  bool get needsUnit => replacement || type == 'METER_INSTALLATION';
  bool get meter => needsUnit || type == 'METER_READING';
  bool get active => status == 'IN_PROGRESS';
  bool get assigned => status == 'ASSIGNED';
  bool get accepted => data['acceptedAt'] != null;

  void verify(String user, [String? expectedId]) {
    if (data['assignedTo'] != user ||
        (expectedId != null && id != expectedId)) {
      throw const AccessLost();
    }
    if (id.isEmpty || DateTime.tryParse(version) == null) {
      throw const FieldIssue('Work order is missing its revision.');
    }
  }

  bool permits(String action, Json? review) {
    if (review != null && review['status'] != 'REJECTED') return false;
    return switch (action) {
      'ACCEPT' => assigned && !accepted,
      'START' => assigned && accepted,
      'NOTE' => active || assigned,
      'COMPLETE' => active && type.isNotEmpty && !meter && review == null,
      'SUBMIT' => active,
      _ => false,
    };
  }
}

/// One local operation per order. The editable form is separate from the frozen
/// wire payload, so retries cannot change timestamps, numbers or operation IDs.
class FieldDraft {
  FieldDraft.fromJson(this.data);
  FieldDraft.newFor(Work work)
      : data = {
          'operationId': const Uuid().v4(),
          'expectedUpdatedAt': work.version,
          'photos': <String>[],
        };
  final Json data;
  String get version => data['expectedUpdatedAt'] as String;
  String? get action => data['action'];
  Json? get payload => data['payload'];
  bool get frozen => payload != null;
  List<String> get photos => (data['photos'] as List).cast<String>();
  String text(String key) => (data[key] as String?)?.trim() ?? '';

  FieldDraft revise(Work work) {
    final next = FieldDraft.newFor(work);
    for (final key in [
      'notes',
      'photos',
      'gps',
      'reading',
      'oldReading',
      'replacementReason',
      'measuredAt'
    ]) {
      if (data[key] != null) next.data[key] = data[key];
    }
    return next;
  }

  String _decimal(String key) {
    final value = text(key);
    if (!RegExp(r'^\d{1,14}(\.\d{1,6})?$').hasMatch(value)) {
      throw const FieldIssue(
          'Enter a non-negative reading with up to 14 digits and 6 decimal places.');
    }
    return value;
  }

  void check(Work work, Json? review, String requested) {
    if (work.version != version) {
      throw const FieldIssue(
          'This order changed. Review the current assignment before continuing.');
    }
    if (!work.permits(requested, review)) {
      throw const FieldIssue(
          'Action unavailable for the current work or review status.');
    }
  }

  void prepare(Work work, Json? review, String requested) {
    check(work, review, requested);
    if (frozen) {
      if (action != requested) {
        throw const FieldIssue('Resolve the pending operation first.');
      }
      return;
    }
    final notes = text('notes');
    final gps = data['gps'] as Json?;
    final submit = requested == 'SUBMIT';
    if ((submit || requested == 'NOTE') && notes.isEmpty) {
      throw const FieldIssue('Add inspection notes first.');
    }
    final body = <String, dynamic>{
      'operationId': data['operationId'],
      'expectedUpdatedAt': version,
      if (!submit) 'action': requested,
      if (notes.isNotEmpty) 'notes': notes,
      if (gps != null) ...gps,
      if (photos.isNotEmpty) 'photoUris': <String>[],
    };
    if (submit) {
      if (work.address.isEmpty || data['confirmedAddress'] != work.address) {
        throw const FieldIssue(
            'Confirm the service address. Contact dispatch if it is missing or incorrect.');
      }
      if (gps == null || photos.isEmpty) {
        throw const FieldIssue('Capture your location and at least one photo.');
      }
      if (work.meter) {
        if (text('serialNumber').isEmpty ||
            text('serialNumber') != text('confirmSerial')) {
          throw const FieldIssue(
              'Check the physical serial number against the meter.');
        }
        if (work.needsUnit) {
          if (text('unitId').isEmpty) {
            throw const FieldIssue('Select an available meter.');
          }
          body['unitId'] = text('unitId');
        }
        body['serialNumber'] = text('serialNumber');
        body['reading'] = _decimal('reading');
        if (work.replacement) {
          body['oldReading'] = _decimal('oldReading');
          if (text('replacementReason').isEmpty) {
            throw const FieldIssue('Explain why the meter was replaced.');
          }
          body['replacementReason'] = text('replacementReason');
        }
      }
      body['measuredAt'] =
          data['measuredAt'] ?? DateTime.now().toUtc().toIso8601String();
    }
    data['action'] = requested;
    data['payload'] = body;
  }
}
