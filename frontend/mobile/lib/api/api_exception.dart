/// What went wrong talking to the KinetiQ API, in terms the screens can show.
enum ApiErrorKind { notFound, forbidden, conflict, unauthorized, network, server }

class ApiException implements Exception {
  const ApiException(this.kind, {this.status, this.detail});

  final ApiErrorKind kind;

  /// HTTP status, when the API answered.
  final int? status;

  /// ProblemDetail "detail" from the API, for logs only (not shown to riders).
  final String? detail;

  @override
  String toString() => 'ApiException($kind, status: $status, detail: $detail)';
}
