import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/shell/router.dart';
import 'package:kinetiq_rider/theme/app_theme.dart';
import 'package:kinetiq_rider/widgets/sample_data_badge.dart';
import 'package:material_ui/material_ui.dart';

import '../support/device_fakes.dart';

Widget _app() => ProviderScope(
      overrides: deviceFakes(),
      child: MaterialApp.router(
        theme: buildTheme(Brightness.light, useGoogleFonts: false),
        routerConfig: buildRouter(),
      ),
    );

void main() {
  testWidgets('bottom navigation has the three tabs of the mockup', (tester) async {
    await tester.pumpWidget(_app());
    await tester.pumpAndSettle();

    expect(find.text('Ride'), findsOneWidget);
    expect(find.text('My trips'), findsOneWidget);
    expect(find.text('My impact'), findsOneWidget);
    expect(find.text('Pair a bike'), findsOneWidget);
  });

  testWidgets('tapping My impact opens the impact tab', (tester) async {
    await tester.pumpWidget(_app());
    await tester.pumpAndSettle();

    await tester.tap(find.text('My impact'));
    await tester.pumpAndSettle();

    expect(find.text('CO₂ saved'), findsOneWidget);
    expect(find.text('Pair a bike'), findsNothing);
  });

  testWidgets('the dark theme uses the dark background of the mockups', (tester) async {
    final theme = buildTheme(Brightness.dark, useGoogleFonts: false);
    expect(theme.scaffoldBackgroundColor, const Color(0xFF0D1117));
  });

  testWidgets('SampleDataBadge says Sample data', (tester) async {
    await tester.pumpWidget(MaterialApp(
      theme: buildTheme(Brightness.light, useGoogleFonts: false),
      home: const Scaffold(body: SampleDataBadge()),
    ));

    expect(find.text('Sample data'), findsOneWidget);
  });
}
