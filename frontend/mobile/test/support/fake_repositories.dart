import 'package:kinetiq_rider/api/api_exception.dart';
import 'package:kinetiq_rider/bikes/bike_models.dart';
import 'package:kinetiq_rider/bikes/bike_status_repository.dart';
import 'package:kinetiq_rider/rides/trip_repository.dart';

/// Bike states for tests: a bike that isn't in [states] is a 404; [error] makes every call fail;
/// [unexpected] is thrown as is (a failure that isn't an ApiException).
class FakeBikeStatusRepository implements BikeStatusRepository {
  FakeBikeStatusRepository([this.states = const {}]);

  final Map<String, BikeState> states;
  ApiErrorKind? error;
  Object? unexpected;

  @override
  Future<BikeStatus> fetch(String bikeId) async {
    if (unexpected != null) throw unexpected!;
    if (error != null) throw ApiException(error!);
    final state = states[bikeId];
    if (state == null) throw const ApiException(ApiErrorKind.notFound, status: 404);
    return BikeStatus(bikeId: bikeId, state: state, allowedEvents: {if (state == BikeState.available) 'START_TRIP'});
  }
}

class FakeTripRepository implements TripRepository {
  final List<String> started = [];
  final List<String> ended = [];
  final List<(String, String?)> breakdowns = [];
  ApiErrorKind? startError;
  ApiErrorKind? endError;

  /// Thrown as is by start/end (a failure that isn't an ApiException).
  Object? unexpected;

  /// State END_TRIP leaves the bike in (IN_MAINTENANCE when a ticket was opened during the ride).
  BikeState endState = BikeState.available;

  @override
  Future<BikeStatus> start(String bikeId) async {
    if (unexpected != null) throw unexpected!;
    if (startError != null) throw ApiException(startError!);
    started.add(bikeId);
    return BikeStatus(bikeId: bikeId, state: BikeState.inUse, allowedEvents: const {'END_TRIP'});
  }

  @override
  Future<BikeStatus> end(String bikeId) async {
    if (unexpected != null) throw unexpected!;
    if (endError != null) throw ApiException(endError!);
    ended.add(bikeId);
    return BikeStatus(bikeId: bikeId, state: endState);
  }

  @override
  Future<void> reportBreakdown(String bikeId, String? reason) async {
    if (endError != null) throw ApiException(endError!);
    breakdowns.add((bikeId, reason));
  }
}
