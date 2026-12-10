import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/api/api_exception.dart';
import 'package:kinetiq_rider/auth/auth_providers.dart';
import 'package:kinetiq_rider/auth/session.dart';
import 'package:kinetiq_rider/bikes/bike_models.dart';
import 'package:kinetiq_rider/clock.dart';
import 'package:kinetiq_rider/data_providers.dart';
import 'package:kinetiq_rider/features/ride/pair_view.dart';
import 'package:kinetiq_rider/features/ride/ride_screen.dart';
import 'package:kinetiq_rider/rides/active_ride_store.dart';
import 'package:kinetiq_rider/theme/app_colors.dart';
import 'package:kinetiq_rider/theme/app_theme.dart';
import 'package:kinetiq_rider/widgets/sample_data_badge.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/fake_auth_service.dart';
import '../../support/fake_repositories.dart';
import '../../support/fake_scanner.dart';
import '../../support/fake_telemetry.dart';
import '../../support/memory_store.dart';

const _bikes = {
  'MB-2026-074': BikeState.available,
  'MB-2026-017': BikeState.available,
  'MB-2026-023': BikeState.inUse,
  'MB-2026-061': BikeState.inMaintenance,
  'MB-2026-004': BikeState.retired,
};

late FakeBikeStatusRepository status;
late FakeTripRepository trips;
late FakeScanner scanner;
late ActiveRideStore rides;

/// The app's "now" in these tests.
final _now = DateTime.utc(2026, 12, 10, 9, 41);

Future<void> _pump(WidgetTester tester) async {
  // A phone screen (390 × 844 dp), not the 800 × 600 test default.
  tester.view.physicalSize = const Size(1170, 2532);
  tester.view.devicePixelRatio = 3;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(ProviderScope(
    overrides: [
      bikeStatusRepositoryProvider.overrideWithValue(status),
      tripRepositoryProvider.overrideWithValue(trips),
      activeRideStoreProvider.overrideWithValue(rides),
      clockProvider.overrideWithValue(() => _now),
      qrScannerProvider.overrideWithValue(scanner.builder),
      liveTelemetryRepositoryProvider.overrideWithValue(FakeLiveTelemetry()),
      authServiceProvider.overrideWithValue(FakeAuthService(restored: const Session(name: 'Rui Rider', initials: 'RR'))),
    ],
    child: MaterialApp(
      theme: buildTheme(Brightness.light, useGoogleFonts: false),
      home: const Scaffold(body: RideScreen()),
    ),
  ));
  await tester.pumpAndSettle();
}

Future<void> _scan(WidgetTester tester, String raw) async {
  scanner.next = raw;
  await tester.tap(find.text('Fake scan'));
  await tester.pumpAndSettle();
}

Future<void> _type(WidgetTester tester, String code) async {
  await _tapButton(tester, 'Enter code manually');
  await tester.enterText(find.byType(TextField), code);
  await _tapButton(tester, 'Find bike');
}

Future<void> _tapButton(WidgetTester tester, String label) async {
  await tester.ensureVisible(find.text(label));
  await tester.tap(find.text(label));
  await tester.pumpAndSettle();
}

void main() {
  setUp(() {
    status = FakeBikeStatusRepository(_bikes);
    trips = FakeTripRepository();
    scanner = FakeScanner();
    rides = ActiveRideStore(MemoryStore());
  });

  testWidgets('opens on the camera', (tester) async {
    await _pump(tester);

    expect(find.text('Pair a bike'), findsOneWidget);
    expect(find.text("Point the camera at the QR code on the bike's handlebar."), findsOneWidget);
    expect(find.text('Looking for a QR code…'), findsOneWidget);
    expect(find.text('Enter code manually'), findsOneWidget);
  });

  testWidgets('a scanned available bike shows its card', (tester) async {
    await _pump(tester);
    await _scan(tester, 'https://kinetiq.pt/bikes/MB-2026-074');

    expect(find.text('✓ Bike found'), findsOneWidget);
    expect(find.text('MB-2026-074'), findsOneWidget);
    expect(find.text('City rev. C · Library Hub'), findsOneWidget);
    expect(find.text('Available'), findsOneWidget);
    expect(find.text('92%'), findsOneWidget);
    expect(find.text('57 km'), findsOneWidget);
    expect(find.text('Pair and start ride'), findsOneWidget);
    expect(find.text('Scan another bike'), findsOneWidget);
    expect(find.text('Starting the ride unlocks the bike.'), findsOneWidget);
    expect(find.byType(SampleDataBadge), findsOneWidget);
  });

  testWidgets('low battery is shown in the danger colour', (tester) async {
    await _pump(tester);
    await _scan(tester, 'MB-2026-017');

    final battery = tester.widget<Text>(find.text('12%'));
    expect(battery.style?.color, AppColors.light.danger);
    expect(find.text('7 km'), findsOneWidget);
  });

  testWidgets('an unknown code is not recognised', (tester) async {
    await _pump(tester);
    await _type(tester, 'mb-2026-999');

    expect(find.text('✕ Code not recognised'), findsOneWidget);
    expect(find.text('“MB-2026-999” isn\'t a KinetiQ bike. Check the code printed under the QR and try again.'),
        findsOneWidget);
    expect(find.text('Scan again'), findsOneWidget);
  });

  testWidgets('a code that is not a bike code is not recognised without calling the API', (tester) async {
    status.error = ApiErrorKind.network;
    await _pump(tester);
    await _type(tester, 'hello');

    expect(find.text('✕ Code not recognised'), findsOneWidget);
    expect(find.text('“HELLO” isn\'t a KinetiQ bike. Check the code printed under the QR and try again.'),
        findsOneWidget);
  });

  testWidgets('a bike in use is unavailable', (tester) async {
    await _pump(tester);
    await _scan(tester, 'MB-2026-023');

    expect(find.text('✕ Bike unavailable'), findsOneWidget);
    expect(find.text('MB-2026-023'), findsOneWidget);
    expect(find.text('In use'), findsOneWidget);
    expect(find.text('Another rider is using this bike. Pick another one at the hub.'), findsOneWidget);
  });

  testWidgets('a bike in maintenance cannot be ridden', (tester) async {
    await _pump(tester);
    await _scan(tester, 'MB-2026-061');

    expect(find.text('✕ Bike in maintenance'), findsOneWidget);
    expect(find.text('In maintenance'), findsOneWidget);
    expect(find.text("This bike is being repaired and can't be ridden. Pick another bike nearby."), findsOneWidget);
  });

  testWidgets('a retired bike is unavailable', (tester) async {
    await _pump(tester);
    await _scan(tester, 'MB-2026-004');

    expect(find.text('✕ Bike unavailable'), findsOneWidget);
    expect(find.text('Retired'), findsOneWidget);
    expect(find.text('This bike is no longer in the fleet. Pick another bike nearby.'), findsOneWidget);
  });

  testWidgets('a bike taken between the lookup and the start is unavailable', (tester) async {
    trips.startError = ApiErrorKind.conflict;
    await _pump(tester);
    await _scan(tester, 'MB-2026-074');
    await _tapButton(tester, 'Pair and start ride');

    expect(find.text('✕ Bike unavailable'), findsOneWidget);
    expect(find.text('Someone else just took this bike. Pick another one at the hub.'), findsOneWidget);
    expect(await rides.load(), isNull);
  });

  testWidgets('a start the rider may not do (403) is unavailable too', (tester) async {
    trips.startError = ApiErrorKind.forbidden;
    await _pump(tester);
    await _scan(tester, 'MB-2026-074');
    await _tapButton(tester, 'Pair and start ride');

    expect(find.text('✕ Bike unavailable'), findsOneWidget);
  });

  testWidgets('without a connection it says so instead of spinning', (tester) async {
    status.error = ApiErrorKind.network;
    await _pump(tester);
    await _scan(tester, 'MB-2026-074');

    expect(find.text("Can't reach KinetiQ. Check your connection and try again."), findsOneWidget);
    expect(find.byType(CircularProgressIndicator), findsNothing);
  });

  testWidgets('an unexpected failure on lookup says so instead of spinning', (tester) async {
    status.unexpected = StateError('boom');
    await _pump(tester);
    await _scan(tester, 'MB-2026-074');

    expect(find.text('✕ Something went wrong'), findsOneWidget);
    expect(find.text('Scan again'), findsOneWidget);
  });

  testWidgets('an unexpected failure on start says so instead of spinning', (tester) async {
    trips.unexpected = StateError('boom');
    await _pump(tester);
    await _scan(tester, 'MB-2026-074');
    await _tapButton(tester, 'Pair and start ride');

    expect(find.text('✕ Something went wrong'), findsOneWidget);
    expect(await rides.load(), isNull);
  });

  testWidgets('an empty manual code asks for the code', (tester) async {
    await _pump(tester);
    await _type(tester, '   ');

    expect(find.text('Type the code printed under the QR'), findsOneWidget);
    expect(find.text('Find bike'), findsOneWidget);
  });

  testWidgets('Scan again goes back to the camera', (tester) async {
    await _pump(tester);
    await _scan(tester, 'MB-2026-023');
    await _tapButton(tester, 'Scan again');

    expect(find.text('Looking for a QR code…'), findsOneWidget);
  });

  testWidgets('Enter code manually after an error opens the code form', (tester) async {
    await _pump(tester);
    await _scan(tester, 'MB-2026-023');
    await _tapButton(tester, 'Enter code manually');

    expect(find.text('Find bike'), findsOneWidget);
  });

  testWidgets('Pair and start ride starts the trip and keeps the ride on the phone', (tester) async {
    await _pump(tester);
    await _scan(tester, 'MB-2026-074');
    await _tapButton(tester, 'Pair and start ride');

    expect(trips.started, ['MB-2026-074']);
    final ride = (await rides.load())!;
    expect(ride.bikeId, 'MB-2026-074');
    expect(ride.startedAt, _now);
    expect(find.text('Pair and start ride'), findsNothing);
    expect(find.text('Looking for a QR code…'), findsNothing);
  });

  testWidgets('a session that can no longer be refreshed signs the rider out', (tester) async {
    status.error = ApiErrorKind.unauthorized;
    await _pump(tester);
    final container = ProviderScope.containerOf(tester.element(find.byType(RideScreen)));
    expect(await container.read(sessionProvider.future), isNotNull);

    await _scan(tester, 'MB-2026-074');

    expect(container.read(sessionProvider).value, isNull);
  });
}
