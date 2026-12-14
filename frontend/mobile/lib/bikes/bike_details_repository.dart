import 'bike_models.dart';

/// Model, hub and battery of a bike. The fleet API doesn't give these to riders yet
/// (GET /bikes/{id} is staff-only), so for now the app uses [SampleBikeDetailsRepository].
abstract class BikeDetailsRepository {
  /// Null when there are no details for the bike.
  Future<BikeDetails?> fetch(String bikeId);
}

/// The bikes of the mockups (RIDER_BIKES in docs/mockups/mobile-app/app.js), marked as sample data.
class SampleBikeDetailsRepository implements BikeDetailsRepository {
  static const _bikes = {
    'MB-2026-074': ('City rev. C', 'Library Hub', 92),
    'MB-2026-017': ('City rev. C', 'Station Hub', 12),
    'MB-2026-023': ('City rev. C', 'North Campus', null),
    'MB-2026-088': ('City rev. C', 'North Campus', null),
    'MB-2026-061': ('City rev. B', 'Sports Hall', null),
    'MB-2026-055': ('Cargo rev. A', 'Station Hub', null),
    'MB-2026-004': ('City rev. A', '—', null),
  };

  /// Any other bike (e.g. the simulator's MB-2026-001) looks like the mockup's default bike.
  static const _default = ('City rev. C', 'Library Hub', 92);

  @override
  Future<BikeDetails?> fetch(String bikeId) async {
    final (model, hub, battery) = _bikes[bikeId] ?? _default;
    return BikeDetails(model: model, hub: hub, battery: battery, isSample: true);
  }
}
