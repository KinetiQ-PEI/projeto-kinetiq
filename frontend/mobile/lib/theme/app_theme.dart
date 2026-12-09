import 'package:google_fonts/google_fonts.dart';
import 'package:material_ui/material_ui.dart';

import 'app_colors.dart';

/// Font of headings, big numbers and buttons in the mockups.
const headingFont = 'Space Grotesk';

/// Theme of the app. [useGoogleFonts] is false in tests, which have no network to fetch fonts.
ThemeData buildTheme(Brightness brightness, {bool useGoogleFonts = true}) {
  final colors = brightness == Brightness.dark ? AppColors.dark : AppColors.light;
  final scheme = ColorScheme.fromSeed(
    seedColor: AppColors.light.primary,
    brightness: brightness,
    primary: colors.primary,
    surface: colors.surface,
    error: colors.danger,
  );

  final base = ThemeData(brightness: brightness, colorScheme: scheme, useMaterial3: true);
  var text = base.textTheme.apply(bodyColor: colors.ink, displayColor: colors.ink);
  if (useGoogleFonts) {
    text = GoogleFonts.interTextTheme(text);
    text = text.copyWith(
      displayLarge: GoogleFonts.spaceGrotesk(textStyle: text.displayLarge),
      displayMedium: GoogleFonts.spaceGrotesk(textStyle: text.displayMedium),
      displaySmall: GoogleFonts.spaceGrotesk(textStyle: text.displaySmall),
      headlineLarge: GoogleFonts.spaceGrotesk(textStyle: text.headlineLarge),
      headlineMedium: GoogleFonts.spaceGrotesk(textStyle: text.headlineMedium),
      headlineSmall: GoogleFonts.spaceGrotesk(textStyle: text.headlineSmall),
      titleLarge: GoogleFonts.spaceGrotesk(textStyle: text.titleLarge),
      titleMedium: GoogleFonts.spaceGrotesk(textStyle: text.titleMedium),
      labelLarge: GoogleFonts.spaceGrotesk(textStyle: text.labelLarge),
    );
  }

  final pill = RoundedRectangleBorder(borderRadius: BorderRadius.circular(9999));
  final buttonText = text.labelLarge?.copyWith(fontSize: 16, fontWeight: FontWeight.w700);

  return base.copyWith(
    scaffoldBackgroundColor: colors.background,
    textTheme: text,
    extensions: [colors],
    dividerColor: colors.border,
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        backgroundColor: colors.primary,
        foregroundColor: brightness == Brightness.dark ? colors.background : Colors.white,
        minimumSize: const Size.fromHeight(52),
        shape: pill,
        textStyle: buttonText,
      ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        foregroundColor: colors.ink,
        backgroundColor: colors.surface,
        minimumSize: const Size.fromHeight(52),
        side: BorderSide(color: colors.borderStrong),
        shape: pill,
        textStyle: buttonText,
      ),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: colors.surface,
      border: OutlineInputBorder(
        borderRadius: BorderRadius.circular(12),
        borderSide: BorderSide(color: colors.borderStrong),
      ),
      enabledBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(12),
        borderSide: BorderSide(color: colors.borderStrong),
      ),
    ),
    snackBarTheme: SnackBarThemeData(
      behavior: SnackBarBehavior.floating,
      backgroundColor: colors.inverse,
      contentTextStyle: TextStyle(color: colors.onInverse, fontWeight: FontWeight.w600),
      shape: pill,
    ),
  );
}
