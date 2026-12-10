import '../api/api_client.dart';
import '../bikes/bike_models.dart';

/// Starts and ends a trip (the bike goes AVAILABLE → IN_USE → AVAILABLE).
abstract class TripRepository {
  /// Throws ApiException: conflict/forbidden when the bike can't be taken now.
  Future<BikeStatus> start(String bikeId);

  Future<BikeStatus> end(String bikeId);
}

/// POST /bikes/{id}/transitions with START_TRIP / END_TRIP.
class HttpTripRepository implements TripRepository {
  HttpTripRepository(this._api);

  final ApiClient _api;

  @override
  Future<BikeStatus> start(String bikeId) => _transition(bikeId, 'START_TRIP');

  @override
  Future<BikeStatus> end(String bikeId) => _transition(bikeId, 'END_TRIP');

  Future<BikeStatus> _transition(String bikeId, String event) async => BikeStatus.fromJson(
        await _api.postJson('/bikes/${Uri.encodeComponent(bikeId)}/transitions', {'event': event}),
      );
}
