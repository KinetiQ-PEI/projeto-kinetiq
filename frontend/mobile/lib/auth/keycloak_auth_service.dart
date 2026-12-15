import 'dart:async';
import 'dart:convert';

import 'package:flutter_appauth/flutter_appauth.dart';

import '../api/api_exception.dart';
import '../config.dart';
import '../storage/secure_store.dart';
import 'auth_service.dart';
import 'session.dart';

/// Sign-in with Keycloak (authorization code + PKCE) through the system browser (AppAuth).
/// Tokens stay on the phone in [SecureStore]; the access token is refreshed when it is about to expire.
class KeycloakAuthService implements AuthService {
  KeycloakAuthService(this._appAuth, this._store, this._config,
      {DateTime Function()? now, this.refreshTimeout = const Duration(seconds: 10)})
      : _now = now ?? DateTime.now;

  /// Must match the client's redirect URI in infra/keycloak/kinetiq-realm.json and the
  /// appAuthRedirectScheme in android/app/build.gradle.kts.
  static const redirectUrl = 'pt.ua.kinetiq.rider:/oauthredirect';
  static const scopes = ['openid', 'profile'];

  /// Refresh this long before the access token expires, so a request never leaves with a dead token.
  static const refreshMargin = Duration(seconds: 30);

  static const _accessKey = 'kq.access_token';
  static const _refreshKey = 'kq.refresh_token';
  static const _expiryKey = 'kq.access_expiry';
  static const _idKey = 'kq.id_token';

  final FlutterAppAuth _appAuth;
  final SecureStore _store;
  final AppConfig _config;
  final DateTime Function() _now;

  /// A refresh with no answer by then is a network error, like an API call (ApiClient.timeout).
  final Duration refreshTimeout;

  @override
  Future<Session?> restore() async {
    final refresh = await _store.read(_refreshKey);
    final idToken = await _store.read(_idKey);
    if (refresh == null || idToken == null) return null;
    try {
      // An expired token is refreshed now, so a session Keycloak already ended shows sign-in at once
      // instead of on the rider's first scan.
      await accessToken();
    } on ApiException catch (e) {
      if (e.kind == ApiErrorKind.unauthorized) return null;
      // Offline: stay signed in; the next request tries again.
    }
    return sessionFromIdToken(idToken);
  }

  @override
  Future<Session> login() async {
    final response = await _appAuth.authorizeAndExchangeCode(AuthorizationTokenRequest(
      _config.keycloakClientId,
      redirectUrl,
      issuer: _config.keycloakIssuer,
      scopes: scopes,
      allowInsecureConnections: true,
    ));
    await _save(response);
    return sessionFromIdToken(response.idToken!);
  }

  @override
  Future<void> logout() async {
    final idToken = await _store.read(_idKey);
    try {
      if (idToken != null) {
        await _appAuth.endSession(EndSessionRequest(
          idTokenHint: idToken,
          postLogoutRedirectUrl: redirectUrl,
          issuer: _config.keycloakIssuer,
          allowInsecureConnections: true,
        ));
      }
    } on Object {
      // The browser step failed (closed, offline): the rider is still signed out on this phone.
    } finally {
      await _clear();
    }
  }

  @override
  Future<void> forget() => _clear();

  @override
  Future<String> accessToken() async {
    final access = await _store.read(_accessKey);
    final expiry = DateTime.tryParse(await _store.read(_expiryKey) ?? '');
    if (access != null && expiry != null && expiry.difference(_now()) > refreshMargin) return access;

    final refresh = await _store.read(_refreshKey);
    if (refresh == null) throw const ApiException(ApiErrorKind.unauthorized);
    final TokenResponse response;
    try {
      response = await _appAuth
          .token(TokenRequest(
            _config.keycloakClientId,
            redirectUrl,
            issuer: _config.keycloakIssuer,
            refreshToken: refresh,
            scopes: scopes,
            allowInsecureConnections: true,
          ))
          .timeout(refreshTimeout);
    } on FlutterAppAuthPlatformException catch (e) {
      if (e.platformErrorDetails.error == FlutterAppAuthOAuthError.invalidGrant) {
        // Keycloak says the refresh token is no good any more (session ended): sign in again.
        await _clear();
        throw const ApiException(ApiErrorKind.unauthorized);
      }
      // Anything else (offline, Keycloak down): keep the session, the rider can try again.
      throw const ApiException(ApiErrorKind.network);
    } on TimeoutException {
      throw const ApiException(ApiErrorKind.network);
    }
    await _save(response);
    return response.accessToken!;
  }

  Future<void> _save(TokenResponse response) async {
    await _store.write(_accessKey, response.accessToken!);
    if (response.refreshToken != null) await _store.write(_refreshKey, response.refreshToken!);
    final expiry = response.accessTokenExpirationDateTime ?? _now().add(const Duration(minutes: 5));
    await _store.write(_expiryKey, expiry.toUtc().toIso8601String());
    if (response.idToken != null) await _store.write(_idKey, response.idToken!);
  }

  Future<void> _clear() async {
    for (final key in [_accessKey, _refreshKey, _expiryKey, _idKey]) {
      await _store.delete(key);
    }
  }
}

/// Name and initials from the ID token's claims (given_name/family_name, else preferred_username).
Session sessionFromIdToken(String idToken) {
  final parts = idToken.split('.');
  final claims = parts.length > 1
      ? jsonDecode(utf8.decode(base64Url.decode(base64Url.normalize(parts[1])))) as Map<String, dynamic>
      : <String, dynamic>{};
  final given = (claims['given_name'] as String?)?.trim() ?? '';
  final family = (claims['family_name'] as String?)?.trim() ?? '';
  final username = (claims['preferred_username'] as String?)?.trim() ?? '';
  final name = (claims['name'] as String?)?.trim() ?? '';

  final String initials;
  if (given.isNotEmpty && family.isNotEmpty) {
    initials = given[0] + family[0];
  } else {
    final source = username.isNotEmpty ? username : (name.isNotEmpty ? name : '?');
    initials = source.length >= 2 ? source.substring(0, 2) : source;
  }
  final display = name.isNotEmpty ? name : ('$given $family'.trim().isNotEmpty ? '$given $family'.trim() : username);
  return Session(name: display, initials: initials.toUpperCase());
}
