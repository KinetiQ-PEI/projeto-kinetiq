import 'session.dart';

/// Sign-in of the rider. The Keycloak implementation is KeycloakAuthService.
abstract class AuthService {
  /// The session saved on the phone, or null if the rider has to sign in.
  Future<Session?> restore();

  /// Opens the sign-in page and returns the new session; throws if it fails or is cancelled.
  Future<Session> login();

  Future<void> logout();

  /// A valid access token, refreshed if needed. Throws ApiException(unauthorized) if the session
  /// can no longer be refreshed.
  Future<String> accessToken();
}
