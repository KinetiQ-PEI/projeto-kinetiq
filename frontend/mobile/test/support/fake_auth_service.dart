import 'package:kinetiq_rider/api/api_exception.dart';
import 'package:kinetiq_rider/auth/auth_service.dart';
import 'package:kinetiq_rider/auth/session.dart';

/// AuthService without Keycloak, for widget and API tests.
class FakeAuthService implements AuthService {
  FakeAuthService({this.restored, this.loginResult = const Session(name: 'Rider Rider', initials: 'RR')});

  Session? restored;
  Session loginResult;
  String token = 'test-token';
  bool tokenExpired = false;

  /// Thrown as is by [accessToken] (e.g. the phone's secure storage can't be read).
  Object? tokenError;
  int loginCalls = 0;
  int logoutCalls = 0;
  int forgetCalls = 0;

  @override
  Future<Session?> restore() async => restored;

  @override
  Future<Session> login() async {
    loginCalls++;
    restored = loginResult;
    return loginResult;
  }

  @override
  Future<void> logout() async {
    logoutCalls++;
    restored = null;
  }

  @override
  Future<void> forget() async {
    forgetCalls++;
    restored = null;
  }

  @override
  Future<String> accessToken() async {
    if (tokenError != null) throw tokenError!;
    if (tokenExpired) throw const ApiException(ApiErrorKind.unauthorized);
    return token;
  }
}
