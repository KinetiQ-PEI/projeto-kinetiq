import 'dart:async';

import 'package:kinetiq_rider/rides/live_telemetry_repository.dart';

/// Live telemetry the test pushes by hand with [emit].
class FakeLiveTelemetry implements LiveTelemetryRepository {
  final _readings = StreamController<RideTelemetry>.broadcast();
  int? startBattery;

  @override
  Stream<RideTelemetry> watch(String bikeId, int startBattery) {
    this.startBattery = startBattery;
    return _readings.stream;
  }

  void emit({double speed = 18, int battery = 87, double distance = 2.6}) => _readings.add(RideTelemetry(
        speedKmh: speed,
        battery: battery,
        distanceKm: distance,
        at: DateTime.utc(2026),
        isSample: true,
      ));
}
