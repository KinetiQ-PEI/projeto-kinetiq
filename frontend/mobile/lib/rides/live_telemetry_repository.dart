import 'dart:math';

/// One reading of the bike during a ride.
class RideTelemetry {
  const RideTelemetry({
    required this.speedKmh,
    required this.battery,
    required this.distanceKm,
    required this.at,
    required this.isSample,
  });

  final double speedKmh;
  final int battery;

  /// Distance ridden since the ride started.
  final double distanceKm;
  final DateTime at;

  /// True while the data comes from SampleLiveTelemetryRepository (the UI shows "Sample data").
  final bool isSample;
}

/// How fresh the live data is: live, out of date, or no connection.
enum LinkState { live, stale, offline }

/// Live readings of the bike being ridden. There is no rider endpoint for this yet
/// (telemetry goes to Kafka/InfluxDB only), so for now the app uses [SampleLiveTelemetryRepository].
abstract class LiveTelemetryRepository {
  Stream<RideTelemetry> watch(String bikeId, int startBattery);
}

/// Simulated ride, as in the mockup (app.js initRiderRide): every 1.5 s the speed moves by up to
/// ±2 km/h within 12..25 and the distance grows by speed × 1.5 s. The battery stays at [startBattery].
class SampleLiveTelemetryRepository implements LiveTelemetryRepository {
  SampleLiveTelemetryRepository({this.interval = const Duration(milliseconds: 1500), Random? random})
      : _random = random ?? Random();

  static const _stepSeconds = 1.5;

  final Duration interval;
  final Random _random;

  @override
  Stream<RideTelemetry> watch(String bikeId, int startBattery) async* {
    var speed = 18.0;
    var distance = 0.0;
    while (true) {
      await Future<void>.delayed(interval);
      speed = (speed + _random.nextDouble() * 4 - 2).clamp(12.0, 25.0);
      distance += speed * _stepSeconds / 3600;
      yield RideTelemetry(
        speedKmh: speed,
        battery: startBattery,
        distanceKm: distance,
        at: DateTime.now(),
        isSample: true,
      );
    }
  }
}
