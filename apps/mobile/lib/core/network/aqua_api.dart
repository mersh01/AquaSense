import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:http_parser/http_parser.dart';

class ApiFailure implements Exception {
  final int? status;
  const ApiFailure(this.status);

  @override
  String toString() => switch (status) {
        null => 'Cannot reach AquaSense. Check your connection and try again.',
        400 || 422 => 'Check the information and try again.',
        401 => 'Your session has expired. Please sign in again.',
        403 => 'Access denied. Check your utility and permissions.',
        404 => 'This record is no longer available.',
        409 ||
        412 =>
          'This record changed. Refresh and review before retrying.',
        413 => 'The file is too large. Try a smaller photo.',
        429 => 'Too many requests. Please try again later.',
        _ => 'AquaSense could not complete this request.',
      };
}

/// Bound to one tenant and one session. Never replay a write after a timeout.
class AquaApi {
  final String? tenant;
  final Future<String> Function() token;
  final void Function(String) unauthorized;
  final Dio _dio;
  bool _closed = false;

  AquaApi(String origin, this.token, this.unauthorized, {this.tenant})
      : _dio = Dio(BaseOptions(
          baseUrl: '$origin/api/v1/',
          followRedirects: false,
          connectTimeout: const Duration(seconds: 12),
          receiveTimeout: const Duration(seconds: 30),
          sendTimeout: const Duration(seconds: 60),
        ));

  void close() {
    _closed = true;
    _dio.close(force: true);
  }

  Future<dynamic> _send(String method, String path,
      {Map<String, dynamic>? query, Object? body, bool image = false}) async {
    if (!RegExp(r'^[a-zA-Z0-9_/-]+$').hasMatch(path) || path.startsWith('/')) {
      throw const ApiFailure(400);
    }
    if (_closed) throw const ApiFailure(401);
    final bearer = await token();
    if (_closed) throw const ApiFailure(401);
    try {
      final response = await _dio.request<dynamic>(path,
          data: body,
          queryParameters: query,
          options: Options(
              method: method,
              responseType: image ? ResponseType.bytes : ResponseType.json,
              headers: {
                'Authorization': 'Bearer $bearer',
                if (tenant != null) 'X-Tenant-ID': tenant,
                'Accept': image
                    ? 'image/*, application/octet-stream'
                    : 'application/vnd.aquasense.decimal+json, application/json;q=0.9',
              }));
      if (_closed) throw const ApiFailure(401);
      return response.data;
    } on DioException catch (error) {
      if (!_closed && error.response?.statusCode == 401) unauthorized(bearer);
      throw ApiFailure(error.response?.statusCode);
    }
  }

  Future<dynamic> get(String path, {Map<String, dynamic>? query}) =>
      _send('GET', path, query: query);
  Future<dynamic> post(String path, {Object? data}) =>
      _send('POST', path, body: data);
  Future<dynamic> patch(String path, {Object? data}) =>
      _send('PATCH', path, body: data);
  Future<Uint8List> photo(String path) async =>
      await _send('GET', path, image: true) as Uint8List;

  Future<String> upload(Uint8List bytes) async {
    final result = await post('files',
        data: FormData.fromMap({
          'file': MultipartFile.fromBytes(bytes,
              filename: 'evidence.jpg',
              contentType: MediaType('image', 'jpeg')),
        }));
    return result['storageUri'] as String;
  }
}
