import '../api/api_client.dart';
import 'bike_models.dart';

/// Current lifecycle state of a bike.
abstract class BikeStatusRepository {
  /// Throws ApiException (notFound for an unknown bike, network when unreachable).
  Future<BikeStatus> fetch(String bikeId);
}

/// GET /bikes/{id}/state on the fleet API.
class HttpBikeStatusRepository implements BikeStatusRepository {
  HttpBikeStatusRepository(this._api);

  final ApiClient _api;

  @override
  Future<BikeStatus> fetch(String bikeId) async =>
      BikeStatus.fromJson(await _api.getJson('/bikes/${Uri.encodeComponent(bikeId)}/state'));
}
