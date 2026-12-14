import 'dart:math';

import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/rides/live_telemetry_repository.dart';

void main() {
  test('speed stays between 12 and 25 km/h and the distance keeps growing', () async {
    final repo = SampleLiveTelemetryRepository(interval: const Duration(milliseconds: 1), random: Random(7));

    final readings = await repo.watch('MB-2026-074', 87).take(200).toList();

    for (final r in readings) {
      expect(r.speedKmh, inInclusiveRange(12, 25));
      expect(r.battery, 87);
      expect(r.isSample, isTrue);
    }
    for (var i = 1; i < readings.length; i++) {
      expect(readings[i].distanceKm, greaterThan(readings[i - 1].distanceKm));
    }
  });

  test('distance uses the speed over each 1.5 s step, as in the mockup', () async {
    final repo = SampleLiveTelemetryRepository(interval: const Duration(milliseconds: 1), random: Random(1));

    final readings = await repo.watch('MB-2026-074', 92).take(2).toList();

    expect(readings[0].distanceKm, closeTo(readings[0].speedKmh * 1.5 / 3600, 1e-9));
    expect(readings[1].distanceKm,
        closeTo(readings[0].distanceKm + readings[1].speedKmh * 1.5 / 3600, 1e-9));
  });
}
