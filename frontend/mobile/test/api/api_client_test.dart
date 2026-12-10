import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:kinetiq_rider/api/api_client.dart';
import 'package:kinetiq_rider/api/api_exception.dart';

import '../support/fake_auth_service.dart';

final _base = Uri.parse('http://localhost:8081');

ApiClient _client(MockClientHandler handler, {FakeAuthService? auth, Duration? timeout}) => ApiClient(
      MockClient(handler),
      auth ?? FakeAuthService(),
      _base,
      timeout: timeout ?? const Duration(seconds: 10),
    );

Future<ApiErrorKind> _kindOf(Future<Object?> call) async {
  try {
    await call;
  } on ApiException catch (e) {
    return e.kind;
  }
  fail('expected an ApiException');
}

void main() {
  test('sends the access token as a bearer token and decodes the JSON', () async {
    late http.Request sent;
    final api = _client((req) async {
      sent = req;
      return http.Response(jsonEncode({'bikeId': 'MB-2026-074'}), 200);
    });

    final body = await api.getJson('/bikes/MB-2026-074/state');

    expect(sent.url.toString(), 'http://localhost:8081/bikes/MB-2026-074/state');
    expect(sent.headers['Authorization'], 'Bearer test-token');
    expect(body['bikeId'], 'MB-2026-074');
  });

  test('postJson sends the body as JSON', () async {
    late http.Request sent;
    final api = _client((req) async {
      sent = req;
      return http.Response('{}', 200);
    });

    await api.postJson('/bikes/MB-2026-074/transitions', {'event': 'START_TRIP'});

    expect(sent.method, 'POST');
    expect(sent.headers['Content-Type'], startsWith('application/json'));
    expect(jsonDecode(sent.body), {'event': 'START_TRIP'});
  });

  test('maps HTTP errors to ApiErrorKind', () async {
    for (final (status, kind) in [
      (404, ApiErrorKind.notFound),
      (403, ApiErrorKind.forbidden),
      (409, ApiErrorKind.conflict),
      (401, ApiErrorKind.unauthorized),
      (500, ApiErrorKind.server),
    ]) {
      final api = _client((_) async => http.Response('{}', status));
      expect(await _kindOf(api.getJson('/x')), kind, reason: 'status $status');
    }
  });

  test('a connection failure is a network error', () async {
    final api = _client((_) async => throw const SocketException('Connection refused'));
    expect(await _kindOf(api.getJson('/x')), ApiErrorKind.network);
  });

  test('a TLS failure is a network error', () async {
    final api = _client((_) async => throw const HandshakeException('bad certificate'));
    expect(await _kindOf(api.getJson('/x')), ApiErrorKind.network);
  });

  test('a 2xx answer that is not JSON (e.g. a web page) is a server error', () async {
    final api = _client((_) async => http.Response('<!doctype html><html></html>', 200));
    expect(await _kindOf(api.getJson('/x')), ApiErrorKind.server);
  });

  test('a 2xx JSON answer that is not an object is a server error', () async {
    final api = _client((_) async => http.Response('[1, 2]', 200));
    expect(await _kindOf(api.getJson('/x')), ApiErrorKind.server);
  });

  test('a token that cannot be read from the phone is a server error, without calling the API', () async {
    var called = false;
    final api = _client((_) async {
      called = true;
      return http.Response('{}', 200);
    }, auth: FakeAuthService()..tokenError = PlatformException(code: 'read'));

    expect(await _kindOf(api.getJson('/x')), ApiErrorKind.server);
    expect(called, isFalse);
  });

  test('no answer within the timeout is a network error', () async {
    final api = _client(
      (_) => Completer<http.Response>().future,
      timeout: const Duration(milliseconds: 50),
    );
    expect(await _kindOf(api.getJson('/x')), ApiErrorKind.network);
  });

  test('a session that can no longer get a token is unauthorized, without calling the API', () async {
    var called = false;
    final api = _client((_) async {
      called = true;
      return http.Response('{}', 200);
    }, auth: FakeAuthService()..tokenExpired = true);

    expect(await _kindOf(api.getJson('/x')), ApiErrorKind.unauthorized);
    expect(called, isFalse);
  });
}
