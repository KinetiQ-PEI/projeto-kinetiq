import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../theme/app_colors.dart';
import '../../widgets/app_card.dart';
import '../../widgets/page_heading.dart';
import '../../widgets/sample_data_badge.dart';
import 'ride_controller.dart';

/// "✓ Ride ended" with the ride's distance, time, average speed and CO₂ saved (rider-ride.html).
class RideEndedView extends ConsumerWidget {
  const RideEndedView({super.key, required this.summary});

  final RideSummary summary;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final c = AppColors.of(context);
    final where = summary.reportedProblem || summary.hub == null
        ? '${summary.bikeId} is locked.'
        : '${summary.bikeId} is locked and back at ${summary.hub}.';
    void dismiss() => ref.read(rideSummaryProvider.notifier).dismiss();

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 24),
      children: [
        PageHeading(
          eyebrow: 'Ride',
          title: '✓ Ride ended',
          trailing: summary.isSample ? const SampleDataBadge() : null,
        ),
        const SizedBox(height: 4),
        Text(where, style: TextStyle(color: c.text2)),
        if (summary.toMaintenance) ...[
          const SizedBox(height: 4),
          Text('This bike needs a check, so it goes to maintenance next.', style: TextStyle(color: c.text2)),
        ],
        const SizedBox(height: 16),
        GridView.count(
          crossAxisCount: 2,
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          mainAxisSpacing: 12,
          crossAxisSpacing: 12,
          childAspectRatio: 1.9,
          children: [
            _Tile(label: 'Distance', value: '${summary.distanceKm.toStringAsFixed(1)} km'),
            _Tile(label: 'Time', value: '${summary.time.inMinutes} min'),
            _Tile(label: 'Avg. speed', value: '${summary.avgKmh.round()} km/h'),
            _Tile(label: 'CO₂ saved', value: '${summary.co2Kg.toStringAsFixed(1)} kg', color: c.success),
          ],
        ),
        const SizedBox(height: 16),
        FilledButton(
          onPressed: () {
            dismiss();
            context.go('/impact');
          },
          child: const Text('See my impact'),
        ),
        const SizedBox(height: 16),
        OutlinedButton(onPressed: dismiss, child: const Text('Pair another bike')),
      ],
    );
  }
}

class _Tile extends StatelessWidget {
  const _Tile({required this.label, required this.value, this.color});

  final String label;
  final String value;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Text(label, style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: c.muted)),
          const SizedBox(height: 4),
          FittedBox(
            fit: BoxFit.scaleDown,
            alignment: Alignment.centerLeft,
            child: Text(value,
                style: Theme.of(context).textTheme.titleLarge?.copyWith(
                    fontSize: 28,
                    height: 1,
                    fontWeight: FontWeight.w700,
                    color: color ?? c.ink,
                    fontFeatures: const [FontFeature.tabularFigures()])),
          ),
        ],
      ),
    );
  }
}
