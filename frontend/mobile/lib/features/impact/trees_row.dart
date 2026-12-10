import 'package:material_ui/material_ui.dart';

import '../../theme/app_colors.dart';

enum TreeFill { full, part, none }

/// Six trees: one full tree per whole tree saved, a faded one for the fraction, the rest outlined
/// (app.js initRiderImpact).
class TreesRow extends StatelessWidget {
  const TreesRow({super.key, required this.trees});

  static const count = 6;

  final double trees;

  static TreeFill fillAt(int index, double trees) =>
      index + 1 <= trees ? TreeFill.full : (index < trees ? TreeFill.part : TreeFill.none);

  @override
  Widget build(BuildContext context) => Semantics(
    label: 'About ${_trim(trees)} trees',
    excludeSemantics: true,
    child: Row(
      children: [
        for (var i = 0; i < count; i++) ...[if (i > 0) const SizedBox(width: 6), TreeIcon(fill: fillAt(i, trees))],
      ],
    ),
  );

  static String _trim(double v) => v == v.roundToDouble() ? v.toInt().toString() : v.toString();
}

class TreeIcon extends StatelessWidget {
  const TreeIcon({super.key, required this.fill, this.size = 40});

  final TreeFill fill;
  final double size;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return SizedBox.square(
      dimension: size,
      child: CustomPaint(
        painter: _TreePainter(fill: fill, green: c.success, outline: c.faint),
      ),
    );
  }
}

/// The mockup's 24×24 tree: crown "M12 2 5 12h4l-3 5h12l-3-5h4Z" and trunk "M12 17v5".
class _TreePainter extends CustomPainter {
  const _TreePainter({required this.fill, required this.green, required this.outline});

  final TreeFill fill;
  final Color green;
  final Color outline;

  @override
  void paint(Canvas canvas, Size size) {
    canvas.scale(size.width / 24);
    final crown = Path()
      ..moveTo(12, 2)
      ..lineTo(5, 12)
      ..lineTo(9, 12)
      ..lineTo(6, 17)
      ..lineTo(18, 17)
      ..lineTo(15, 12)
      ..lineTo(19, 12)
      ..close();
    if (fill == TreeFill.none) {
      canvas.drawPath(
        crown,
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeWidth = 1.5
          ..strokeJoin = StrokeJoin.round
          ..color = outline,
      );
    } else {
      canvas.drawPath(crown, Paint()..color = fill == TreeFill.full ? green : green.withValues(alpha: 0.35));
    }
    canvas.drawLine(
      const Offset(12, 17),
      const Offset(12, 22),
      Paint()
        ..strokeWidth = 2
        ..strokeCap = StrokeCap.round
        ..color = fill == TreeFill.none ? outline : green,
    );
  }

  @override
  bool shouldRepaint(_TreePainter old) => old.fill != fill || old.green != green || old.outline != outline;
}
