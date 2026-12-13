import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/features/trips/trip_format.dart';
import 'package:kinetiq_rider/features/trips/trips_screen.dart';

import '../../support/rider_app.dart';

void main() {
  testWidgets('My trips shows the empty state until trip history exists', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: false);
    await tester.tap(find.text('My trips'));
    await tester.pumpAndSettle();

    expect(find.byType(TripsScreen), findsOneWidget);
    expect(find.text('Your trips will show up here.'), findsOneWidget);
    expect(find.text('Coming soon'), findsOneWidget);
  });

  test('trip dates read Today, Yesterday or the day and month', () {
    final now = DateTime(2026, 12, 10, 12);
    expect(tripWhen(DateTime(2026, 12, 10, 9, 28), now), 'Today · 9:28');
    expect(tripWhen(DateTime(2026, 12, 9, 18, 5), now), 'Yesterday · 18:05');
    expect(tripWhen(DateTime(2026, 12, 2, 7, 0), now), '2 Dec · 7:00');
  });

  test('yesterday is still Yesterday across a daylight saving change', () {
    // Clocks went forward on 29 Mar 2026 in Portugal: that day had 23 hours.
    expect(tripWhen(DateTime(2026, 3, 29, 18, 5), DateTime(2026, 3, 30, 9)), 'Yesterday · 18:05');
    expect(tripWhen(DateTime(2026, 10, 25, 18, 5), DateTime(2026, 10, 26, 9)), 'Yesterday · 18:05');
  });
}
