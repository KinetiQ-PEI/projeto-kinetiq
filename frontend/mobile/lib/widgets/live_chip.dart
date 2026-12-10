import 'package:material_ui/material_ui.dart';

import '../rides/live_telemetry_repository.dart';
import '../theme/app_colors.dart';

/// Header chip during a ride: Live, out of date or offline (rider-ride.html, data-live-chip).
class LiveChip extends StatelessWidget {
  const LiveChip(this.link, {super.key});

  final LinkState link;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final (bg, fg, label) = switch (link) {
      LinkState.live => (c.successSoft, c.success, 'Live'),
      LinkState.stale => (c.warningSoft, c.warning, '⚠ Out of date'),
      LinkState.offline => (c.dangerSoft, c.danger, '✕ Offline'),
    };
    return Semantics(
      liveRegion: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
        decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(9999)),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (link == LinkState.live) ...[
              Container(
                width: 8,
                height: 8,
                decoration: BoxDecoration(color: c.successBar, shape: BoxShape.circle),
              ),
              const SizedBox(width: 6),
            ],
            Text(label, style: TextStyle(color: fg, fontWeight: FontWeight.w600, fontSize: 13)),
          ],
        ),
      ),
    );
  }
}
