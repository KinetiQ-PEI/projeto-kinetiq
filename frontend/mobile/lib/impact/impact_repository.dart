import 'impact_models.dart';

/// The rider's CO₂ savings and recent trips. The backend records trips (table trips, with
/// co2_saved_g) but has no rider endpoint to read them yet, so for now the app uses
/// [SampleImpactRepository].
abstract class ImpactRepository {
  Future<ImpactSummary> summary(ImpactPeriod period);

  /// Most recent first.
  Future<List<TripItem>> recentTrips();
}

/// The numbers of the mockups (RIDER_PERIODS in app.js and the trips of rider-impact.html),
/// marked as sample data. Trip dates are placed relative to [now] (today and yesterday).
class SampleImpactRepository implements ImpactRepository {
  SampleImpactRepository(this._now);

  final DateTime Function() _now;

  static const _periods = {
    ImpactPeriod.month: ImpactSummary(
      co2Kg: 14.2,
      label: 'saved this month',
      delta: '▲ 3.1 kg vs. October',
      trees: 0.7,
      distanceKm: 118,
      trips: 23,
      isSample: true,
    ),
    ImpactPeriod.year: ImpactSummary(
      co2Kg: 86.4,
      label: 'saved in 2026',
      delta: '▲ 18.0 kg vs. 2025',
      trees: 4.1,
      distanceKm: 720,
      trips: 141,
      isSample: true,
    ),
    ImpactPeriod.allTime: ImpactSummary(
      co2Kg: 112.8,
      label: 'saved since you joined',
      delta: 'Riding with KinetiQ since March 2025',
      trees: 5.4,
      distanceKm: 940,
      trips: 186,
      isSample: true,
    ),
  };

  @override
  Future<ImpactSummary> summary(ImpactPeriod period) async => _periods[period]!;

  @override
  Future<List<TripItem>> recentTrips() async {
    final now = _now();
    final today = DateTime(now.year, now.month, now.day);
    final yesterday = today.subtract(const Duration(days: 1));
    DateTime at(DateTime day, int h, int m) => DateTime(day.year, day.month, day.day, h, m);
    return [
      TripItem(from: 'Library Hub', to: 'Engineering', endedAt: at(today, 9, 28), distanceKm: 2.6, co2Kg: 0.3),
      TripItem(from: 'Station Hub', to: 'Library Hub', endedAt: at(yesterday, 18, 5), distanceKm: 4.8, co2Kg: 0.6),
      TripItem(from: 'Engineering', to: 'Station Hub', endedAt: at(yesterday, 8, 41), distanceKm: 4.7, co2Kg: 0.6),
    ];
  }
}
