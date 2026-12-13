import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../api/api_exception.dart';
import '../../auth/auth_providers.dart';
import '../../bikes/bike_models.dart';
import '../../clock.dart';
import '../../data_providers.dart';
import '../../rides/active_ride_controller.dart';
import '../../rides/active_ride_store.dart';
import 'bike_code.dart';

/// Why a bike can't be paired (each has its own message in PairView).
enum PairError { notRecognised, inUse, inMaintenance, retired, unavailable, network, failed }

sealed class PairState {
  const PairState();
}

/// Camera (or the code form) is waiting for a code.
class PairScanning extends PairState {
  const PairScanning();
}

class PairLoading extends PairState {
  const PairLoading(this.code);

  final String code;
}

class PairFound extends PairState {
  const PairFound(this.status, this.details, {this.starting = false});

  final BikeStatus status;
  final BikeDetails? details;

  /// "Pair and start ride" was tapped and the backend hasn't answered yet.
  final bool starting;
}

class PairFailed extends PairState {
  const PairFailed(this.error, this.code);

  final PairError error;

  /// What was looked up (the bike code, or what was read when it isn't one).
  final String code;
}

/// Pairing flow of the Ride tab: code → bike state → start the trip.
class PairController extends Notifier<PairState> {
  @override
  PairState build() => const PairScanning();

  /// Looks up what the camera read or the rider typed. Ignored unless waiting for a code,
  /// so a camera that reads the same QR many times only looks it up once.
  Future<void> lookup(String raw) async {
    if (state is! PairScanning) return;
    final code = extractBikeCode(raw);
    if (code == null) {
      state = PairFailed(PairError.notRecognised, raw.trim().toUpperCase());
      return;
    }

    state = PairLoading(code);
    try {
      final status = await ref.read(bikeStatusRepositoryProvider).fetch(code);
      if (!ref.mounted) return;
      state = switch (status.state) {
        BikeState.available => PairFound(status, await _details(code)),
        BikeState.inUse => PairFailed(PairError.inUse, code),
        BikeState.inMaintenance => PairFailed(PairError.inMaintenance, code),
        BikeState.retired => PairFailed(PairError.retired, code),
      };
    } on ApiException catch (e) {
      if (!ref.mounted) return;
      state = _onError(e, code, start: false);
    } on Object {
      // Anything else (not an answer the app understands): never leave the card loading.
      if (!ref.mounted) return;
      state = PairFailed(PairError.failed, code);
    }
  }

  /// Starts the trip on the backend, then keeps the ride on the phone (the Ride tab switches to it).
  Future<void> startRide() async {
    final found = state;
    if (found is! PairFound || found.starting) return;
    final bikeId = found.status.bikeId;
    state = PairFound(found.status, found.details, starting: true);
    try {
      await ref.read(tripRepositoryProvider).start(bikeId);
      await ref.read(activeRideProvider.notifier).start(ActiveRide(bikeId: bikeId, startedAt: ref.read(clockProvider)().toUtc()));
      if (ref.mounted) state = const PairScanning();
    } on ApiException catch (e) {
      if (!ref.mounted) return;
      state = _onError(e, bikeId, start: true);
    } on Object {
      if (!ref.mounted) return;
      state = PairFailed(PairError.failed, bikeId);
    }
  }

  void scanAgain() => state = const PairScanning();

  Future<BikeDetails?> _details(String code) async {
    try {
      return await ref.read(bikeDetailsRepositoryProvider).fetch(code);
    } on Exception {
      return null; // the card shows "—" instead of battery and range
    }
  }

  PairState _onError(ApiException e, String code, {required bool start}) {
    if (e.kind == ApiErrorKind.unauthorized) {
      // The session can't be refreshed any more: back to the sign-in screen.
      ref.read(sessionProvider.notifier).expired();
      return const PairScanning();
    }
    final error = switch (e.kind) {
      ApiErrorKind.notFound => PairError.notRecognised,
      ApiErrorKind.network => PairError.network,
      ApiErrorKind.conflict || ApiErrorKind.forbidden when start => PairError.unavailable,
      _ => PairError.failed,
    };
    return PairFailed(error, code);
  }
}

final pairControllerProvider = NotifierProvider.autoDispose<PairController, PairState>(PairController.new);
