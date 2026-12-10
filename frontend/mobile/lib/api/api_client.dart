import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;

import '../auth/auth_service.dart';
import 'api_exception.dart';

/// Calls the fleet API with the rider's access token. Every failure becomes an [ApiException],
/// and a request without an answer within [timeout] is a network error (no endless spinner).
class ApiClient {
  ApiClient(this._http, this._auth, this._baseUrl, {this.timeout = const Duration(seconds: 10)});

  final http.Client _http;
  final AuthService _auth;
  final Uri _baseUrl;
  final Duration timeout;

  Future<Map<String, dynamic>> getJson(String path) => _send('GET', path);

  Future<Map<String, dynamic>> postJson(String path, Map<String, Object?> body) =>
      _send('POST', path, body: body);

  Future<Map<String, dynamic>> _send(String method, String path, {Map<String, Object?>? body}) async {
    final token = await _auth.accessToken();
    final request = http.Request(method, _baseUrl.resolve(path))
      ..headers['Authorization'] = 'Bearer $token'
      ..headers['Accept'] = 'application/json';
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.body = jsonEncode(body);
    }

    final http.Response response;
    try {
      response = await _http.send(request).then(http.Response.fromStream).timeout(timeout);
    } on TimeoutException {
      throw const ApiException(ApiErrorKind.network);
    } on SocketException {
      throw const ApiException(ApiErrorKind.network);
    } on http.ClientException {
      throw const ApiException(ApiErrorKind.network);
    }

    if (response.statusCode >= 200 && response.statusCode < 300) {
      if (response.body.isEmpty) return const {};
      return jsonDecode(response.body) as Map<String, dynamic>;
    }
    throw ApiException(_kindFor(response.statusCode), status: response.statusCode, detail: _detail(response));
  }

  static ApiErrorKind _kindFor(int status) => switch (status) {
        401 => ApiErrorKind.unauthorized,
        403 => ApiErrorKind.forbidden,
        404 => ApiErrorKind.notFound,
        409 => ApiErrorKind.conflict,
        _ => ApiErrorKind.server,
      };

  static String? _detail(http.Response response) {
    try {
      final json = jsonDecode(response.body);
      return json is Map ? json['detail'] as String? : null;
    } on FormatException {
      return null;
    }
  }
}
