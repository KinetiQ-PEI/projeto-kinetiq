import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../api/api_exception.dart';
import '../../auth/auth_providers.dart';
import '../../bikes/bike_models.dart';
import '../../clock.dart';
import '../../data_providers.dart';
import '../../rides/active_ride_controller.dart';
import '../../rides/active_ride_store.dart';
import '../../rides/live_telemetry_repository.dart';

/// CO₂ a car would have emitted per km (app.js, rider-impact.html).
const co2KgPerKm = 0.12;

/// What the live ride screen shows.
class RideViewState {
  const RideViewState({
    required this.ride,
    required this.now,
    this.details,
    this.last,
    this.lastUpdate,
    this.link = LinkState.live,
  });

  final ActiveRide ride;

  /// Updated every second, so the elapsed time and the data age move on screen.
  final DateTime now;
  final BikeDetails? details;

  /// Last telemetry reading, null until the first one arrives.
  final RideTelemetry? last;

  /// When [last] arrived (or when listening started, before the first reading).
  final DateTime? lastUpdate;
  final LinkState link;

  Duration get elapsed {
    final d = now.difference(ride.startedAt);
    return d.isNegative ? Duration.zero : d;
  }

  double get distanceKm => last?.distanceKm ?? 0;

  /// Seconds since the last reading (for the "out of date" banner).
  int get dataAgeSeconds => lastUpdate == null ? 0 : now.difference(lastUpdate!).inSeconds;

  RideViewState copyWith({
    DateTime? now,
    BikeDetails? details,
    RideTelemetry? last,
    DateTime? lastUpdate,
    LinkState? link,
  }) =>
      RideViewState(
        ride: ride,
        now: now ?? this.now,
        details: details ?? this.details,
        last: last ?? this.last,
        lastUpdate: lastUpdate ?? this.lastUpdate,
        link: link ?? this.link,
      );
}

/// Shown on the Ride tab after a ride ends, until the rider moves on.
class RideSummary {
  const RideSummary({
    required this.bikeId,
    required this.hub,
    required this.distanceKm,
    required this.time,
    required this.toMaintenance,
    required this.reportedProblem,
    required this.isSample,
    this.reportNotSent = false,
  });

  final String bikeId;
  final String? hub;
  final double distanceKm;
  final Duration time;

  /// The bike went to IN_MAINTENANCE (problem reported, or a ticket opened during the ride).
  final bool toMaintenance;
  final bool reportedProblem;

  /// The rider tried to report a problem, but the ride had already ended (409), so nothing was sent.
  final bool reportNotSent;

  /// Distance or hub came from sample data.
  final bool isSample;

  double get avgKmh => time.inSeconds == 0 ? 0 : distanceKm / (time.inSeconds / 3600);
  double get co2Kg => distanceKm * co2KgPerKm;
}

/// The ride in progress: live telemetry, link freshness, and ending it.
class RideController extends Notifier<RideViewState> {
  RideController(this.ride);

  final ActiveRide ride;

  /// No reading for this long → "Out of date" (RNF04).
  static const staleAfter = Duration(seconds: 10);

  StreamSubscription<RideTelemetry>? _readings;
  Timer? _ticker;

  /// The telemetry source reported an error and no reading has arrived since.
  var _offline = false;

  DateTime _now() => ref.read(clockProvider)();

  @override
  RideViewState build() {
    _ticker = Timer.periodic(const Duration(seconds: 1), (_) => _tick());
    ref.onDispose(() {
      _ticker?.cancel();
      _readings?.cancel();
    });
    _listen();
    return RideViewState(ride: ride, now: _now());
  }

  Future<void> _listen() async {
    BikeDetails? details;
    try {
      details = await ref.read(bikeDetailsRepositoryProvider).fetch(ride.bikeId);
    } on Exception {
      details = null;
    }
    if (!ref.mounted) return;
    state = state.copyWith(details: details, lastUpdate: _now());
    _readings = ref
        .read(liveTelemetryRepositoryProvider)
        .watch(ride.bikeId, details?.battery ?? 100)
        .listen((reading) {
      _offline = false;
      final now = _now();
      state = state.copyWith(last: reading, lastUpdate: now, now: now, link: LinkState.live);
    }, onError: (Object _) {
      _offline = true;
      state = state.copyWith(link: LinkState.offline);
    });
  }

  void _tick() {
    final now = _now();
    final since = state.lastUpdate;
    final link = _offline
        ? LinkState.offline
        : since != null && now.difference(since) >= staleAfter
            ? LinkState.stale
            : LinkState.live;
    state = state.copyWith(now: now, link: link);
  }

  /// END_TRIP. Throws ApiException if the ride could not be ended (the ride is kept).
  Future<void> endRide() async {
    final after = await _finishOnBackend(() async => (await ref.read(tripRepositoryProvider).end(ride.bikeId)).state);
    await _finish(toMaintenance: after == BikeState.inMaintenance, reported: false);
  }

  /// POST /breakdown: ticket + end of the trip + maintenance. Throws ApiException like [endRide].
  Future<void> reportProblem(String? reason) async {
    var sent = false;
    final after = await _finishOnBackend(() async {
      await ref.read(tripRepositoryProvider).reportBreakdown(ride.bikeId, reason);
      sent = true;
      return BikeState.inMaintenance;
    });
    await _finish(toMaintenance: after == BikeState.inMaintenance, reported: sent, reportNotSent: !sent);
  }

  /// Runs [call]; a 409 because the trip was already ended elsewhere (bike no longer in use) counts
  /// as ended. Returns the state the bike was left in.
  Future<BikeState> _finishOnBackend(Future<BikeState> Function() call) async {
    try {
      return await call();
    } on ApiException catch (e) {
      if (e.kind == ApiErrorKind.unauthorized) {
        ref.read(sessionProvider.notifier).expired();
        rethrow;
      }
      if (e.kind != ApiErrorKind.conflict) rethrow;
      final current = await ref.read(bikeStatusRepositoryProvider).fetch(ride.bikeId);
      if (current.state == BikeState.inUse) rethrow;
      return current.state;
    }
  }

  Future<void> _finish({required bool toMaintenance, required bool reported, bool reportNotSent = false}) async {
    final s = state;
    ref.read(rideSummaryProvider.notifier).show(RideSummary(
          bikeId: ride.bikeId,
          hub: s.details?.hub,
          distanceKm: s.distanceKm,
          time: _now().difference(ride.startedAt),
          toMaintenance: toMaintenance,
          reportedProblem: reported,
          reportNotSent: reportNotSent,
          isSample: (s.last?.isSample ?? true) || (s.details?.isSample ?? false),
        ));
    await ref.read(activeRideProvider.notifier).clear();
  }
}

final rideControllerProvider =
    NotifierProvider.autoDispose.family<RideController, RideViewState, ActiveRide>(RideController.new);

/// The summary of the ride that just ended, or null. Gone once the rider is signed out, so the next
/// rider on this phone doesn't see it.
class RideSummaryController extends Notifier<RideSummary?> {
  @override
  RideSummary? build() {
    ref.listen(sessionProvider, (_, session) {
      if (session.hasValue && session.value == null) state = null;
    });
    return null;
  }

  void show(RideSummary summary) => state = summary;

  void dismiss() => state = null;
}

final rideSummaryProvider = NotifierProvider<RideSummaryController, RideSummary?>(RideSummaryController.new);
