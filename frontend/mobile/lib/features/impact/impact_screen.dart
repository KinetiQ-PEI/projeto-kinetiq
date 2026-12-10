import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../clock.dart';
import '../../data_providers.dart';
import '../../impact/impact_models.dart';
import '../../theme/app_colors.dart';
import '../../widgets/app_card.dart';
import '../../widgets/page_heading.dart';
import '../../widgets/sample_data_badge.dart';
import '../../widgets/stat_tile.dart';
import '../trips/trip_format.dart';
import 'trees_row.dart';

final impactSummaryProvider = FutureProvider.autoDispose.family<ImpactSummary, ImpactPeriod>(
  (ref, period) => ref.watch(impactRepositoryProvider).summary(period),
);

final recentTripsProvider = FutureProvider.autoDispose<List<TripItem>>(
  (ref) => ref.watch(impactRepositoryProvider).recentTrips(),
);

/// "My impact" (rider-impact.html): CO₂ saved per period, trees, distance, trips and recent trips.
class ImpactScreen extends ConsumerStatefulWidget {
  const ImpactScreen({super.key});

  @override
  ConsumerState<ImpactScreen> createState() => _ImpactScreenState();
}

class _ImpactScreenState extends ConsumerState<ImpactScreen> {
  var _period = ImpactPeriod.month;
  ImpactSummary? _shown;

  @override
  Widget build(BuildContext context) {
    final summary = ref.watch(impactSummaryProvider(_period));
    // Keep the previous numbers on screen while the new period loads (no flash).
    if (summary.hasValue) _shown = summary.value;
    final shown = summary.hasError ? null : _shown;
    final trips = ref.watch(recentTripsProvider);

    return SingleChildScrollView(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 24),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          PageHeading(
            eyebrow: 'My impact',
            title: 'CO₂ saved',
            trailing: (shown?.isSample ?? false) ? const SampleDataBadge() : null,
          ),
          const SizedBox(height: 16),
          _PeriodPicker(selected: _period, onSelected: (p) => setState(() => _period = p)),
          const SizedBox(height: 16),
          if (summary.hasError)
            _LoadError(onRetry: () => ref.invalidate(impactSummaryProvider(_period)))
          else if (shown == null)
            const Padding(
              padding: EdgeInsets.all(24),
              child: Center(child: CircularProgressIndicator()),
            )
          else ...[
            _Co2Card(summary: shown),
            const SizedBox(height: 16),
            _TreesCard(summary: shown),
            const SizedBox(height: 16),
            StatTileRow(
              left: StatTile(label: 'Total distance', value: '${shown.distanceKm} km'),
              right: StatTile(label: 'Trips', value: '${shown.trips}'),
            ),
          ],
          const SizedBox(height: 16),
          _RecentTrips(trips: trips.value ?? const [], now: ref.watch(clockProvider)()),
        ],
      ),
    );
  }
}

class _PeriodPicker extends StatelessWidget {
  const _PeriodPicker({required this.selected, required this.onSelected});

  final ImpactPeriod selected;
  final ValueChanged<ImpactPeriod> onSelected;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return Semantics(
      label: 'Period',
      container: true,
      child: Row(
        children: [
          for (final p in ImpactPeriod.values) ...[
            if (p != ImpactPeriod.values.first) const SizedBox(width: 8),
            Expanded(
              child: Semantics(
                button: true,
                selected: p == selected,
                child: Material(
                  color: p == selected ? c.inverse : c.surface,
                  shape: StadiumBorder(side: BorderSide(color: p == selected ? c.inverse : c.borderStrong)),
                  child: InkWell(
                    customBorder: const StadiumBorder(),
                    onTap: () => onSelected(p),
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(minHeight: 44),
                      child: Center(
                        child: Text(
                          p.label,
                          style: TextStyle(
                            fontSize: 14,
                            fontWeight: FontWeight.w600,
                            color: p == selected ? c.onInverse : c.ink,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _Co2Card extends StatelessWidget {
  const _Co2Card({required this.summary});

  final ImpactSummary summary;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final heading = Theme.of(context).textTheme.titleLarge;
    return Semantics(
      liveRegion: true,
      child: AppCard(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            FittedBox(
              fit: BoxFit.scaleDown,
              alignment: Alignment.centerLeft,
              child: Row(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.baseline,
                textBaseline: TextBaseline.alphabetic,
                children: [
                  Text(
                    summary.co2Kg.toStringAsFixed(1),
                    style: heading?.copyWith(
                      fontSize: 56,
                      height: 1,
                      fontWeight: FontWeight.w700,
                      letterSpacing: -1.7,
                      color: c.ink,
                      fontFeatures: const [FontFeature.tabularFigures()],
                    ),
                  ),
                  Text(
                    ' kg',
                    style: heading?.copyWith(fontSize: 24, fontWeight: FontWeight.w600, color: c.ink),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 6),
            Text('of CO₂ ${summary.label}', style: TextStyle(fontSize: 16, color: c.text2)),
            const SizedBox(height: 6),
            Text(
              summary.delta,
              style: TextStyle(
                fontSize: 13,
                fontWeight: FontWeight.w600,
                color: summary.deltaIsIncrease ? c.success : c.muted,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _TreesCard extends StatelessWidget {
  const _TreesCard({required this.summary});

  final ImpactSummary summary;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final trees = summary.trees == summary.trees.roundToDouble()
        ? summary.trees.toInt().toString()
        : summary.trees.toString();
    return AppCard(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Semantics(
            header: true,
            child: Text(
              "That's like…",
              style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: c.ink),
            ),
          ),
          const SizedBox(height: 12),
          TreesRow(trees: summary.trees),
          const SizedBox(height: 12),
          Text(
            '≈ $trees trees planted',
            style: Theme.of(context).textTheme.titleLarge?.copyWith(fontSize: 22, fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 2),
          Text('What they absorb in a year · about 21 kg of CO₂ each', style: TextStyle(fontSize: 13, color: c.muted)),
          const SizedBox(height: 12),
          Divider(height: 1, color: c.border),
          const SizedBox(height: 12),
          Row(
            children: [
              Icon(Icons.directions_car_outlined, size: 22, color: c.text2),
              const SizedBox(width: 10),
              Expanded(
                child: Text.rich(
                  TextSpan(
                    children: [
                      const TextSpan(text: 'or '),
                      TextSpan(
                        text: '${summary.distanceKm} km',
                        style: const TextStyle(fontWeight: FontWeight.w700),
                      ),
                      const TextSpan(text: ' not driven by car'),
                    ],
                  ),
                  style: TextStyle(fontSize: 14, color: c.text2),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _RecentTrips extends StatelessWidget {
  const _RecentTrips({required this.trips, required this.now});

  final List<TripItem> trips;
  final DateTime now;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return AppCard(
      padding: EdgeInsets.zero,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 8, 0),
            child: Row(
              children: [
                Expanded(
                  child: Semantics(
                    header: true,
                    child: Text(
                      'Recent trips',
                      style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: c.ink),
                    ),
                  ),
                ),
                TextButton(
                  onPressed: () => context.go('/trips'),
                  style: TextButton.styleFrom(minimumSize: const Size(44, 44)),
                  child: const Text('See all trips', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                ),
              ],
            ),
          ),
          for (final t in trips)
            Container(
              constraints: const BoxConstraints(minHeight: 56),
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
              decoration: BoxDecoration(
                border: Border(top: BorderSide(color: c.border)),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '${t.from} → ${t.to}',
                          style: TextStyle(fontSize: 14, fontWeight: FontWeight.w600, color: c.ink),
                        ),
                        Text(tripWhen(t.endedAt, now), style: TextStyle(fontSize: 13, color: c.muted)),
                      ],
                    ),
                  ),
                  const SizedBox(width: 12),
                  Column(
                    crossAxisAlignment: CrossAxisAlignment.end,
                    children: [
                      Text(
                        '${t.distanceKm.toStringAsFixed(1)} km',
                        style: TextStyle(fontSize: 14, fontWeight: FontWeight.w600, color: c.ink),
                      ),
                      Text(
                        '${t.co2Kg.toStringAsFixed(1)} kg CO₂',
                        style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: c.success),
                      ),
                    ],
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }
}

class _LoadError extends StatelessWidget {
  const _LoadError({required this.onRetry});

  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) => AppCard(
    padding: const EdgeInsets.all(20),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text("Can't load your impact right now.", style: TextStyle(color: AppColors.of(context).ink)),
        const SizedBox(height: 12),
        OutlinedButton(onPressed: onRetry, child: const Text('Try again')),
      ],
    ),
  );
}
