import 'package:http/testing.dart';
import 'package:kinetiq_rider/api/api_client.dart';

import 'fake_auth_service.dart';

/// ApiClient over a MockClient, for repository tests.
ApiClient mockApi(MockClientHandler handler) =>
    ApiClient(MockClient(handler), FakeAuthService(), Uri.parse('http://localhost:8081'));

/// Runs [call] and returns the error it throws (fails the test if it doesn't throw one of type [E]).
Future<E> errorOf<E>(Future<Object?> call) async {
  try {
    await call;
  } on Object catch (e) {
    if (e is! E) rethrow;
    return e as E;
  }
  throw StateError('expected a $E');
}
