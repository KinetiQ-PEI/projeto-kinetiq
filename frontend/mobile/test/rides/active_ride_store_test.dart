import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/rides/active_ride_store.dart';

import '../support/memory_store.dart';

void main() {
  late MemoryStore storage;
  late ActiveRideStore store;

  setUp(() {
    storage = MemoryStore();
    store = ActiveRideStore(storage);
  });

  test('no ride saved → null', () async {
    expect(await store.load(), isNull);
  });

  test('a saved ride survives an app restart', () async {
    final ride = ActiveRide(bikeId: 'MB-2026-074', startedAt: DateTime.utc(2026, 12, 9, 10, 30));
    await store.save(ride);

    final restored = await ActiveRideStore(storage).load();

    expect(restored!.bikeId, 'MB-2026-074');
    expect(restored.startedAt, DateTime.utc(2026, 12, 9, 10, 30));
  });

  test('clear forgets the ride', () async {
    await store.save(ActiveRide(bikeId: 'MB-2026-074', startedAt: DateTime.utc(2026, 12, 9)));

    await store.clear();

    expect(await store.load(), isNull);
  });

  test('an unreadable saved value is treated as no ride', () async {
    await storage.write('kq.active_ride', 'not json');

    expect(await store.load(), isNull);
  });
}
