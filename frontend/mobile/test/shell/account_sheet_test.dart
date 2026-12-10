import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/rider_app.dart';

Finder get _signOut => find.widgetWithText(OutlinedButton, 'Sign out');

Future<void> _tap(WidgetTester tester, Finder finder) async {
  await tester.ensureVisible(finder);
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('Sign out is blocked while a ride is in progress', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: true);

    await _tap(tester, find.text('RR'));

    expect(find.text('End your ride before signing out.'), findsOneWidget);
    expect(tester.widget<OutlinedButton>(_signOut).onPressed, isNull);
    expect(app.auth.logoutCalls, 0);
  });

  testWidgets('without a ride Sign out works', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: false);

    await _tap(tester, find.text('RR'));
    expect(find.text('End your ride before signing out.'), findsNothing);
    await _tap(tester, _signOut);

    expect(app.auth.logoutCalls, 1);
    expect(find.text('Sign in'), findsOneWidget);
  });

  testWidgets('the summary of the last ride is gone after signing out', (tester) async {
    final app = RiderApp();
    await app.pump(tester, riding: true);
    await _tap(tester, find.text('End ride'));
    await _tap(tester, find.widgetWithText(FilledButton, 'End ride'));
    expect(find.text('✓ Ride ended'), findsOneWidget);

    await _tap(tester, find.text('RR'));
    await _tap(tester, _signOut);
    await _tap(tester, find.text('Sign in'));

    expect(find.text('✓ Ride ended'), findsNothing);
    expect(find.text('Pair a bike'), findsOneWidget);
  });
}
