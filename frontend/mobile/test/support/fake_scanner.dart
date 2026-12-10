import 'package:kinetiq_rider/features/ride/pair_view.dart';
import 'package:material_ui/material_ui.dart';

/// Stands in for the camera: tapping "Fake scan" "reads" [FakeScanner.next].
class FakeScanner {
  String next = 'MB-2026-074';

  QrScannerBuilder get builder => _build;

  Widget _build(BuildContext context, ValueChanged<String> onCode) => Center(
        child: TextButton(onPressed: () => onCode(next), child: const Text('Fake scan')),
      );
}
