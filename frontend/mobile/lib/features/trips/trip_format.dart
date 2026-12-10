const _months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

/// When a trip ended, as in the mockups: "Today · 9:28", "Yesterday · 18:05", "2 Dec · 7:00".
String tripWhen(DateTime endedAt, DateTime now) {
  final day = DateTime(endedAt.year, endedAt.month, endedAt.day);
  final today = DateTime(now.year, now.month, now.day);
  final days = today.difference(day).inHours ~/ 24;
  final label = switch (days) {
    0 => 'Today',
    1 => 'Yesterday',
    _ => '${endedAt.day} ${_months[endedAt.month - 1]}',
  };
  return '$label · ${endedAt.hour}:${endedAt.minute.toString().padLeft(2, '0')}';
}
