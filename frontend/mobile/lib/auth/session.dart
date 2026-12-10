/// The signed-in rider, as the app shows them (avatar initials, name in the account menu).
class Session {
  const Session({required this.name, required this.initials});

  final String name;
  final String initials;
}
