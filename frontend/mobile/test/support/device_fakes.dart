import 'package:flutter_riverpod/misc.dart';
import 'package:kinetiq_rider/auth/auth_providers.dart';
import 'package:kinetiq_rider/features/ride/pair_view.dart';

import 'fake_scanner.dart';
import 'memory_store.dart';

/// Replaces what needs a real phone (secure storage, camera) in tests that pump the whole app.
List<Override> deviceFakes() => [
      secureStoreProvider.overrideWithValue(MemoryStore()),
      qrScannerProvider.overrideWithValue(FakeScanner().builder),
    ];
