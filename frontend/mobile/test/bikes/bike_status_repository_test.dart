import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:kinetiq_rider/api/api_exception.dart';
import 'package:kinetiq_rider/bikes/bike_details_repository.dart';
import 'package:kinetiq_rider/bikes/bike_models.dart';
import 'package:kinetiq_rider/bikes/bike_status_repository.dart';

import '../support/api_fakes.dart';

void main() {
  test('reads the bike state from GET /bikes/{id}/state', () async {
    late http.Request sent;
    final repo = HttpBikeStatusRepository(mockApi((req) async {
      sent = req;
      return http.Response(
        jsonEncode({
          'bikeId': 'MB-2026-074',
          'state': 'AVAILABLE',
          'stateChangedAt': '2026-12-09T10:00:00Z',
          'allowedEvents': ['START_TRIP'],
        }),
        200,
      );
    }));

    final status = await repo.fetch('MB-2026-074');

    expect(sent.method, 'GET');
    expect(sent.url.path, '/bikes/MB-2026-074/state');
    expect(status.bikeId, 'MB-2026-074');
    expect(status.state, BikeState.available);
    expect(status.allowedEvents, {'START_TRIP'});
  });

  test('maps every backend state name', () {
    expect(BikeState.fromApi('AVAILABLE'), BikeState.available);
    expect(BikeState.fromApi('IN_USE'), BikeState.inUse);
    expect(BikeState.fromApi('IN_MAINTENANCE'), BikeState.inMaintenance);
    expect(BikeState.fromApi('RETIRED'), BikeState.retired);
  });

  test('an unknown bike is a notFound error', () async {
    final repo = HttpBikeStatusRepository(mockApi((_) async => http.Response('{"detail":"Bike not found"}', 404)));

    final error = await errorOf<ApiException>(repo.fetch('MB-2026-999'));

    expect(error.kind, ApiErrorKind.notFound);
  });

  group('sample bike details', () {
    final repo = SampleBikeDetailsRepository();

    test('come from the mockup bikes and are marked as sample', () async {
      final details = await repo.fetch('MB-2026-017');

      expect(details!.model, 'City rev. C');
      expect(details.hub, 'Station Hub');
      expect(details.battery, 12);
      expect(details.isSample, isTrue);
    });

    test('an unknown id gets the default bike', () async {
      final details = await repo.fetch('MB-2026-001');

      expect(details!.model, 'City rev. C');
      expect(details.hub, 'Library Hub');
      expect(details.battery, 92);
    });
  });
}
