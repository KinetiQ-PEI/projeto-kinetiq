import 'dart:convert';

import '../storage/secure_store.dart';

/// The ride in progress: kept on the phone so it survives the app being closed.
class ActiveRide {
  const ActiveRide({required this.bikeId, required this.startedAt});

  final String bikeId;
  final DateTime startedAt;

  @override
  bool operator ==(Object other) =>
      other is ActiveRide && other.bikeId == bikeId && other.startedAt.isAtSameMomentAs(startedAt);

  @override
  int get hashCode => Object.hash(bikeId, startedAt.millisecondsSinceEpoch);
}

class ActiveRideStore {
  ActiveRideStore(this._store);

  static const _key = 'kq.active_ride';

  final SecureStore _store;

  /// The saved ride, or null when there is none (or the saved value can't be read).
  Future<ActiveRide?> load() async {
    final raw = await _store.read(_key);
    if (raw == null) return null;
    try {
      final json = jsonDecode(raw) as Map<String, dynamic>;
      return ActiveRide(
        bikeId: json['bikeId'] as String,
        startedAt: DateTime.parse(json['startedAt'] as String),
      );
    } on FormatException {
      return null;
    } on TypeError {
      return null;
    }
  }

  Future<void> save(ActiveRide ride) => _store.write(
        _key,
        jsonEncode({'bikeId': ride.bikeId, 'startedAt': ride.startedAt.toUtc().toIso8601String()}),
      );

  Future<void> clear() => _store.delete(_key);
}
