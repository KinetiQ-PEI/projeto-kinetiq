/// Bike ids as the fleet API accepts them (RegistrationRequests.BIKE_ID), e.g. MB-2026-074.
final _bikeCode = RegExp(r'MB-[0-9]{4}-[0-9]{3}');

/// The bike code in what the camera read or the rider typed: trims, uppercases and takes the first
/// code it finds, so a QR holding a URL (https://…/bikes/MB-2026-074) also works. Null if there is none.
String? extractBikeCode(String raw) => _bikeCode.firstMatch(raw.trim().toUpperCase())?.group(0);
