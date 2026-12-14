import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/app.dart';
import 'package:kinetiq_rider/auth/auth_providers.dart';
import 'package:kinetiq_rider/auth/session.dart';
import 'package:kinetiq_rider/bikes/bike_models.dart';
import 'package:kinetiq_rider/clock.dart';
import 'package:kinetiq_rider/data_providers.dart';
import 'package:kinetiq_rider/features/ride/pair_view.dart';
import 'package:kinetiq_rider/rides/active_ride_store.dart';
import 'package:material_ui/material_ui.dart';

import 'fake_auth_service.dart';
import 'fake_repositories.dart';
import 'fake_scanner.dart';
import 'fake_telemetry.dart';
import 'memory_store.dart';

/// The whole app, signed in as Rui Rider, with fake API, telemetry, storage, camera and clock.
class RiderApp {
  final status = FakeBikeStatusRepository(const {'MB-2026-074': BikeState.available});
  final trips = FakeTripRepository();
  final telemetry = FakeLiveTelemetry();
  final storage = MemoryStore();
  final auth = FakeAuthService(restored: const Session(name: 'Rui Rider', initials: 'RR'));
  late final rides = ActiveRideStore(storage);

  /// The app's "now"; tests move it forward by hand.
  DateTime now = DateTime.utc(2026, 12, 10, 10, 12);

  /// A ride on MB-2026-074 that started 12 minutes before [now].
  ActiveRide get ride => ActiveRide(bikeId: 'MB-2026-074', startedAt: DateTime.utc(2026, 12, 10, 10));

  /// Pumps the app; with [riding], a ride was already saved on the phone (app reopened mid-ride).
  Future<void> pump(WidgetTester tester, {bool riding = true}) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    if (riding) await rides.save(ride);

    await tester.pumpWidget(ProviderScope(
      overrides: [
        authServiceProvider.overrideWithValue(auth),
        secureStoreProvider.overrideWithValue(storage),
        qrScannerProvider.overrideWithValue(FakeScanner().builder),
        bikeStatusRepositoryProvider.overrideWithValue(status),
        tripRepositoryProvider.overrideWithValue(trips),
        liveTelemetryRepositoryProvider.overrideWithValue(telemetry),
        clockProvider.overrideWithValue(() => now),
      ],
      child: const KinetiqRiderApp(useGoogleFonts: false),
    ));
    await tester.pumpAndSettle();
  }
}
