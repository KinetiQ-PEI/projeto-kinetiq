import 'package:flutter_riverpod/misc.dart';
import 'package:kinetiq_rider/auth/auth_providers.dart';
import 'package:kinetiq_rider/data_providers.dart';
import 'package:kinetiq_rider/features/ride/pair_view.dart';

import 'fake_scanner.dart';
import 'fake_telemetry.dart';
import 'memory_store.dart';

/// Replaces what needs a real phone (secure storage, camera) and the timed sample telemetry in tests that pump the whole app.
List<Override> deviceFakes() => [
      secureStoreProvider.overrideWithValue(MemoryStore()),
      qrScannerProvider.overrideWithValue(FakeScanner().builder),
      liveTelemetryRepositoryProvider.overrideWithValue(FakeLiveTelemetry()),
    ];
