import 'package:material_ui/material_ui.dart';

/// Colours of the rider mockups (docs/mockups/mobile-app). The dark values come from the dark
/// section of the mockups' app.css, which maps each light colour to a dark one.
@immutable
class AppColors extends ThemeExtension<AppColors> {
  const AppColors({
    required this.ink,
    required this.text2,
    required this.muted,
    required this.faint,
    required this.border,
    required this.borderStrong,
    required this.primary,
    required this.primarySoft,
    required this.primaryBorder,
    required this.background,
    required this.surface,
    required this.track,
    required this.success,
    required this.successSoft,
    required this.successBar,
    required this.warning,
    required this.warningSoft,
    required this.danger,
    required this.dangerSoft,
    required this.neutral,
    required this.neutralSoft,
    required this.inverse,
    required this.onInverse,
  });

  /// Main text and the dark filled buttons/pills.
  final Color ink;
  final Color text2;
  final Color muted;

  /// Empty tree outlines and other very light strokes.
  final Color faint;
  final Color border;
  final Color borderStrong;
  final Color primary;
  final Color primarySoft;
  final Color primaryBorder;
  final Color background;
  final Color surface;

  /// Empty part of bars and neutral chips.
  final Color track;
  final Color success;
  final Color successSoft;
  final Color successBar;
  final Color warning;
  final Color warningSoft;
  final Color danger;
  final Color dangerSoft;
  final Color neutral;
  final Color neutralSoft;

  /// Selected pill background (#101828 in light) and its text.
  final Color inverse;
  final Color onInverse;

  static const light = AppColors(
    ink: Color(0xFF101828),
    text2: Color(0xFF344054),
    muted: Color(0xFF667085),
    faint: Color(0xFF98A2B3),
    border: Color(0xFFE4E7EC),
    borderStrong: Color(0xFFD0D5DD),
    primary: Color(0xFF2563EB),
    primarySoft: Color(0xFFEFF4FF),
    primaryBorder: Color(0xFFC7D7FE),
    background: Color(0xFFF4F6F9),
    surface: Color(0xFFFFFFFF),
    track: Color(0xFFE4E7EC),
    success: Color(0xFF15803D),
    successSoft: Color(0xFFF0FDF4),
    successBar: Color(0xFF22A05A),
    warning: Color(0xFFB45309),
    warningSoft: Color(0xFFFFFBEB),
    danger: Color(0xFFB42318),
    dangerSoft: Color(0xFFFEF3F2),
    neutral: Color(0xFF475467),
    neutralSoft: Color(0xFFF0F3F8),
    inverse: Color(0xFF101828),
    onInverse: Color(0xFFFFFFFF),
  );

  static const dark = AppColors(
    ink: Color(0xFFE6EAF0),
    text2: Color(0xFFC5CCD7),
    muted: Color(0xFF9AA4B4),
    faint: Color(0xFF5B6577),
    border: Color(0xFF2A3241),
    borderStrong: Color(0xFF3A4354),
    primary: Color(0xFF7EA6FF),
    primarySoft: Color(0xFF172A4F),
    primaryBorder: Color(0xFF2F4A80),
    background: Color(0xFF0D1117),
    surface: Color(0xFF161B26),
    track: Color(0xFF2A3241),
    success: Color(0xFF4ADE80),
    successSoft: Color(0xFF0E2E1D),
    successBar: Color(0xFF4ADE80),
    warning: Color(0xFFFBBF24),
    warningSoft: Color(0xFF33260E),
    danger: Color(0xFFF87171),
    dangerSoft: Color(0xFF3B1816),
    neutral: Color(0xFFAEB6C3),
    neutralSoft: Color(0xFF1F2633),
    inverse: Color(0xFFE6EAF0),
    onInverse: Color(0xFF0D1117),
  );

  static AppColors of(BuildContext context) => Theme.of(context).extension<AppColors>()!;

  @override
  AppColors copyWith() => this;

  @override
  AppColors lerp(ThemeExtension<AppColors>? other, double t) => t < 0.5 ? this : (other as AppColors? ?? this);
}
