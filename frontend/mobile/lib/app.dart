import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'shell/router.dart';
import 'theme/app_theme.dart';

class KinetiqRiderApp extends ConsumerWidget {
  const KinetiqRiderApp({super.key, this.useGoogleFonts = true});

  /// False in tests, which cannot download fonts.
  final bool useGoogleFonts;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return MaterialApp.router(
      title: 'KinetiQ Rider',
      debugShowCheckedModeBanner: false,
      theme: buildTheme(Brightness.light, useGoogleFonts: useGoogleFonts),
      darkTheme: buildTheme(Brightness.dark, useGoogleFonts: useGoogleFonts),
      routerConfig: ref.watch(routerProvider),
    );
  }
}
