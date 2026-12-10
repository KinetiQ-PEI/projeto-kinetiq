import '../api/api_client.dart';
import '../bikes/bike_models.dart';

/// Starts and ends a trip (the bike goes AVAILABLE → IN_USE → AVAILABLE).
abstract class TripRepository {
  /// Throws ApiException: conflict/forbidden when the bike can't be taken now.
  Future<BikeStatus> start(String bikeId);

  Future<BikeStatus> end(String bikeId);

  /// The rider reports a breakdown mid-ride: the backend opens a ticket, ends the trip and sends the
  /// bike to maintenance, in one go. Throws ApiException(conflict) if the bike is not in use.
  Future<void> reportBreakdown(String bikeId, String? reason);
}

/// POST /bikes/{id}/transitions with START_TRIP / END_TRIP.
class HttpTripRepository implements TripRepository {
  HttpTripRepository(this._api);

  final ApiClient _api;

  @override
  Future<BikeStatus> start(String bikeId) => _transition(bikeId, 'START_TRIP');

  @override
  Future<BikeStatus> end(String bikeId) => _transition(bikeId, 'END_TRIP');

  /// POST /bikes/{id}/breakdown (reason optional, up to 500 characters).
  @override
  Future<void> reportBreakdown(String bikeId, String? reason) async {
    final text = reason?.trim() ?? '';
    await _api.postJson('/bikes/${Uri.encodeComponent(bikeId)}/breakdown', {if (text.isNotEmpty) 'reason': text});
  }

  Future<BikeStatus> _transition(String bikeId, String event) async => BikeStatus.fromJson(
        await _api.postJson('/bikes/${Uri.encodeComponent(bikeId)}/transitions', {'event': event}),
      );
}
