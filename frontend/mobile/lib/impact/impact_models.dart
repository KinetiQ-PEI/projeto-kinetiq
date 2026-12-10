/// Period of the My impact screen.
enum ImpactPeriod {
  month('This month'),
  year('This year'),
  allTime('All time');

  const ImpactPeriod(this.label);

  final String label;
}

/// CO₂ saved by the rider in a period (rider-impact.html).
class ImpactSummary {
  const ImpactSummary({
    required this.co2Kg,
    required this.label,
    required this.delta,
    required this.trees,
    required this.distanceKm,
    required this.trips,
    required this.isSample,
  });

  final double co2Kg;

  /// Ends the sentence "of CO₂ …", e.g. "saved this month".
  final String label;

  /// Comparison line, e.g. "▲ 3.1 kg vs. October" (an increase starts with ▲).
  final String delta;

  /// Trees that absorb as much CO₂ in a year (about 21 kg each).
  final double trees;
  final int distanceKm;
  final int trips;
  final bool isSample;

  bool get deltaIsIncrease => delta.startsWith('▲');
}

/// A finished trip, for the recent trips list.
class TripItem {
  const TripItem({
    required this.from,
    required this.to,
    required this.endedAt,
    required this.distanceKm,
    required this.co2Kg,
  });

  final String from;
  final String to;
  final DateTime endedAt;
  final double distanceKm;
  final double co2Kg;
}
