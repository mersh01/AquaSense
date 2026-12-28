import 'package:aquasense_mobile/core/network/public_onboarding.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('parses utility list', () {
    final u = PublicUtility.fromJson({
      'tenantId': '98a19e1d-0922-4965-aff6-fc2a41ff457f',
      'name': 'AAWSA',
      'code': 'AAWSA',
    });
    expect(u.code, 'AAWSA');
  });
}