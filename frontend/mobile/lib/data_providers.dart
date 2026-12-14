import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'auth/auth_providers.dart';
import 'bikes/bike_details_repository.dart';
import 'bikes/bike_status_repository.dart';
import 'clock.dart';
import 'impact/impact_repository.dart';
import 'rides/active_ride_store.dart';
import 'rides/live_telemetry_repository.dart';
import 'rides/trip_repository.dart';

// The only place that picks the real (HTTP) or the sample implementation of each piece of data.
// When the backend gets a new rider endpoint, swap the Sample… class for an Http… one here;
// the screens don't change.

/// Real: GET /bikes/{id}/state.
final bikeStatusRepositoryProvider =
    Provider<BikeStatusRepository>((ref) => HttpBikeStatusRepository(ref.watch(apiClientProvider)));

/// Sample: riders can't read GET /bikes/{id} yet.
final bikeDetailsRepositoryProvider = Provider<BikeDetailsRepository>((ref) => SampleBikeDetailsRepository());

/// Real: POST /bikes/{id}/transitions (START_TRIP / END_TRIP).
final tripRepositoryProvider = Provider<TripRepository>((ref) => HttpTripRepository(ref.watch(apiClientProvider)));

/// On the phone (secure storage).
final activeRideStoreProvider = Provider<ActiveRideStore>((ref) => ActiveRideStore(ref.watch(secureStoreProvider)));

/// Sample: no live telemetry endpoint for riders yet.
final liveTelemetryRepositoryProvider =
    Provider<LiveTelemetryRepository>((ref) => SampleLiveTelemetryRepository());

/// Sample: no rider endpoint for trips and CO₂ yet (trips are recorded in the backend's trips table).
final impactRepositoryProvider =
    Provider<ImpactRepository>((ref) => SampleImpactRepository(ref.watch(clockProvider)));
