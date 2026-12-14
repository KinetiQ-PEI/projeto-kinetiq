import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/auth/auth_providers.dart';
import 'package:kinetiq_rider/auth/session.dart';

import '../support/fake_auth_service.dart';

void main() {
  test('a session the API refused is forgotten, so reopening the app does not bring it back', () async {
    final auth = FakeAuthService(restored: const Session(name: 'Rui Rider', initials: 'RR'));
    final container = ProviderContainer(overrides: [authServiceProvider.overrideWithValue(auth)]);
    addTearDown(container.dispose);
    expect(await container.read(sessionProvider.future), isNotNull);

    await container.read(sessionProvider.notifier).expired();

    expect(container.read(sessionProvider).value, isNull);
    expect(auth.forgetCalls, 1);
    expect(await auth.restore(), isNull);
  });
}
