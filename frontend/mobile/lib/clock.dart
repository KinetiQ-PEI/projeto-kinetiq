import 'package:flutter_riverpod/flutter_riverpod.dart';

/// "Now", replaceable in tests (widget tests fake timers, not DateTime.now).
final clockProvider = Provider<DateTime Function()>((ref) => DateTime.now);
