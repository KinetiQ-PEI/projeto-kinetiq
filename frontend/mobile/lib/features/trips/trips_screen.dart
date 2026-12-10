import 'package:material_ui/material_ui.dart';

import '../../theme/app_colors.dart';
import '../../widgets/app_card.dart';
import '../../widgets/page_heading.dart';

/// "My trips". There is no mockup and no rider endpoint for trip history yet, so for now it is an
/// empty state; the list will use ImpactRepository-style data once the backend exposes the trips.
class TripsScreen extends StatelessWidget {
  const TripsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 24),
      children: [
        const PageHeading(eyebrow: 'My trips', title: 'Trips'),
        const SizedBox(height: 16),
        AppCard(
          padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 32),
          child: Column(
            children: [
              Icon(Icons.route_outlined, size: 40, color: c.faint),
              const SizedBox(height: 12),
              Text(
                'Your trips will show up here.',
                textAlign: TextAlign.center,
                style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600, color: c.ink),
              ),
              const SizedBox(height: 12),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                decoration: BoxDecoration(color: c.neutralSoft, borderRadius: BorderRadius.circular(999)),
                child: Text(
                  'Coming soon',
                  style: TextStyle(color: c.neutral, fontSize: 13, fontWeight: FontWeight.w700),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
