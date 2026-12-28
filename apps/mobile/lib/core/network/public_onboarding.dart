import 'package:dio/dio.dart';

class PublicUtility {
  PublicUtility({required this.tenantId, required this.name, required this.code});

  final String tenantId;
  final String name;
  final String code;

  factory PublicUtility.fromJson(Map<String, dynamic> json) => PublicUtility(
        tenantId: json['tenantId'] as String,
        name: json['name'] as String,
        code: json['code'] as String,
      );
}

/// Unauthenticated onboarding APIs (`/api/v1/public/onboarding`).
class PublicOnboardingApi {
  PublicOnboardingApi(String apiOrigin)
      : _dio = Dio(BaseOptions(
          baseUrl: '$apiOrigin/api/v1/public/onboarding/',
          connectTimeout: const Duration(seconds: 15),
          receiveTimeout: const Duration(seconds: 30),
          headers: {'Accept': 'application/json'},
        ));

  final Dio _dio;

  Future<List<PublicUtility>> listUtilities() async {
    final response = await _dio.get<List<dynamic>>('utilities');
    final data = response.data;
    if (data == null) return [];
    return data
        .map((e) => PublicUtility.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<String> registerStart(String tenantId, String phone) async {
    final response = await _dio.post<Map<String, dynamic>>(
      'customer/register/start',
      data: {'tenantId': tenantId, 'phone': phone},
    );
    return response.data!['challengeId'] as String;
  }

  Future<String> registerVerifyPhone(
    String challengeId,
    String phone,
    String code,
  ) async {
    final response = await _dio.post<Map<String, dynamic>>(
      'customer/register/verify-phone',
      data: {'challengeId': challengeId, 'phone': phone, 'code': code},
    );
    return response.data!['continuation'] as String;
  }

  Future<void> registerComplete({
    required String continuation,
    required String password,
    String? email,
    String? fullName,
  }) async {
    await _dio.post<void>(
      'customer/register/complete',
      data: {
        'continuation': continuation,
        'password': password,
        if (email != null && email.isNotEmpty) 'email': email,
        if (fullName != null && fullName.isNotEmpty) 'fullName': fullName,
      },
    );
  }

  Future<String> linkStart({
    required String registrationContinuation,
    required String tenantId,
    required String accountNumber,
  }) async {
    final response = await _dio.post<Map<String, dynamic>>(
      'customer/link/start',
      data: {
        'registrationContinuation': registrationContinuation,
        'tenantId': tenantId,
        'accountNumber': accountNumber,
      },
    );
    return response.data!['challengeId'] as String;
  }

  Future<void> linkComplete({
    required String linkChallengeId,
    required String phone,
    required String code,
    required String registrationContinuation,
  }) async {
    await _dio.post<void>(
      'customer/link/complete',
      data: {
        'linkChallengeId': linkChallengeId,
        'phone': phone,
        'code': code,
        'registrationContinuation': registrationContinuation,
      },
    );
  }

  Future<void> connectionApplication({
    required String registrationContinuation,
    required String tenantId,
    String? serviceAddress,
    String? notes,
  }) async {
    await _dio.post<void>(
      'customer/connection-application',
      data: {
        'registrationContinuation': registrationContinuation,
        'tenantId': tenantId,
        if (serviceAddress != null && serviceAddress.isNotEmpty)
          'serviceAddress': serviceAddress,
        if (notes != null && notes.isNotEmpty) 'notes': notes,
      },
    );
  }

  static String humanError(Object error) {
    if (error is DioException) {
      if (error.type == DioExceptionType.connectionError ||
          error.type == DioExceptionType.connectionTimeout) {
        return 'Cannot reach AquaSense. Check the PC address and Wi‑Fi.';
      }
      if (error.response?.statusCode == 429) {
        return 'Too many attempts. Wait a few minutes and try again.';
      }
    }
    return 'We could not complete registration. Check your details and try again.';
  }
}