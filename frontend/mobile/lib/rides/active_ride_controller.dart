import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../data_providers.dart';
import 'active_ride_store.dart';

/// The ride in progress, or null. Starts from the one saved on the phone, so a ride survives the
/// app being closed; the Ride tab shows the live ride when there is one, otherwise pairing.
class ActiveRideController extends AsyncNotifier<ActiveRide?> {
  @override
  Future<ActiveRide?> build() async {
    try {
      return await ref.read(activeRideStoreProvider).load();
    } on Exception {
      return null;
    }
  }

  /// Called once the backend has started the trip. The screen switches even if saving fails.
  Future<void> start(ActiveRide ride) async {
    state = AsyncData(ride);
    try {
      await ref.read(activeRideStoreProvider).save(ride);
    } on Exception {
      // Not saved: the ride still shows now, it just won't be restored after a restart.
    }
  }

  Future<void> clear() async {
    state = const AsyncData(null);
    try {
      await ref.read(activeRideStoreProvider).clear();
    } on Exception {
      // Nothing else to do: the next start overwrites it.
    }
  }
}

final activeRideProvider = AsyncNotifierProvider<ActiveRideController, ActiveRide?>(ActiveRideController.new);
