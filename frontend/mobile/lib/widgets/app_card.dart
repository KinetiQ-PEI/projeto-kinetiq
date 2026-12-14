import 'package:material_ui/material_ui.dart';

import '../theme/app_colors.dart';

/// White card with the light border and shadow of the mockups.
class AppCard extends StatelessWidget {
  const AppCard({super.key, required this.child, this.padding = const EdgeInsets.all(16)});

  final Widget child;
  final EdgeInsets padding;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return Container(
      padding: padding,
      decoration: BoxDecoration(
        color: c.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: c.border),
        boxShadow: const [BoxShadow(color: Color(0x0D101828), blurRadius: 2, offset: Offset(0, 1))],
      ),
      child: child,
    );
  }
}
