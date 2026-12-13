import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:kinetiq_rider/api/api_exception.dart';
import 'package:kinetiq_rider/bikes/bike_models.dart';
import 'package:kinetiq_rider/rides/trip_repository.dart';

import '../support/api_fakes.dart';

http.Response _state(String state) => http.Response(
      jsonEncode({'bikeId': 'MB-2026-074', 'state': state, 'stateChangedAt': '2026-12-09T10:00:00Z', 'allowedEvents': []}),
      200,
    );

void main() {
  late List<http.Request> sent;

  setUp(() => sent = []);

  HttpTripRepository repo(String answerState) => HttpTripRepository(mockApi((req) async {
        sent.add(req);
        return _state(answerState);
      }));

  test('start posts START_TRIP to the bike transitions', () async {
    final status = await repo('IN_USE').start('MB-2026-074');

    expect(sent.single.method, 'POST');
    expect(sent.single.url.path, '/bikes/MB-2026-074/transitions');
    expect(jsonDecode(sent.single.body), {'event': 'START_TRIP'});
    expect(status.state, BikeState.inUse);
  });

  test('end posts END_TRIP to the bike transitions', () async {
    final status = await repo('AVAILABLE').end('MB-2026-074');

    expect(sent.single.url.path, '/bikes/MB-2026-074/transitions');
    expect(jsonDecode(sent.single.body), {'event': 'END_TRIP'});
    expect(status.state, BikeState.available);
  });

  test('a bike taken by someone else is a conflict', () async {
    final repo = HttpTripRepository(mockApi((_) async => http.Response('{"detail":"Invalid transition"}', 409)));

    final error = await errorOf<ApiException>(repo.start('MB-2026-074'));

    expect(error.kind, ApiErrorKind.conflict);
  });

  test('reportBreakdown posts the reason to the bike breakdown endpoint', () async {
    late http.Request sent;
    final repo = HttpTripRepository(mockApi((req) async {
      sent = req;
      return http.Response('{"code":"T-0001"}', 201);
    }));

    await repo.reportBreakdown('MB-2026-074', 'Flat tyre');

    expect(sent.method, 'POST');
    expect(sent.url.path, '/bikes/MB-2026-074/breakdown');
    expect(jsonDecode(sent.body), {'reason': 'Flat tyre'});
  });

  test('reportBreakdown without a reason sends an empty body', () async {
    late http.Request sent;
    final repo = HttpTripRepository(mockApi((req) async {
      sent = req;
      return http.Response('{}', 201);
    }));

    await repo.reportBreakdown('MB-2026-074', '  ');

    expect(jsonDecode(sent.body), <String, Object?>{});
  });
}
