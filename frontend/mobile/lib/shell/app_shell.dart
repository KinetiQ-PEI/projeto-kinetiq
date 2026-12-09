import 'package:material_ui/material_ui.dart';

import '../theme/app_colors.dart';

/// Header (logo, optional chip, avatar) and bottom navigation (Ride, My trips, My impact) shared by
/// the three tabs, as in the mockups.
class AppShell extends StatelessWidget {
  const AppShell({
    super.key,
    required this.currentIndex,
    required this.onTabSelected,
    required this.child,
    this.initials = '',
    this.onAvatarTap,
    this.headerTrailing,
  });

  final int currentIndex;
  final ValueChanged<int> onTabSelected;
  final Widget child;
  final String initials;
  final VoidCallback? onAvatarTap;

  /// Shown left of the avatar, e.g. the "Live" chip during a ride.
  final Widget? headerTrailing;

  static const tabs = [
    (label: 'Ride', icon: Icons.pedal_bike_outlined),
    (label: 'My trips', icon: Icons.route_outlined),
    (label: 'My impact', icon: Icons.eco_outlined),
  ];

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final dark = Theme.of(context).brightness == Brightness.dark;
    return Scaffold(
      body: Column(
        children: [
          Container(
            decoration: BoxDecoration(
              color: c.surface,
              border: Border(bottom: BorderSide(color: c.border)),
            ),
            child: SafeArea(
              bottom: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
                child: Row(
                  children: [
                    Image.asset(dark ? 'assets/logo-dark.png' : 'assets/logo.png',
                        height: 26, semanticLabel: 'KinetiQ'),
                    const Spacer(),
                    if (headerTrailing != null) ...[headerTrailing!, const SizedBox(width: 10)],
                    _Avatar(initials: initials, onTap: onAvatarTap),
                  ],
                ),
              ),
            ),
          ),
          Expanded(child: child),
        ],
      ),
      bottomNavigationBar: Container(
        decoration: BoxDecoration(
          color: c.surface,
          border: Border(top: BorderSide(color: c.border)),
        ),
        child: SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Row(
              children: [
                for (var i = 0; i < tabs.length; i++)
                  Expanded(
                    child: _TabButton(
                      label: tabs[i].label,
                      icon: tabs[i].icon,
                      selected: i == currentIndex,
                      onTap: () => onTabSelected(i),
                    ),
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _Avatar extends StatelessWidget {
  const _Avatar({required this.initials, this.onTap});

  final String initials;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return Semantics(
      button: onTap != null,
      label: 'Account',
      child: InkWell(
        customBorder: const CircleBorder(),
        onTap: onTap,
        child: Container(
          width: 38,
          height: 38,
          alignment: Alignment.center,
          decoration: BoxDecoration(
            color: c.primarySoft,
            shape: BoxShape.circle,
            border: Border.all(color: c.primaryBorder),
          ),
          child: Text(initials,
              style: TextStyle(color: c.primary, fontWeight: FontWeight.w700, fontSize: 13)),
        ),
      ),
    );
  }
}

class _TabButton extends StatelessWidget {
  const _TabButton({required this.label, required this.icon, required this.selected, required this.onTap});

  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final color = selected ? c.primary : c.muted;
    return Semantics(
      selected: selected,
      button: true,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 4),
              decoration: BoxDecoration(
                color: selected ? c.primarySoft : Colors.transparent,
                borderRadius: BorderRadius.circular(9999),
              ),
              child: Icon(icon, color: color, size: 22),
            ),
            const SizedBox(height: 4),
            Text(label, style: TextStyle(color: color, fontSize: 12, fontWeight: FontWeight.w600)),
          ],
        ),
      ),
    );
  }
}
