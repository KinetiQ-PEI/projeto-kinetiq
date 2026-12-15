import 'package:material_ui/material_ui.dart';

/// Fully rounded shape on a soft background: state badges, chips, "Sample data".
class Pill extends StatelessWidget {
  const Pill({
    super.key,
    required this.color,
    required this.child,
    this.padding = const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
  });

  final Color color;
  final Widget child;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) => Container(
        padding: padding,
        decoration: BoxDecoration(color: color, borderRadius: BorderRadius.circular(9999)),
        child: child,
      );
}

/// A [Pill] with one bold word or two ("Available", "Assist · Eco", "Coming soon").
class TextPill extends StatelessWidget {
  const TextPill(this.text, {super.key, required this.background, required this.foreground});

  final String text;
  final Color background;
  final Color foreground;

  @override
  Widget build(BuildContext context) => Pill(
        color: background,
        child: Text(text, style: TextStyle(color: foreground, fontSize: 13, fontWeight: FontWeight.w700)),
      );
}
