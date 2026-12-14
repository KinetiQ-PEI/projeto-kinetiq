import 'package:flutter_test/flutter_test.dart';
import 'package:kinetiq_rider/features/ride/bike_code.dart';

void main() {
  test('trims and uppercases a typed code', () {
    expect(extractBikeCode(' mb-2026-074 '), 'MB-2026-074');
  });

  test('finds the code inside a QR URL', () {
    expect(extractBikeCode('https://kinetiq.pt/bikes/MB-2026-074'), 'MB-2026-074');
    expect(extractBikeCode('https://kinetiq.pt/bikes/mb-2026-074?src=qr'), 'MB-2026-074');
  });

  test('anything without a bike code is null', () {
    expect(extractBikeCode('hello'), isNull);
    expect(extractBikeCode(''), isNull);
    expect(extractBikeCode('MB-26-74'), isNull);
  });
}
