import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../rides/active_ride_controller.dart';
import 'live_ride_view.dart';
import 'pair_view.dart';
import 'ride_controller.dart';
import 'ride_ended_view.dart';

/// Ride tab: the ride in progress if there is one (also after the app was closed), the summary of the
/// ride that just ended, or pairing.
class RideScreen extends ConsumerWidget {
  const RideScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final ride = ref.watch(activeRideProvider);
    if (!ride.hasValue && ride.isLoading) return const Center(child: CircularProgressIndicator());
    final active = ride.value;
    if (active != null) return LiveRideView(ride: active);
    final summary = ref.watch(rideSummaryProvider);
    if (summary != null) return RideEndedView(summary: summary);
    return const PairView();
  }
}
