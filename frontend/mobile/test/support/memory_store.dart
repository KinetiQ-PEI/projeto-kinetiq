import 'package:kinetiq_rider/storage/secure_store.dart';

/// SecureStore in memory, for tests.
class MemoryStore implements SecureStore {
  final Map<String, String> _values = {};

  bool get isEmpty => _values.isEmpty;

  @override
  Future<String?> read(String key) async => _values[key];

  @override
  Future<void> write(String key, String value) async => _values[key] = value;

  @override
  Future<void> delete(String key) async => _values.remove(key);
}
