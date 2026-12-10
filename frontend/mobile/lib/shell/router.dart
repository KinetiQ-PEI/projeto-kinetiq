import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../auth/auth_providers.dart';
import '../features/impact/impact_screen.dart';
import '../features/login/login_screen.dart';
import '../features/ride/ride_controller.dart';
import '../features/ride/ride_screen.dart';
import '../features/trips/trips_screen.dart';
import '../rides/active_ride_controller.dart';
import '../widgets/live_chip.dart';
import 'account_sheet.dart';
import 'app_shell.dart';

/// The three tabs keep their own state (StatefulShellRoute.indexedStack). [redirect] and
/// [refreshListenable] are the sign-in guard (see [routerProvider]).
GoRouter buildRouter({GoRouterRedirect? redirect, Listenable? refreshListenable}) {
  return GoRouter(
    initialLocation: '/ride',
    redirect: redirect,
    refreshListenable: refreshListenable,
    routes: [
      GoRoute(path: '/loading', builder: (_, _) => const _LoadingScreen()),
      GoRoute(path: '/login', builder: (_, _) => const LoginScreen()),
      StatefulShellRoute.indexedStack(
        builder: (context, state, shell) => _SignedInShell(shell: shell),
        branches: [
          StatefulShellBranch(routes: [GoRoute(path: '/ride', builder: (_, _) => const RideScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/trips', builder: (_, _) => const TripsScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/impact', builder: (_, _) => const ImpactScreen())]),
        ],
      ),
    ],
  );
}

/// Signed out → /login; session still being restored → /loading; signed in → the tabs.
final routerProvider = Provider<GoRouter>((ref) {
  final refresh = ValueNotifier(0);
  ref.listen(sessionProvider, (_, _) => refresh.value++);
  final router = buildRouter(
    refreshListenable: refresh,
    redirect: (context, state) {
      final session = ref.read(sessionProvider);
      final at = state.matchedLocation;
      if (session.isLoading && !session.hasValue) return at == '/loading' ? null : '/loading';
      final signedIn = session.value != null;
      if (!signedIn) return at == '/login' ? null : '/login';
      if (at == '/login' || at == '/loading') return '/ride';
      return null;
    },
  );
  ref.onDispose(() {
    router.dispose();
    refresh.dispose();
  });
  return router;
});

class _SignedInShell extends ConsumerWidget {
  const _SignedInShell({required this.shell});

  final StatefulNavigationShell shell;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider).value;
    final ride = ref.watch(activeRideProvider).value;
    final link = ride == null ? null : ref.watch(rideControllerProvider(ride).select((s) => s.link));
    return AppShell(
      headerTrailing: link == null ? null : LiveChip(link),
      currentIndex: shell.currentIndex,
      onTabSelected: (i) => shell.goBranch(i, initialLocation: i == shell.currentIndex),
      initials: session?.initials ?? '',
      onAvatarTap: session == null
          ? null
          : () => showAccountSheet(context, session,
              rideInProgress: ride != null, onSignOut: () => ref.read(sessionProvider.notifier).logout()),
      child: shell,
    );
  }
}

class _LoadingScreen extends StatelessWidget {
  const _LoadingScreen();

  @override
  Widget build(BuildContext context) =>
      const Scaffold(body: Center(child: CircularProgressIndicator()));
}
