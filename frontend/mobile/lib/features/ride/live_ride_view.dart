import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../../api/api_exception.dart';
import '../../rides/active_ride_store.dart';
import '../../rides/live_telemetry_repository.dart';
import '../../theme/app_colors.dart';
import '../../widgets/app_card.dart';
import '../../widgets/sample_data_badge.dart';
import 'pair_view.dart' show rangeKm;
import 'ride_controller.dart';

/// "12 min · 2.6 km"
String rideProgress(RideViewState s) => '${s.elapsed.inMinutes} min · ${s.distanceKm.toStringAsFixed(1)} km';

/// Ride in progress (rider-ride.html): speed, battery, range, data freshness, End ride.
class LiveRideView extends ConsumerWidget {
  const LiveRideView({super.key, required this.ride});

  final ActiveRide ride;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final s = ref.watch(rideControllerProvider(ride));
    final c = AppColors.of(context);
    final heading = Theme.of(context).textTheme.titleLarge;
    final reading = s.last;
    final live = s.link == LinkState.live;
    final battery = reading?.battery;
    final low = battery != null && battery < 20;
    Color valueColor({bool danger = false}) => !live ? c.muted : (danger ? c.danger : c.ink);

    final values = <Widget>[
      Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  ride.bikeId,
                  style: heading?.copyWith(fontSize: 17, fontWeight: FontWeight.w500, color: c.ink),
                ),
                Text(
                  rideProgress(s),
                  style: TextStyle(fontSize: 13, color: c.muted, fontFeatures: const [FontFeature.tabularFigures()]),
                ),
              ],
            ),
          ),
          _Pill(text: 'Assist · Eco', bg: c.primarySoft, fg: c.primary),
        ],
      ),
      if (reading?.isSample ?? false) ...[
        const SizedBox(height: 10),
        const Align(alignment: Alignment.centerLeft, child: SampleDataBadge()),
      ],
      if (!live) ...[const SizedBox(height: 14), _LinkBanner(link: s.link, ageSeconds: s.dataAgeSeconds)],
      const SizedBox(height: 14),
      AppCard(
        padding: const EdgeInsets.fromLTRB(20, 18, 20, 20),
        child: Column(
          children: [
            const _Label('Speed'),
            _ShrinkToFit(
              alignment: Alignment.center,
              child: Row(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.baseline,
                textBaseline: TextBaseline.alphabetic,
                children: [
                  Text(
                    reading == null ? '—' : '${reading.speedKmh.round()}',
                    style: heading?.copyWith(
                      fontSize: 112,
                      height: 1,
                      fontWeight: FontWeight.w700,
                      letterSpacing: -4,
                      color: valueColor(),
                      fontFeatures: const [FontFeature.tabularFigures()],
                    ),
                  ),
                  const SizedBox(width: 8),
                  Text(
                    'km/h',
                    style: heading?.copyWith(fontSize: 22, fontWeight: FontWeight.w600, color: c.text2),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
      const SizedBox(height: 14),
      IntrinsicHeight(
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(
              child: AppCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const _Label('Battery'),
                    const SizedBox(height: 6),
                    _ShrinkToFit(
                      child: Text(
                        battery == null ? '—' : '$battery%',
                        style: _bigValue(heading, valueColor(danger: low)),
                      ),
                    ),
                    const SizedBox(height: 6),
                    ClipRRect(
                      borderRadius: BorderRadius.circular(9999),
                      child: LinearProgressIndicator(
                        value: (battery ?? 0) / 100,
                        minHeight: 8,
                        backgroundColor: c.border,
                        color: low ? c.danger : c.successBar,
                        semanticsLabel: 'Battery',
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      low ? '⚠ Low battery · end soon' : 'Enough for this trip',
                      style: TextStyle(
                        fontSize: 13,
                        color: low ? c.danger : c.muted,
                        fontWeight: low ? FontWeight.w700 : FontWeight.w400,
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: AppCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const _Label('Range'),
                    const SizedBox(height: 6),
                    _ShrinkToFit(
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.baseline,
                        textBaseline: TextBaseline.alphabetic,
                        children: [
                          Text(battery == null ? '—' : '${rangeKm(battery)}', style: _bigValue(heading, valueColor())),
                          Text(
                            ' km',
                            style: heading?.copyWith(fontSize: 22, fontWeight: FontWeight.w600, color: valueColor()),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text('At Eco assist', style: TextStyle(fontSize: 13, color: c.muted)),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    ];

    final actions = <Widget>[
      OutlinedButton(
        style: OutlinedButton.styleFrom(
          minimumSize: const Size.fromHeight(56),
          foregroundColor: c.danger,
          side: BorderSide(color: c.danger),
          textStyle: heading?.copyWith(fontSize: 17, fontWeight: FontWeight.w600),
        ),
        onPressed: () => _confirmEnd(context, ref),
        child: const Text('End ride'),
      ),
      const SizedBox(height: 8),
      TextButton(
        onPressed: () => _reportProblem(context, ref),
        child: Text(
          'Report a problem',
          style: TextStyle(color: c.text2, fontWeight: FontWeight.w600),
        ),
      ),
    ];

    // End ride sits at the bottom of the screen (mockup: margin-top: auto); everything scrolls when
    // there isn't room (small phone, large text).
    return CustomScrollView(
      slivers: [
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 20),
          sliver: SliverFillRemaining(
            hasScrollBody: false,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [...values, const SizedBox(height: 20), const Spacer(), ...actions],
            ),
          ),
        ),
      ],
    );
  }

  static TextStyle? _bigValue(TextStyle? heading, Color color) => heading?.copyWith(
    fontSize: 48,
    height: 1,
    fontWeight: FontWeight.w700,
    letterSpacing: -1.4,
    color: color,
    fontFeatures: const [FontFeature.tabularFigures()],
  );

  void _confirmEnd(BuildContext context, WidgetRef ref) {
    final controller = ref.read(rideControllerProvider(ride).notifier);
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useRootNavigator: true,
      builder: (_) => _FinishSheet(
        title: 'End ride?',
        text: 'Park ${ride.bikeId} at a hub first. Ending the ride locks the bike.',
        progress: () => '${rideProgress(ref.read(rideControllerProvider(ride)))} so far',
        confirmLabel: 'End ride',
        onConfirm: (_) => controller.endRide(),
      ),
    );
  }

  void _reportProblem(BuildContext context, WidgetRef ref) {
    final controller = ref.read(rideControllerProvider(ride).notifier);
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useRootNavigator: true,
      builder: (_) => _FinishSheet(
        title: 'Report a problem',
        text: "Tell us what's wrong. Reporting ends the ride and sends ${ride.bikeId} to maintenance.",
        withReason: true,
        confirmLabel: 'Report and end ride',
        onConfirm: controller.reportProblem,
      ),
    );
  }
}

/// Big numbers shrink instead of overflowing on narrow phones or with large text.
class _ShrinkToFit extends StatelessWidget {
  const _ShrinkToFit({required this.child, this.alignment = Alignment.centerLeft});

  final Widget child;
  final Alignment alignment;

  @override
  Widget build(BuildContext context) => FittedBox(fit: BoxFit.scaleDown, alignment: alignment, child: child);
}

class _Label extends StatelessWidget {
  const _Label(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Text(
    text.toUpperCase(),
    style: Theme.of(context).textTheme.titleLarge
        ?.copyWith(fontSize: 12, fontWeight: FontWeight.w600, letterSpacing: 0.7, color: AppColors.of(context).muted),
  );
}

class _Pill extends StatelessWidget {
  const _Pill({required this.text, required this.bg, required this.fg});

  final String text;
  final Color bg;
  final Color fg;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
    decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(999)),
    child: Text(
      text,
      style: TextStyle(color: fg, fontSize: 13, fontWeight: FontWeight.w700),
    ),
  );
}

class _LinkBanner extends StatelessWidget {
  const _LinkBanner({required this.link, required this.ageSeconds});

  final LinkState link;
  final int ageSeconds;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final (bg, fg, text) = link == LinkState.offline
        ? (c.dangerSoft, c.danger, '✕ No connection. Your ride continues and the data syncs when you are back online.')
        : (
            c.warningSoft,
            c.warning,
            '⚠ Data out of date · last update $ageSeconds s ago. Showing the last known values.',
          );
    return Semantics(
      liveRegion: true,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
        decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(16)),
        child: Text(
          text,
          style: TextStyle(color: fg, fontWeight: FontWeight.w600, fontSize: 14),
        ),
      ),
    );
  }
}

/// Bottom sheet that ends the ride (End ride? / Report a problem). Stays open with a message if it fails.
class _FinishSheet extends StatefulWidget {
  const _FinishSheet({
    required this.title,
    required this.text,
    required this.confirmLabel,
    required this.onConfirm,
    this.progress,
    this.withReason = false,
  });

  final String title;
  final String text;
  final String Function()? progress;
  final String confirmLabel;
  final bool withReason;
  final Future<void> Function(String? reason) onConfirm;

  @override
  State<_FinishSheet> createState() => _FinishSheetState();
}

class _FinishSheetState extends State<_FinishSheet> {
  final _reason = TextEditingController();
  var _busy = false;
  String? _error;

  @override
  void dispose() {
    _reason.dispose();
    super.dispose();
  }

  Future<void> _confirm() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await widget.onConfirm(widget.withReason ? _reason.text : null);
      if (mounted) Navigator.of(context).pop();
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.kind == ApiErrorKind.unauthorized) {
        Navigator.of(context).pop(); // signed out: the sign-in screen takes over
        return;
      }
      setState(() {
        _busy = false;
        _error = e.kind == ApiErrorKind.network
            ? "Can't reach KinetiQ. Check your connection and try again."
            : "Something went wrong and the ride wasn't ended. Try again.";
      });
    } on Object {
      // Anything else: the sheet must never stay busy with both buttons off.
      if (!mounted) return;
      setState(() {
        _busy = false;
        _error = "Something went wrong and the ride wasn't ended. Try again.";
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final heading = Theme.of(context).textTheme.titleLarge;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 22, 20, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                widget.title,
                style: heading?.copyWith(fontSize: 22, fontWeight: FontWeight.w700, color: c.ink),
              ),
              const SizedBox(height: 12),
              Text(widget.text, style: TextStyle(fontSize: 15, color: c.ink)),
              if (widget.progress != null) ...[
                const SizedBox(height: 12),
                Text(widget.progress!(), style: TextStyle(fontSize: 14, color: c.muted)),
              ],
              if (widget.withReason) ...[
                const SizedBox(height: 12),
                TextField(
                  controller: _reason,
                  maxLength: 500,
                  minLines: 2,
                  maxLines: 4,
                  textCapitalization: TextCapitalization.sentences,
                  decoration: const InputDecoration(
                    labelText: 'What happened? (optional)',
                    hintText: 'e.g. Flat tyre, brakes not working',
                  ),
                ),
              ],
              if (_error != null) ...[
                const SizedBox(height: 12),
                Semantics(
                  liveRegion: true,
                  child: Text(
                    _error!,
                    style: TextStyle(color: c.danger, fontWeight: FontWeight.w600),
                  ),
                ),
              ],
              const SizedBox(height: 12),
              FilledButton(
                style: FilledButton.styleFrom(backgroundColor: c.danger, foregroundColor: Colors.white),
                onPressed: _busy ? null : _confirm,
                child: _busy
                    ? const SizedBox.square(dimension: 22, child: CircularProgressIndicator(strokeWidth: 2.5))
                    : Text(widget.confirmLabel),
              ),
              const SizedBox(height: 12),
              OutlinedButton(
                onPressed: _busy ? null : () => Navigator.of(context).pop(),
                child: const Text('Keep riding'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
