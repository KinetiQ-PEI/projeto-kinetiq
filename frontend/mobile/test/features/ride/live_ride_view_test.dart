import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/api/api_exception.dart';
import 'package:kinetiq_rider/bikes/bike_models.dart';
import 'package:kinetiq_rider/theme/app_colors.dart';
import 'package:kinetiq_rider/widgets/sample_data_badge.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/rider_app.dart';

late RiderApp app;

Future<void> _riding(WidgetTester tester, {int battery = 87}) async {
  await app.pump(tester);
  app.telemetry.emit(battery: battery);
  await tester.pumpAndSettle();
}

Future<void> _tap(WidgetTester tester, Finder finder) async {
  await tester.ensureVisible(finder);
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Finder get _confirmEnd => find.widgetWithText(FilledButton, 'End ride');

void main() {
  setUp(() => app = RiderApp());

  testWidgets('shows the live values of the ride', (tester) async {
    await _riding(tester);

    expect(find.text('MB-2026-074'), findsOneWidget);
    expect(find.text('12 min · 2.6 km'), findsOneWidget);
    expect(find.text('Assist · Eco'), findsOneWidget);
    expect(find.text('SPEED'), findsOneWidget);
    expect(find.text('18'), findsOneWidget);
    expect(find.text('km/h'), findsOneWidget);
    expect(find.text('BATTERY'), findsOneWidget);
    expect(find.text('87%'), findsOneWidget);
    expect(find.text('Enough for this trip'), findsOneWidget);
    expect(find.text('RANGE'), findsOneWidget);
    expect(find.text('54'), findsOneWidget);
    expect(find.text('At Eco assist'), findsOneWidget);
    expect(find.text('End ride'), findsOneWidget);
    expect(find.text('Report a problem'), findsOneWidget);
    expect(find.text('Live'), findsOneWidget);
    expect(find.byType(SampleDataBadge), findsOneWidget);
    expect(app.telemetry.startBattery, 92);
  });

  testWidgets('low battery warns the rider in the danger colour', (tester) async {
    await _riding(tester, battery: 14);

    final note = tester.widget<Text>(find.text('⚠ Low battery · end soon'));
    expect(note.style?.color, AppColors.light.danger);
    expect(tester.widget<Text>(find.text('14%')).style?.color, AppColors.light.danger);
  });

  testWidgets('data older than 10 s is marked out of date with its age', (tester) async {
    await _riding(tester);

    app.now = app.now.add(const Duration(seconds: 40));
    await tester.pump(const Duration(seconds: 1));

    expect(find.text('⚠ Out of date'), findsOneWidget);
    expect(find.text('⚠ Data out of date · last update 40 s ago. Showing the last known values.'), findsOneWidget);
    expect(find.text('Live'), findsNothing);

    app.telemetry.emit(speed: 20);
    await tester.pump();

    expect(find.text('Live'), findsOneWidget);
    expect(find.textContaining('Data out of date'), findsNothing);
  });

  testWidgets('End ride asks first and Keep riding closes the sheet', (tester) async {
    await _riding(tester);
    await _tap(tester, find.text('End ride'));

    expect(find.text('End ride?'), findsOneWidget);
    expect(find.text('Park MB-2026-074 at a hub first. Ending the ride locks the bike.'), findsOneWidget);
    expect(find.text('12 min · 2.6 km so far'), findsOneWidget);

    await _tap(tester, find.text('Keep riding'));

    expect(find.text('End ride?'), findsNothing);
    expect(app.trips.ended, isEmpty);
  });

  testWidgets('ending the ride shows the summary and forgets the ride', (tester) async {
    await _riding(tester);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);

    expect(app.trips.ended, ['MB-2026-074']);
    expect(await app.rides.load(), isNull);
    expect(find.text('✓ Ride ended'), findsOneWidget);
    expect(find.text('MB-2026-074 is locked and back at Library Hub.'), findsOneWidget);
    expect(find.text('Distance'), findsOneWidget);
    expect(find.text('2.6 km'), findsOneWidget);
    expect(find.text('Time'), findsOneWidget);
    expect(find.text('12 min'), findsOneWidget);
    expect(find.text('Avg. speed'), findsOneWidget);
    expect(find.text('13 km/h'), findsOneWidget);
    expect(find.text('CO₂ saved'), findsOneWidget);
    expect(find.text('0.3 kg'), findsOneWidget);
    expect(find.text('See my impact'), findsOneWidget);
    expect(find.text('Pair another bike'), findsOneWidget);
    expect(find.text('Live'), findsNothing);
    expect(find.textContaining('maintenance'), findsNothing);
  });

  testWidgets('a bike that goes to maintenance after the ride says so', (tester) async {
    app.trips.endState = BikeState.inMaintenance;
    await _riding(tester);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);

    expect(find.text('✓ Ride ended'), findsOneWidget);
    expect(find.text('This bike needs a check, so it goes to maintenance next.'), findsOneWidget);
  });

  testWidgets('without a connection the sheet stays open and the ride is kept', (tester) async {
    app.trips.endError = ApiErrorKind.network;
    await _riding(tester);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);

    expect(find.text('End ride?'), findsOneWidget);
    expect(find.text("Can't reach KinetiQ. Check your connection and try again."), findsOneWidget);
    expect((await app.rides.load())!.bikeId, 'MB-2026-074');
    expect(find.text('✓ Ride ended'), findsNothing);
  });

  testWidgets('a summary with a sample hub is marked as sample even with real telemetry', (tester) async {
    await app.pump(tester);
    app.telemetry.emit(isSample: false);
    await tester.pumpAndSettle();
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);

    expect(find.text('✓ Ride ended'), findsOneWidget);
    expect(find.byType(SampleDataBadge), findsOneWidget);
  });

  testWidgets('a telemetry failure shows offline until readings come back', (tester) async {
    await _riding(tester);

    app.telemetry.fail();
    await tester.pump();
    await tester.pump(const Duration(seconds: 2));
    expect(find.text('✕ Offline'), findsOneWidget);
    expect(find.textContaining('No connection. Your ride continues'), findsOneWidget);

    app.telemetry.emit();
    await tester.pump();
    expect(find.text('Live'), findsOneWidget);
    expect(find.textContaining('No connection'), findsNothing);
  });

  testWidgets('an unexpected failure keeps the sheet open with an error and the ride kept', (tester) async {
    app.trips.unexpected = StateError('boom');
    await _riding(tester);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);

    expect(find.text("Something went wrong and the ride wasn't ended. Try again."), findsOneWidget);
    expect(tester.widget<FilledButton>(_confirmEnd).onPressed, isNotNull);
    expect((await app.rides.load())!.bikeId, 'MB-2026-074');
  });

  testWidgets('a trip already ended elsewhere (409, bike no longer in use) counts as ended', (tester) async {
    app.trips.endError = ApiErrorKind.conflict;
    await _riding(tester);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);

    expect(find.text('✓ Ride ended'), findsOneWidget);
    expect(await app.rides.load(), isNull);
  });

  testWidgets('Report a problem ends the ride and sends the bike to maintenance', (tester) async {
    await _riding(tester);
    await _tap(tester, find.text('Report a problem'));

    expect(find.text("Tell us what's wrong. Reporting ends the ride and sends MB-2026-074 to maintenance."),
        findsOneWidget);
    await tester.enterText(find.byType(TextField), 'Flat tyre');
    await _tap(tester, find.text('Report and end ride'));

    expect(app.trips.breakdowns, [('MB-2026-074', 'Flat tyre')]);
    expect(find.text('✓ Ride ended'), findsOneWidget);
    expect(find.text('MB-2026-074 is locked.'), findsOneWidget);
    expect(find.text('This bike needs a check, so it goes to maintenance next.'), findsOneWidget);
    expect(await app.rides.load(), isNull);
  });

  testWidgets('the problem description stops at 489 characters (the backend stores "Breakdown: " + it in 500)',
      (tester) async {
    await _riding(tester);
    await _tap(tester, find.text('Report a problem'));

    expect(tester.widget<TextField>(find.byType(TextField)).maxLength, 489);
  });

  testWidgets('a report on a ride that had already ended says the problem was not reported', (tester) async {
    app.trips.endError = ApiErrorKind.conflict; // and the bike is AVAILABLE again
    await _riding(tester);
    await _tap(tester, find.text('Report a problem'));
    await tester.enterText(find.byType(TextField), 'Brakes not working');
    await _tap(tester, find.text('Report and end ride'));

    expect(find.text('✓ Ride ended'), findsOneWidget);
    expect(find.text('Your ride had already ended, so the problem wasn\'t reported.'), findsOneWidget);
    expect(find.text('This bike needs a check, so it goes to maintenance next.'), findsNothing);
  });

  testWidgets('Pair another bike goes back to pairing', (tester) async {
    await _riding(tester);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);
    await _tap(tester, find.text('Pair another bike'));

    expect(find.text('Pair a bike'), findsOneWidget);
  });

  testWidgets('See my impact opens the impact tab', (tester) async {
    await _riding(tester);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, _confirmEnd);
    await _tap(tester, find.text('See my impact'));

    expect(find.text('MY IMPACT'), findsOneWidget);
  });
}
