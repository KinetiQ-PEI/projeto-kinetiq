import 'package:material_ui/material_ui.dart';

import '../theme/app_colors.dart';

/// Small blue eyebrow ("RIDE") and big title ("Pair a bike"), as at the top of each mockup screen.
class PageHeading extends StatelessWidget {
  const PageHeading({super.key, required this.eyebrow, required this.title, this.trailing});

  final String eyebrow;
  final String title;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final text = Theme.of(context).textTheme;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.end,
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(eyebrow.toUpperCase(),
                  style: TextStyle(
                      color: c.primary, fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 1.2)),
              const SizedBox(height: 4),
              Text(title,
                  style: text.headlineMedium
                      ?.copyWith(fontWeight: FontWeight.w700, fontSize: 30, height: 1.15, color: c.ink)),
            ],
          ),
        ),
        ?trailing,
      ],
    );
  }
}
