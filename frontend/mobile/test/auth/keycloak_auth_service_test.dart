import 'dart:async';
import 'dart:convert';

import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/api/api_exception.dart';
import 'package:kinetiq_rider/auth/keycloak_auth_service.dart';
import 'package:kinetiq_rider/config.dart';

import '../support/memory_store.dart';

final _config = AppConfig(
  apiBaseUrl: Uri.parse('http://localhost:8081'),
  keycloakIssuer: 'http://localhost:8180/realms/kinetiq',
  keycloakClientId: 'kinetiq-mobile',
);

/// Unsigned JWT with the given claims (the app only reads the payload of the ID token).
String _idToken(Map<String, Object> claims) {
  String part(Object json) => base64Url.encode(utf8.encode(jsonEncode(json))).replaceAll('=', '');
  return '${part({'alg': 'none'})}.${part(claims)}.';
}

final _riderIdToken = _idToken({'given_name': 'Rider', 'family_name': 'Rider', 'name': 'Rider Rider'});

/// What flutter_appauth throws when the token request fails: [error] is Keycloak's OAuth error
/// (null when Keycloak never answered, e.g. no connection).
FlutterAppAuthPlatformException _appAuthError({String? error, String? description}) =>
    FlutterAppAuthPlatformException(
      code: 'token_failed',
      platformErrorDetails: FlutterAppAuthPlatformErrorDetails(error: error, errorDescription: description),
    );

class _FakeAppAuth implements FlutterAppAuth {
  AuthorizationTokenRequest? loginRequest;
  final List<TokenRequest> refreshRequests = [];
  EndSessionRequest? endSessionRequest;
  TokenResponse? refreshResult;
  Object? refreshError;
  bool refreshHangs = false;
  DateTime loginExpiry = DateTime.utc(2026, 12, 10, 10, 15);

  @override
  Future<AuthorizationTokenResponse> authorizeAndExchangeCode(AuthorizationTokenRequest request) async {
    loginRequest = request;
    return AuthorizationTokenResponse('access-1', 'refresh-1', loginExpiry, _riderIdToken, 'Bearer', null, null,
        null);
  }

  @override
  Future<TokenResponse> token(TokenRequest request) async {
    refreshRequests.add(request);
    if (refreshHangs) return Completer<TokenResponse>().future;
    if (refreshError != null) throw refreshError!;
    return refreshResult!;
  }

  @override
  Future<EndSessionResponse> endSession(EndSessionRequest request) async {
    endSessionRequest = request;
    return EndSessionResponse(null);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  late _FakeAppAuth appAuth;
  late MemoryStore store;
  late DateTime now;

  KeycloakAuthService service() => KeycloakAuthService(appAuth, store, _config, now: () => now);

  setUp(() {
    appAuth = _FakeAppAuth();
    store = MemoryStore();
    now = DateTime.utc(2026, 12, 10, 10, 0);
  });

  test('login uses PKCE with the kinetiq-mobile client and the app redirect', () async {
    final session = await service().login();

    final req = appAuth.loginRequest!;
    expect(req.clientId, 'kinetiq-mobile');
    expect(req.redirectUrl, 'pt.ua.kinetiq.rider:/oauthredirect');
    expect(req.issuer, 'http://localhost:8180/realms/kinetiq');
    expect(req.scopes, containsAll(['openid', 'profile']));
    expect(req.allowInsecureConnections, isTrue);
    expect(session.name, 'Rider Rider');
    expect(session.initials, 'RR');
  });

  test('the session survives an app restart', () async {
    await service().login();

    final restored = await service().restore();

    expect(restored?.initials, 'RR');
  });

  test('without a saved session restore returns null', () async {
    expect(await service().restore(), isNull);
  });

  test('restore with a valid token does not refresh', () async {
    await service().login();

    expect(await service().restore(), isNotNull);
    expect(appAuth.refreshRequests, isEmpty);
  });

  test('restore refreshes an expired token right away', () async {
    await service().login();
    now = appAuth.loginExpiry.add(const Duration(hours: 1));
    appAuth.refreshResult =
        TokenResponse('access-2', 'refresh-1', now.add(const Duration(minutes: 15)), null, 'Bearer', null, null);

    final s = service();
    expect(await s.restore(), isNotNull);
    expect(appAuth.refreshRequests, hasLength(1));
    expect(await s.accessToken(), 'access-2');
  });

  test('restore of a session Keycloak already ended opens the sign-in screen', () async {
    await service().login();
    now = appAuth.loginExpiry.add(const Duration(hours: 1));
    appAuth.refreshError = _appAuthError(error: FlutterAppAuthOAuthError.invalidGrant);

    expect(await service().restore(), isNull);
  });

  test('restore without a connection keeps the session (signed in, offline)', () async {
    await service().login();
    now = appAuth.loginExpiry.add(const Duration(hours: 1));
    appAuth.refreshError = _appAuthError(description: 'Network error');

    expect(await service().restore(), isNotNull);
  });

  test('initials fall back to the username when the token has no names', () async {
    appAuth = _FakeAppAuth();
    final s = KeycloakAuthService(_NamelessAppAuth(), store, _config, now: () => now);
    final session = await s.login();
    expect(session.initials, 'RI');
    expect(session.name, 'rider');
  });

  test('a token that is still valid is returned without refreshing', () async {
    final s = service();
    await s.login();

    expect(await s.accessToken(), 'access-1');
    expect(appAuth.refreshRequests, isEmpty);
  });

  test('a token about to expire is refreshed with the refresh token', () async {
    final s = service();
    await s.login();
    now = appAuth.loginExpiry.subtract(const Duration(seconds: 10));
    appAuth.refreshResult =
        TokenResponse('access-2', 'refresh-2', now.add(const Duration(minutes: 15)), null, 'Bearer', null, null);

    expect(await s.accessToken(), 'access-2');
    expect(appAuth.refreshRequests.single.refreshToken, 'refresh-1');
    expect(appAuth.refreshRequests.single.allowInsecureConnections, isTrue);

    // The new refresh token is the one used next time.
    now = now.add(const Duration(minutes: 15));
    appAuth.refreshResult = TokenResponse('access-3', 'refresh-3', now.add(const Duration(minutes: 15)), null,
        'Bearer', null, null);
    await s.accessToken();
    expect(appAuth.refreshRequests.last.refreshToken, 'refresh-2');
  });

  test('a refresh Keycloak refuses (session over) means signing in again', () async {
    final s = service();
    await s.login();
    now = appAuth.loginExpiry;
    appAuth.refreshError = _appAuthError(error: FlutterAppAuthOAuthError.invalidGrant);

    await expectLater(
      s.accessToken(),
      throwsA(isA<ApiException>().having((e) => e.kind, 'kind', ApiErrorKind.unauthorized)),
    );
    expect(await s.restore(), isNull);
  });

  test('a refresh without a connection is a network error and keeps the session', () async {
    final s = service();
    await s.login();
    now = appAuth.loginExpiry;
    appAuth.refreshError = _appAuthError(description: 'Network error');

    await expectLater(
      s.accessToken(),
      throwsA(isA<ApiException>().having((e) => e.kind, 'kind', ApiErrorKind.network)),
    );
    expect(await s.restore(), isNotNull);

    // Back online: the same refresh token still works.
    appAuth.refreshError = null;
    appAuth.refreshResult =
        TokenResponse('access-2', 'refresh-1', now.add(const Duration(minutes: 15)), null, 'Bearer', null, null);
    expect(await s.accessToken(), 'access-2');
    expect(appAuth.refreshRequests.last.refreshToken, 'refresh-1');
  });

  test('a refresh that never answers is a network error and keeps the session', () async {
    final s = KeycloakAuthService(appAuth, store, _config,
        now: () => now, refreshTimeout: const Duration(milliseconds: 10));
    await s.login();
    now = appAuth.loginExpiry;
    appAuth.refreshHangs = true;

    await expectLater(
      s.accessToken(),
      throwsA(isA<ApiException>().having((e) => e.kind, 'kind', ApiErrorKind.network)),
    );
    expect(await s.restore(), isNotNull);
  });

  test('without a session there is no token', () async {
    await expectLater(
      service().accessToken(),
      throwsA(isA<ApiException>().having((e) => e.kind, 'kind', ApiErrorKind.unauthorized)),
    );
  });

  test('logout ends the Keycloak session and forgets the tokens', () async {
    final s = service();
    await s.login();

    await s.logout();

    expect(appAuth.endSessionRequest?.idTokenHint, _riderIdToken);
    expect(appAuth.endSessionRequest?.postLogoutRedirectUrl, 'pt.ua.kinetiq.rider:/oauthredirect');
    expect(await s.restore(), isNull);
    expect(store.isEmpty, isTrue);
  });

  test('forget drops the tokens on the phone without opening Keycloak', () async {
    final s = service();
    await s.login();

    await s.forget();

    expect(appAuth.endSessionRequest, isNull);
    expect(await s.restore(), isNull);
    expect(store.isEmpty, isTrue);
  });

  test('logout still signs out locally when the browser step fails', () async {
    final s = KeycloakAuthService(_FailingEndSession(), store, _config, now: () => now);
    await s.login();

    await s.logout();

    expect(await s.restore(), isNull);
  });
}

class _NamelessAppAuth extends _FakeAppAuth {
  @override
  Future<AuthorizationTokenResponse> authorizeAndExchangeCode(AuthorizationTokenRequest request) async =>
      AuthorizationTokenResponse('a', 'r', loginExpiry, _idToken({'preferred_username': 'rider'}), 'Bearer', null,
          null, null);
}

class _FailingEndSession extends _FakeAppAuth {
  @override
  Future<EndSessionResponse> endSession(EndSessionRequest request) async => throw Exception('no browser');
}
