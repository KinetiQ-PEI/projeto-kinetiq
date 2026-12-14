import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:http/http.dart' as http;

import '../api/api_client.dart';
import '../config.dart';
import '../storage/secure_store.dart';
import 'auth_service.dart';
import 'keycloak_auth_service.dart';
import 'session.dart';

final appConfigProvider = Provider<AppConfig>((ref) => AppConfig.fromEnvironment());

final secureStoreProvider = Provider<SecureStore>((ref) => DeviceSecureStore());

/// Keycloak sign-in (tests override it with a fake).
final authServiceProvider = Provider<AuthService>(
  (ref) => KeycloakAuthService(FlutterAppAuth(), ref.watch(secureStoreProvider), ref.watch(appConfigProvider)),
);

final apiClientProvider = Provider<ApiClient>((ref) {
  final client = http.Client();
  ref.onDispose(client.close);
  return ApiClient(client, ref.watch(authServiceProvider), ref.watch(appConfigProvider).apiBaseUrl);
});

/// The signed-in rider; null when signed out. Starts by restoring the session saved on the phone.
class SessionController extends AsyncNotifier<Session?> {
  @override
  Future<Session?> build() async {
    try {
      return await ref.read(authServiceProvider).restore();
    } on Exception {
      return null;
    }
  }

  /// Throws if sign-in fails or is cancelled; the session stays signed out.
  Future<void> login() async {
    final session = await ref.read(authServiceProvider).login();
    state = AsyncData(session);
  }

  Future<void> logout() async {
    await ref.read(authServiceProvider).logout();
    state = const AsyncData(null);
  }

  /// The session can't be used any more (refresh refused, or the API answered 401): forget the tokens,
  /// so reopening the app doesn't bring it back, and show the sign-in screen without opening Keycloak's
  /// sign-out page.
  Future<void> expired() async {
    state = const AsyncData(null);
    try {
      await ref.read(authServiceProvider).forget();
    } on Exception {
      // Couldn't delete them: the next restore or request fails and ends up here again.
    }
  }
}

final sessionProvider = AsyncNotifierProvider<SessionController, Session?>(SessionController.new);
