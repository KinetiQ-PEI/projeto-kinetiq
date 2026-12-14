/// Addresses of the backend, set with --dart-define. The defaults work on the emulator with
/// `adb reverse tcp:8081 tcp:8081` and `adb reverse tcp:8180 tcp:8180` (see docs/mobile-app.md), and on a
/// real Android phone the same way. On an iPhone, use the PC's IP (see docs/mobile-iphone.md); Android
/// only allows http to localhost and 10.0.2.2 (network_security_config.xml).
class AppConfig {
  const AppConfig({required this.apiBaseUrl, required this.keycloakIssuer, required this.keycloakClientId});

  factory AppConfig.fromEnvironment() => AppConfig(
        apiBaseUrl: Uri.parse(const String.fromEnvironment('API_BASE_URL', defaultValue: 'http://localhost:8081')),
        keycloakIssuer: const String.fromEnvironment('KEYCLOAK_ISSUER',
            defaultValue: 'http://localhost:8180/realms/kinetiq'),
        keycloakClientId: const String.fromEnvironment('KEYCLOAK_CLIENT_ID', defaultValue: 'kinetiq-mobile'),
      );

  final Uri apiBaseUrl;

  /// Must be KEYCLOAK_PUBLIC_URL + /realms/kinetiq: the fleet API only accepts tokens with that issuer.
  final String keycloakIssuer;
  final String keycloakClientId;
}
