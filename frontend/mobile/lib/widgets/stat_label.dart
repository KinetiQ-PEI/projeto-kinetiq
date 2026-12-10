import 'package:material_ui/material_ui.dart';

import '../theme/app_colors.dart';

/// Small uppercase label over a big number ("SPEED", "BATTERY", "RANGE").
class StatLabel extends StatelessWidget {
  const StatLabel(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) => Text(
        text.toUpperCase(),
        style: Theme.of(context).textTheme.titleLarge?.copyWith(
              fontSize: 12,
              fontWeight: FontWeight.w600,
              letterSpacing: 0.7,
              color: AppColors.of(context).muted,
            ),
      );
}
