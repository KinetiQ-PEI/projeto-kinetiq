import 'package:flutter_test/flutter_test.dart';

import '../../support/rider_app.dart';

void main() {
  testWidgets('the camera is off while another tab is open', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: false);
    // Hidden tabs stay mounted, so look offstage too.
    final camera = find.text('Fake scan', skipOffstage: false);
    expect(camera, findsOneWidget);

    await tester.tap(find.text('My impact'));
    await tester.pumpAndSettle();
    expect(camera, findsNothing);

    await tester.tap(find.text('Ride'));
    await tester.pumpAndSettle();
    expect(camera, findsOneWidget);
  });
}
