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
    final String token;
    try {
      token = await _auth.accessToken();
    } on ApiException {
      rethrow;
    } on Exception {
      throw const ApiException(ApiErrorKind.server); // e.g. the phone's secure storage can't be read
    }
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
    } on IOException {
      // SocketException, TLS failures (HandshakeException), HttpException.
      throw const ApiException(ApiErrorKind.network);
    } on http.ClientException {
      throw const ApiException(ApiErrorKind.network);
    }

    if (response.statusCode >= 200 && response.statusCode < 300) {
      if (response.body.isEmpty) return const {};
      final json = _decode(response.body);
      // Not the API's JSON (e.g. a web page from the wrong address): something is wrong on the other side.
      if (json is! Map<String, dynamic>) throw ApiException(ApiErrorKind.server, status: response.statusCode);
      return json;
    }
    throw ApiException(_kindFor(response.statusCode), status: response.statusCode, detail: _detail(response));
  }

  static Object? _decode(String body) {
    try {
      return jsonDecode(body);
    } on FormatException {
      return null;
    }
  }

  static ApiErrorKind _kindFor(int status) => switch (status) {
        401 => ApiErrorKind.unauthorized,
        403 => ApiErrorKind.forbidden,
        404 => ApiErrorKind.notFound,
        409 => ApiErrorKind.conflict,
        _ => ApiErrorKind.server,
      };

  static String? _detail(http.Response response) {
    final json = _decode(response.body);
    final detail = json is Map ? json['detail'] : null;
    return detail is String ? detail : null;
  }
}
