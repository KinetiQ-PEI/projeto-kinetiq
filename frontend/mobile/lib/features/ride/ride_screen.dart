import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../rides/active_ride_controller.dart';
import '../../rides/active_ride_store.dart';
import '../../theme/app_colors.dart';
import '../../widgets/page_heading.dart';
import 'pair_view.dart';

/// Ride tab: the ride in progress if there is one (also after the app was closed), otherwise pairing.
class RideScreen extends ConsumerWidget {
  const RideScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final ride = ref.watch(activeRideProvider);
    if (!ride.hasValue && ride.isLoading) return const Center(child: CircularProgressIndicator());
    final active = ride.value;
    return active == null ? const PairView() : _RideInProgress(ride: active);
  }
}

/// Placeholder until the live ride view (Task 6).
class _RideInProgress extends StatelessWidget {
  const _RideInProgress({required this.ride});

  final ActiveRide ride;

  @override
  Widget build(BuildContext context) => ListView(
        padding: const EdgeInsets.fromLTRB(16, 20, 16, 24),
        children: [
          PageHeading(eyebrow: 'Ride', title: ride.bikeId),
          const SizedBox(height: 16),
          Text('Ride in progress.', style: TextStyle(color: AppColors.of(context).text2)),
        ],
      );
}
