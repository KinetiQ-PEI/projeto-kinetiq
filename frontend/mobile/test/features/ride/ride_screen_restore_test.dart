import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/rider_app.dart';

void main() {
  testWidgets('an app reopened mid-ride opens on that ride, not on pairing', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: true);

    expect(find.text('MB-2026-074'), findsOneWidget);
    expect(find.text('End ride'), findsOneWidget);
    expect(find.text('Pair a bike'), findsNothing);
  });

  testWidgets('End ride still works on the restored ride', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: true);

    await tester.tap(find.text('End ride'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, 'End ride'));
    await tester.pumpAndSettle();

    expect(app.trips.ended, ['MB-2026-074']);
    expect(find.text('✓ Ride ended'), findsOneWidget);
  });

  testWidgets('with no ride saved the Ride tab is pairing', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: false);

    expect(find.text('Pair a bike'), findsOneWidget);
  });
}
