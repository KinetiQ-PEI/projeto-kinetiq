import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../theme/app_colors.dart';
import '../../widgets/page_heading.dart';
import '../../widgets/sample_data_badge.dart';
import '../../widgets/stat_tile.dart';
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
        if (summary.reportNotSent) ...[
          const SizedBox(height: 4),
          Text("Your ride had already ended, so the problem wasn't reported.",
              style: TextStyle(color: c.danger, fontWeight: FontWeight.w600)),
        ],
        if (summary.toMaintenance) ...[
          const SizedBox(height: 4),
          Text('This bike needs a check, so it goes to maintenance next.', style: TextStyle(color: c.text2)),
        ],
        const SizedBox(height: 16),
        StatTileRow(
          left: StatTile(label: 'Distance', value: '${summary.distanceKm.toStringAsFixed(1)} km'),
          right: StatTile(label: 'Time', value: '${summary.time.inMinutes} min'),
        ),
        const SizedBox(height: 12),
        StatTileRow(
          left: StatTile(label: 'Avg. speed', value: '${summary.avgKmh.round()} km/h'),
          right: StatTile(label: 'CO₂ saved', value: '${summary.co2Kg.toStringAsFixed(1)} kg', color: c.success),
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
