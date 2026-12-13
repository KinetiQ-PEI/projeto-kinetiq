import '../api/api_exception.dart';

/// Lifecycle state of a bike, as the fleet API names it (AVAILABLE, IN_USE, ...).
enum BikeState {
  available('AVAILABLE'),
  inUse('IN_USE'),
  inMaintenance('IN_MAINTENANCE'),
  retired('RETIRED');

  const BikeState(this.apiName);

  final String apiName;

  static BikeState fromApi(String name) => values.firstWhere(
        (s) => s.apiName == name,
        orElse: () => throw ApiException(ApiErrorKind.server, detail: 'Unknown bike state $name'),
      );
}

/// Answer of GET /bikes/{id}/state and POST /bikes/{id}/transitions.
class BikeStatus {
  const BikeStatus({required this.bikeId, required this.state, this.allowedEvents = const {}});

  factory BikeStatus.fromJson(Map<String, dynamic> json) {
    try {
      return BikeStatus(
        bikeId: json['bikeId'] as String,
        state: BikeState.fromApi(json['state'] as String),
        allowedEvents: {...(json['allowedEvents'] as List? ?? const []).cast<String>()},
      );
    } on TypeError {
      throw const ApiException(ApiErrorKind.server, detail: 'Unexpected bike state answer');
    }
  }

  final String bikeId;
  final BikeState state;

  /// Events the rider's role may ask for now (START_TRIP, END_TRIP).
  final Set<String> allowedEvents;
}

/// Range at Eco assist for a battery level (app.js riderRange).
int rangeKm(int battery) => (battery * 0.62).round();

/// Model, hub and battery shown when pairing. [battery] is null when it is not known.
class BikeDetails {
  const BikeDetails({required this.model, required this.hub, required this.battery, required this.isSample});

  final String model;
  final String hub;
  final int? battery;

  /// True while the data comes from SampleBikeDetailsRepository (the UI shows "Sample data").
  final bool isSample;
}
