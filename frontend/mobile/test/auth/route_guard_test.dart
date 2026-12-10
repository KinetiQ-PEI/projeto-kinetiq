import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/app.dart';
import 'package:kinetiq_rider/auth/auth_providers.dart';
import 'package:kinetiq_rider/auth/session.dart';
import 'package:material_ui/material_ui.dart';

import '../support/device_fakes.dart';
import '../support/fake_auth_service.dart';

Widget _app(FakeAuthService auth) => ProviderScope(
      overrides: [authServiceProvider.overrideWithValue(auth), ...deviceFakes()],
      child: const KinetiqRiderApp(useGoogleFonts: false),
    );

void main() {
  testWidgets('without a session the app opens on the sign-in screen', (tester) async {
    await tester.pumpWidget(_app(FakeAuthService()));
    await tester.pumpAndSettle();

    expect(find.text('Sign in'), findsOneWidget);
    expect(find.bySemanticsLabel('KinetiQ'), findsOneWidget);
    expect(find.text('Pair a bike'), findsNothing);
  });

  testWidgets('signing in opens the Ride tab', (tester) async {
    final auth = FakeAuthService();
    await tester.pumpWidget(_app(auth));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Sign in'));
    await tester.pumpAndSettle();

    expect(auth.loginCalls, 1);
    expect(find.text('Pair a bike'), findsOneWidget);
    expect(find.text('RR'), findsOneWidget);
  });

  testWidgets('a saved session opens straight on the Ride tab', (tester) async {
    await tester.pumpWidget(_app(FakeAuthService(restored: const Session(name: 'Pedro Nunes', initials: 'PN'))));
    await tester.pumpAndSettle();

    expect(find.text('Pair a bike'), findsOneWidget);
    expect(find.text('PN'), findsOneWidget);
  });

  testWidgets('Sign out in the avatar menu returns to the sign-in screen', (tester) async {
    final auth = FakeAuthService(restored: const Session(name: 'Rider Rider', initials: 'RR'));
    await tester.pumpWidget(_app(auth));
    await tester.pumpAndSettle();

    await tester.tap(find.text('RR'));
    await tester.pumpAndSettle();
    expect(find.text('Rider Rider'), findsOneWidget);
    await tester.tap(find.text('Sign out'));
    await tester.pumpAndSettle();

    expect(auth.logoutCalls, 1);
    expect(find.text('Sign in'), findsOneWidget);
  });

  testWidgets('a failed sign-in stays on the sign-in screen with a message', (tester) async {
    final auth = _FailingLogin();
    await tester.pumpWidget(_app(auth));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Sign in'));
    await tester.pumpAndSettle();

    expect(find.text("Sign-in didn't work. Try again."), findsOneWidget);
    expect(find.text('Sign in'), findsOneWidget);
  });
}

class _FailingLogin extends FakeAuthService {
  @override
  Future<Session> login() async => throw Exception('cancelled');
}
