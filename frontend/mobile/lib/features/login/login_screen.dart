import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../auth/auth_providers.dart';
import '../../theme/app_colors.dart';
import '../../widgets/page_heading.dart';

class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  bool _busy = false;
  bool _failed = false;

  Future<void> _signIn() async {
    setState(() {
      _busy = true;
      _failed = false;
    });
    try {
      await ref.read(sessionProvider.notifier).login();
    } on Object {
      if (mounted) setState(() => _failed = true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final dark = Theme.of(context).brightness == Brightness.dark;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 32, 24, 24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Image.asset(dark ? 'assets/logo-dark.png' : 'assets/logo.png', height: 30, semanticLabel: 'KinetiQ'),
              const Spacer(),
              const PageHeading(eyebrow: 'Rider app', title: 'Ride a KinetiQ bike'),
              const SizedBox(height: 12),
              Text('Sign in with your KinetiQ account to pair a bike and see your CO₂ savings.',
                  style: TextStyle(color: c.text2, fontSize: 16, height: 1.4)),
              const SizedBox(height: 28),
              if (_failed) ...[
                Text("Sign-in didn't work. Try again.",
                    style: TextStyle(color: c.danger, fontWeight: FontWeight.w600)),
                const SizedBox(height: 12),
              ],
              FilledButton(
                onPressed: _busy ? null : _signIn,
                child: _busy
                    ? const SizedBox.square(dimension: 20, child: CircularProgressIndicator(strokeWidth: 2))
                    : const Text('Sign in'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
