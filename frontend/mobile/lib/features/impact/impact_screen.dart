import 'package:material_ui/material_ui.dart';

import '../../widgets/page_heading.dart';

class ImpactScreen extends StatelessWidget {
  const ImpactScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 24),
      children: const [PageHeading(eyebrow: 'My impact', title: 'CO₂ saved')],
    );
  }
}
