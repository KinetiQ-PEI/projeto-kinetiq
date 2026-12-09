import 'package:material_ui/material_ui.dart';

import '../theme/app_colors.dart';

/// Marks values that come from sample data, not from the API (like the web DraftNotice), so
/// nobody takes them for real fleet data.
class SampleDataBadge extends StatelessWidget {
  const SampleDataBadge({super.key});

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return Semantics(
      label: 'Sample data: not from the KinetiQ API yet',
      excludeSemantics: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
        decoration: BoxDecoration(
          color: c.warningSoft,
          borderRadius: BorderRadius.circular(9999),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(Icons.science_outlined, size: 14, color: c.warning),
            const SizedBox(width: 4),
            Text('Sample data',
                style: TextStyle(color: c.warning, fontSize: 12, fontWeight: FontWeight.w700)),
          ],
        ),
      ),
    );
  }
}
