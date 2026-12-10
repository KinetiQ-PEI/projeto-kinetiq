import 'package:material_ui/material_ui.dart';

import '../auth/session.dart';
import '../theme/app_colors.dart';

/// Opened from the avatar: who is signed in, and Sign out. While [rideInProgress], Sign out is off: a
/// ride left open would keep the bike IN_USE with nobody able to end it from this phone.
Future<void> showAccountSheet(BuildContext context, Session session,
    {required bool rideInProgress, required VoidCallback onSignOut}) {
  return showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    builder: (context) {
      final c = AppColors.of(context);
      return SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 0, 24, 16),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(session.name,
                  style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700)),
              Text('Rider', style: TextStyle(color: c.muted)),
              const SizedBox(height: 20),
              if (rideInProgress) ...[
                Text('End your ride before signing out.',
                    style: TextStyle(color: c.ink, fontWeight: FontWeight.w600)),
                const SizedBox(height: 12),
              ],
              OutlinedButton.icon(
                onPressed: rideInProgress
                    ? null
                    : () {
                        Navigator.of(context).pop();
                        onSignOut();
                      },
                icon: const Icon(Icons.logout),
                label: const Text('Sign out'),
              ),
            ],
          ),
        ),
      );
    },
  );
}
