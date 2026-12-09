import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../features/impact/impact_screen.dart';
import '../features/ride/ride_screen.dart';
import '../features/trips/trips_screen.dart';
import 'app_shell.dart';

/// The three tabs keep their own state (StatefulShellRoute.indexedStack).
GoRouter buildRouter() {
  return GoRouter(
    initialLocation: '/ride',
    routes: [
      StatefulShellRoute.indexedStack(
        builder: (context, state, shell) => AppShell(
          currentIndex: shell.currentIndex,
          onTabSelected: (i) => shell.goBranch(i, initialLocation: i == shell.currentIndex),
          child: shell,
        ),
        branches: [
          StatefulShellBranch(routes: [GoRoute(path: '/ride', builder: (_, _) => const RideScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/trips', builder: (_, _) => const TripsScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/impact', builder: (_, _) => const ImpactScreen())]),
        ],
      ),
    ],
  );
}

final routerProvider = Provider<GoRouter>((ref) => buildRouter());
