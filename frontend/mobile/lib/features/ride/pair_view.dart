import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import '../../bikes/bike_models.dart';
import '../../theme/app_colors.dart';
import '../../widgets/page_heading.dart';
import '../../widgets/sample_data_badge.dart';
import '../../widgets/state_badge.dart';
import 'pair_controller.dart';

/// Builds the camera view; calls [onCode] with what each QR code holds. Tests replace it.
typedef QrScannerBuilder = Widget Function(BuildContext context, ValueChanged<String> onCode);

final qrScannerProvider = Provider<QrScannerBuilder>((ref) => (context, onCode) => MobileScanner(
      onDetect: (capture) {
        final value = capture.barcodes.firstOrNull?.rawValue;
        if (value != null) onCode(value);
      },
      errorBuilder: (context, error) => const Center(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Text("The camera isn't available. Enter the code manually.",
              textAlign: TextAlign.center, style: TextStyle(color: Colors.white, fontWeight: FontWeight.w600)),
        ),
      ),
    ));

/// Range at Eco assist (app.js riderRange).
int rangeKm(int battery) => (battery * 0.62).round();

/// "Pair a bike" (rider-pair.html): scan or type the code, see the bike, start the ride.
class PairView extends ConsumerStatefulWidget {
  const PairView({super.key});

  @override
  ConsumerState<PairView> createState() => _PairViewState();
}

class _PairViewState extends ConsumerState<PairView> {
  final _code = TextEditingController();
  var _manualOpen = false;

  @override
  void dispose() {
    _code.dispose();
    super.dispose();
  }

  PairController get _controller => ref.read(pairControllerProvider.notifier);

  void _submitCode() {
    if (_code.text.trim().isEmpty) {
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(const SnackBar(content: Text('Type the code printed under the QR')));
      return;
    }
    FocusScope.of(context).unfocus();
    _controller.lookup(_code.text);
  }

  void _scanAgain({bool manual = false}) {
    setState(() => _manualOpen = manual);
    _controller.scanAgain();
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(pairControllerProvider);
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 24),
      children: [
        const PageHeading(eyebrow: 'Ride', title: 'Pair a bike'),
        const SizedBox(height: 16),
        switch (state) {
          PairScanning() => _scanSection(context),
          PairLoading(:final code) => _LoadingCard(code: code),
          PairFound() => _FoundSection(
              found: state,
              onStart: _controller.startRide,
              onScanAnother: _scanAgain,
            ),
          PairFailed() => _ErrorSection(
              failed: state,
              onScanAgain: _scanAgain,
              onEnterCode: () => _scanAgain(manual: true),
            ),
        },
      ],
    );
  }

  Widget _scanSection(BuildContext context) {
    final c = AppColors.of(context);
    final scanner = ref.watch(qrScannerProvider);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text("Point the camera at the QR code on the bike's handlebar.", style: TextStyle(color: c.text2)),
        const SizedBox(height: 16),
        AspectRatio(
          aspectRatio: 1,
          child: ClipRRect(
            borderRadius: BorderRadius.circular(16),
            child: ColoredBox(
              color: const Color(0xFF101828),
              child: Stack(
                fit: StackFit.expand,
                children: [
                  if (!_manualOpen) scanner(context, _controller.lookup),
                  const IgnorePointer(
                    child: Center(child: SizedBox.square(dimension: 220, child: CustomPaint(painter: _FramePainter()))),
                  ),
                  const Positioned(
                    left: 0,
                    right: 0,
                    bottom: 16,
                    child: IgnorePointer(
                      child: Text('Looking for a QR code…',
                          textAlign: TextAlign.center,
                          style: TextStyle(color: Colors.white, fontWeight: FontWeight.w600, fontSize: 14)),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
        const SizedBox(height: 16),
        OutlinedButton(
          onPressed: () => setState(() => _manualOpen = !_manualOpen),
          child: const Text('Enter code manually'),
        ),
        if (_manualOpen) ...[
          const SizedBox(height: 16),
          _Card(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const Text('Bike code', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600)),
                const SizedBox(height: 4),
                TextField(
                  controller: _code,
                  autofocus: true,
                  autocorrect: false,
                  textCapitalization: TextCapitalization.characters,
                  textInputAction: TextInputAction.search,
                  onSubmitted: (_) => _submitCode(),
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(fontSize: 17, fontWeight: FontWeight.w500),
                  decoration: InputDecoration(
                    hintText: 'MB-2026-074',
                    contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                    border: _pillBorder(c.borderStrong),
                    enabledBorder: _pillBorder(c.borderStrong),
                    focusedBorder: _pillBorder(c.primary),
                  ),
                ),
                const SizedBox(height: 4),
                Text('Printed under the QR code', style: TextStyle(fontSize: 13, color: c.muted)),
                const SizedBox(height: 12),
                FilledButton(onPressed: _submitCode, child: const Text('Find bike')),
              ],
            ),
          ),
        ],
      ],
    );
  }

  static OutlineInputBorder _pillBorder(Color color) =>
      OutlineInputBorder(borderRadius: BorderRadius.circular(9999), borderSide: BorderSide(color: color));
}

class _LoadingCard extends StatelessWidget {
  const _LoadingCard({required this.code});

  final String code;

  @override
  Widget build(BuildContext context) => _Card(
        padding: const EdgeInsets.all(20),
        child: Row(
          children: [
            const SizedBox.square(dimension: 22, child: CircularProgressIndicator(strokeWidth: 2.5)),
            const SizedBox(width: 14),
            Expanded(child: Text('Looking up $code…', style: const TextStyle(fontWeight: FontWeight.w600))),
          ],
        ),
      );
}

class _FoundSection extends StatelessWidget {
  const _FoundSection({required this.found, required this.onStart, required this.onScanAnother});

  final PairFound found;
  final VoidCallback onStart;
  final VoidCallback onScanAnother;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final heading = Theme.of(context).textTheme.titleLarge;
    final details = found.details;
    final battery = details?.battery;
    final low = battery != null && battery < 20;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(
              child: Semantics(
                liveRegion: true,
                child: Text('✓ Bike found', style: TextStyle(fontWeight: FontWeight.w700, color: c.success)),
              ),
            ),
            if (details?.isSample ?? false) const SampleDataBadge(),
          ],
        ),
        const SizedBox(height: 16),
        _Card(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(found.status.bikeId,
                            style: heading?.copyWith(fontSize: 22, fontWeight: FontWeight.w500, color: c.ink)),
                        if (details != null) ...[
                          const SizedBox(height: 4),
                          Text('${details.model} · ${details.hub}', style: TextStyle(fontSize: 13, color: c.muted)),
                        ],
                      ],
                    ),
                  ),
                  const SizedBox(width: 12),
                  StateBadge(found.status.state),
                ],
              ),
              const SizedBox(height: 18),
              Row(
                children: [
                  Expanded(
                    child: _Stat(
                      label: 'Battery',
                      value: battery == null ? '—' : '$battery%',
                      color: low ? c.danger : c.ink,
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: _Stat(label: 'Range', value: battery == null ? '—' : '${rangeKm(battery)} km', color: c.ink),
                  ),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        FilledButton(
          onPressed: found.starting ? null : onStart,
          child: found.starting
              ? const SizedBox.square(dimension: 22, child: CircularProgressIndicator(strokeWidth: 2.5))
              : const Text('Pair and start ride'),
        ),
        const SizedBox(height: 16),
        OutlinedButton(onPressed: found.starting ? null : onScanAnother, child: const Text('Scan another bike')),
        const SizedBox(height: 16),
        Text('Starting the ride unlocks the bike.',
            textAlign: TextAlign.center, style: TextStyle(fontSize: 13, color: c.muted)),
      ],
    );
  }
}

class _Stat extends StatelessWidget {
  const _Stat({required this.label, required this.value, required this.color});

  final String label;
  final String value;
  final Color color;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final heading = Theme.of(context).textTheme.titleLarge;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(label.toUpperCase(),
            style: heading?.copyWith(fontSize: 12, fontWeight: FontWeight.w600, letterSpacing: 0.7, color: c.muted)),
        Text(value,
            style: heading?.copyWith(
              fontSize: 32,
              fontWeight: FontWeight.w700,
              height: 1.1,
              color: color,
              fontFeatures: const [FontFeature.tabularFigures()],
            )),
      ],
    );
  }
}

class _ErrorSection extends StatelessWidget {
  const _ErrorSection({required this.failed, required this.onScanAgain, required this.onEnterCode});

  final PairFailed failed;
  final VoidCallback onScanAgain;
  final VoidCallback onEnterCode;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    final heading = Theme.of(context).textTheme.titleLarge;
    final code = failed.code;
    final (title, text, bikeState) = switch (failed.error) {
      PairError.notRecognised => (
          '✕ Code not recognised',
          "“$code” isn't a KinetiQ bike. Check the code printed under the QR and try again.",
          null,
        ),
      PairError.inUse => (
          '✕ Bike unavailable',
          'Another rider is using this bike. Pick another one at the hub.',
          BikeState.inUse,
        ),
      PairError.inMaintenance => (
          '✕ Bike in maintenance',
          "This bike is being repaired and can't be ridden. Pick another bike nearby.",
          BikeState.inMaintenance,
        ),
      PairError.retired => (
          '✕ Bike unavailable',
          'This bike is no longer in the fleet. Pick another bike nearby.',
          BikeState.retired,
        ),
      PairError.unavailable => (
          '✕ Bike unavailable',
          'Someone else just took this bike. Pick another one at the hub.',
          null,
        ),
      PairError.network => ('✕ No connection', "Can't reach KinetiQ. Check your connection and try again.", null),
      PairError.failed => ('✕ Something went wrong', "KinetiQ couldn't answer. Try again in a moment.", null),
    };

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          liveRegion: true,
          child: Container(
            padding: const EdgeInsets.all(20),
            decoration: BoxDecoration(
              color: c.surface,
              borderRadius: BorderRadius.circular(16),
              border: Border.all(color: c.danger, width: 2),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(title, style: heading?.copyWith(fontSize: 22, fontWeight: FontWeight.w700, color: c.danger)),
                if (bikeState != null) ...[
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      Expanded(
                        child: Text(code,
                            style: heading?.copyWith(fontSize: 18, fontWeight: FontWeight.w500, color: c.ink)),
                      ),
                      StateBadge(bikeState),
                    ],
                  ),
                ],
                const SizedBox(height: 12),
                Text(text, style: TextStyle(fontSize: 15, color: c.ink)),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        FilledButton(onPressed: onScanAgain, child: const Text('Scan again')),
        const SizedBox(height: 16),
        OutlinedButton(onPressed: onEnterCode, child: const Text('Enter code manually')),
      ],
    );
  }
}

class _Card extends StatelessWidget {
  const _Card({required this.child, required this.padding});

  final Widget child;
  final EdgeInsets padding;

  @override
  Widget build(BuildContext context) {
    final c = AppColors.of(context);
    return Container(
      padding: padding,
      decoration: BoxDecoration(
        color: c.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: c.border),
        boxShadow: const [BoxShadow(color: Color(0x0D101828), blurRadius: 2, offset: Offset(0, 1))],
      ),
      child: child,
    );
  }
}

/// Corner brackets and the blue scan line of the mockup's viewfinder.
class _FramePainter extends CustomPainter {
  const _FramePainter();

  @override
  void paint(Canvas canvas, Size size) {
    final s = size.width / 220;
    final corners = Paint()
      ..color = Colors.white
      ..strokeWidth = 5 * s
      ..strokeCap = StrokeCap.round
      ..style = PaintingStyle.stroke;
    Offset p(double x, double y) => Offset(x * s, y * s);
    final path = Path()
      ..moveTo(p(4, 50).dx, p(4, 50).dy)
      ..lineTo(p(4, 4).dx, p(4, 4).dy)
      ..lineTo(p(50, 4).dx, p(50, 4).dy)
      ..moveTo(p(170, 4).dx, p(170, 4).dy)
      ..lineTo(p(216, 4).dx, p(216, 4).dy)
      ..lineTo(p(216, 50).dx, p(216, 50).dy)
      ..moveTo(p(216, 170).dx, p(216, 170).dy)
      ..lineTo(p(216, 216).dx, p(216, 216).dy)
      ..lineTo(p(170, 216).dx, p(170, 216).dy)
      ..moveTo(p(50, 216).dx, p(50, 216).dy)
      ..lineTo(p(4, 216).dx, p(4, 216).dy)
      ..lineTo(p(4, 170).dx, p(4, 170).dy);
    canvas.drawPath(path, corners);
    canvas.drawLine(
      p(20, 110),
      p(200, 110),
      Paint()
        ..color = const Color(0xFF7EA6FF)
        ..strokeWidth = 3 * s
        ..strokeCap = StrokeCap.round,
    );
  }

  @override
  bool shouldRepaint(_FramePainter oldDelegate) => false;
}
