import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/features/impact/trees_row.dart';
import 'package:kinetiq_rider/impact/impact_models.dart';
import 'package:kinetiq_rider/impact/impact_repository.dart';
import 'package:kinetiq_rider/theme/app_colors.dart';
import 'package:kinetiq_rider/theme/app_theme.dart';
import 'package:kinetiq_rider/widgets/sample_data_badge.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/rider_app.dart';

Future<void> _openImpact(WidgetTester tester, RiderApp app) async {
  await app.pump(tester, riding: false);
  await tester.tap(find.text('My impact'));
  await tester.pumpAndSettle();
}

Future<void> _tap(WidgetTester tester, String text) async {
  await tester.ensureVisible(find.text(text));
  await tester.tap(find.text(text));
  await tester.pumpAndSettle();
}

List<TreeFill> _fills(WidgetTester tester) =>
    tester.widgetList<TreeIcon>(find.byType(TreeIcon)).map((t) => t.fill).toList();

void main() {
  testWidgets('This month shows the CO₂ saved, the trees and the recent trips', (tester) async {
    final app = RiderApp();
    await _openImpact(tester, app);

    expect(find.text('CO₂ saved'), findsOneWidget);
    expect(find.text('14.2'), findsOneWidget);
    expect(find.text(' kg'), findsOneWidget);
    expect(find.text('of CO₂ saved this month'), findsOneWidget);
    final delta = tester.widget<Text>(find.text('▲ 3.1 kg vs. October'));
    expect(delta.style?.color, AppColors.light.success);
    expect(find.text("That's like…"), findsOneWidget);
    expect(find.text('≈ 0.7 trees planted'), findsOneWidget);
    expect(find.text('What they absorb in a year · about 21 kg of CO₂ each'), findsOneWidget);
    expect(find.text('or 118 km not driven by car'), findsOneWidget);
    expect(find.text('Total distance'), findsOneWidget);
    expect(find.text('118 km'), findsOneWidget);
    expect(find.text('Trips'), findsWidgets);
    expect(find.text('23'), findsOneWidget);
    expect(find.text('Recent trips'), findsOneWidget);
    expect(find.text('Library Hub → Engineering'), findsOneWidget);
    expect(find.text('Today · 9:28'), findsOneWidget);
    expect(find.text('2.6 km'), findsOneWidget);
    expect(find.text('0.3 kg CO₂'), findsOneWidget);
    expect(find.text('Station Hub → Library Hub'), findsOneWidget);
    expect(find.text('Yesterday · 18:05'), findsOneWidget);
    expect(find.text('Engineering → Station Hub'), findsOneWidget);
    expect(find.byType(SampleDataBadge), findsOneWidget);
  });

  testWidgets('This year and All time switch the numbers', (tester) async {
    final app = RiderApp();
    await _openImpact(tester, app);

    await _tap(tester, 'This year');
    expect(find.text('86.4'), findsOneWidget);
    expect(find.text('of CO₂ saved in 2026'), findsOneWidget);
    expect(find.text('▲ 18.0 kg vs. 2025'), findsOneWidget);
    expect(find.text('141'), findsOneWidget);
    expect(find.text('720 km'), findsOneWidget);

    await _tap(tester, 'All time');
    expect(find.text('112.8'), findsOneWidget);
    final since = tester.widget<Text>(find.text('Riding with KinetiQ since March 2025'));
    expect(since.style?.color, AppColors.light.muted);
    expect(find.text('186'), findsOneWidget);
  });

  testWidgets('the chosen period is marked as selected for screen readers', (tester) async {
    final app = RiderApp();
    await _openImpact(tester, app);
    await _tap(tester, 'This year');

    expect(tester.getSemantics(find.text('This year')), isSemantics(isSelected: true, isButton: true));
  });

  testWidgets('See all trips opens My trips', (tester) async {
    final app = RiderApp();
    await _openImpact(tester, app);
    await _tap(tester, 'See all trips');

    expect(find.text('Your trips will show up here.'), findsOneWidget);
  });

  group('trees row', () {
    Future<void> pumpTrees(WidgetTester tester, double trees) => tester.pumpWidget(MaterialApp(
          theme: buildTheme(Brightness.light, useGoogleFonts: false),
          home: Scaffold(body: TreesRow(trees: trees)),
        ));

    testWidgets('0.7 trees: one partial, five empty', (tester) async {
      await pumpTrees(tester, 0.7);
      expect(_fills(tester), [TreeFill.part, ...List.filled(5, TreeFill.none)]);
    });

    testWidgets('4.1 trees: four full, one partial, one empty', (tester) async {
      await pumpTrees(tester, 4.1);
      expect(_fills(tester), [...List.filled(4, TreeFill.full), TreeFill.part, TreeFill.none]);
    });

    testWidgets('3 trees: three full and no partial', (tester) async {
      await pumpTrees(tester, 3);
      expect(_fills(tester), [...List.filled(3, TreeFill.full), ...List.filled(3, TreeFill.none)]);
    });

    testWidgets('more than 6 trees fills all six', (tester) async {
      await pumpTrees(tester, 8.4);
      expect(_fills(tester), List.filled(6, TreeFill.full));
    });

    testWidgets('screen readers hear the number of trees', (tester) async {
      await pumpTrees(tester, 0.7);
      expect(find.bySemanticsLabel('About 0.7 trees'), findsOneWidget);
    });
  });

  test('sample trips are dated relative to now', () async {
    final repo = SampleImpactRepository(() => DateTime(2026, 12, 10, 12));
    final trips = await repo.recentTrips();

    expect(trips.first.endedAt, DateTime(2026, 12, 10, 9, 28));
    expect(trips[1].endedAt, DateTime(2026, 12, 9, 18, 5));
    expect((await repo.summary(ImpactPeriod.month)).isSample, isTrue);
  });
}
