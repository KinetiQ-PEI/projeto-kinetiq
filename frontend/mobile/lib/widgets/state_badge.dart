import 'package:material_ui/material_ui.dart';

import '../bikes/bike_models.dart';
import '../theme/app_colors.dart';

/// Bike state pill (RIDER_BADGE in the mockups' app.js).
class StateBadge extends StatelessWidget {
  const StateBadge(this.state, {super.key});

  final BikeState state;

  static String label(BikeState state) => switch (state) {
        BikeState.available => 'Available',
        BikeState.inUse => 'In use',
        BikeState.inMaintenance => 'In maintenance',
        BikeState.retired => 'Retired',
      };

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final (bg, fg) = switch (state) {
      BikeState.available => (c.successSoft, c.success),
      BikeState.inUse => (c.primarySoft, c.primary),
      BikeState.inMaintenance => (c.warningSoft, c.warning),
      BikeState.retired => (c.neutralSoft, c.neutral),
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(999)),
      child: Text(label(state), style: TextStyle(color: fg, fontSize: 13, fontWeight: FontWeight.w700)),
    );
  }
}
