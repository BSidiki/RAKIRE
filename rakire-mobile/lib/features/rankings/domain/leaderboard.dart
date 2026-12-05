import '../../../core/domain/user.dart';
import '../../../l10n/l10n.dart';

/// « 1er », « 2e », « 11e » : l'ordinal abrégé du français.
String ordinal(int rang) => textes.rankingOrdinal(rang);

/// Ville ou pays.
enum Portee { ville, pays }

/// Semaine ou mois, les deux périodes que calcule le serveur.
enum Periode { semaine, mois }

/// Une ligne du palmarès.
class LeaderboardEntry {
  const LeaderboardEntry({required this.rang, required this.user, required this.score});

  final int rang;
  final AppUser user;

  /// Points d'engagement de la période : vues, j'aime et commentaires, sans les cadeaux
  /// — ils rendraient le classement achetable.
  final int score;

  factory LeaderboardEntry.fromJson(Map<String, dynamic> json) => LeaderboardEntry(
        rang: (json['rank'] as num).toInt(),
        user: AppUser.fromJson(json['user'] as Map<String, dynamic>),
        score: (json['score'] as num).toInt(),
      );
}

/// Le palmarès d'une ville ou d'un pays, pour une période.
class Leaderboard {
  const Leaderboard({required this.debut, required this.entrees, this.ville});

  /// Premier jour de la période (lundi, ou premier du mois).
  final DateTime debut;
  final List<LeaderboardEntry> entrees;
  final String? ville;

  /// Ma ligne, si j'y figure.
  LeaderboardEntry? pour(String? moiId) {
    if (moiId == null) return null;
    for (final e in entrees) {
      if (e.user.id == moiId) return e;
    }
    return null;
  }

  factory Leaderboard.fromJson(Map<String, dynamic> json) => Leaderboard(
        debut: DateTime.parse(json['periodStart'] as String),
        ville: (json['city'] as Map<String, dynamic>?)?['name'] as String?,
        entrees: ((json['entries'] as List?) ?? const [])
            .map((e) => LeaderboardEntry.fromJson(e as Map<String, dynamic>))
            .toList(),
      );
}

/// Ce qu'on demande au serveur : la clé d'un palmarès.
class RequeteClassement {
  const RequeteClassement({required this.portee, required this.periode, required this.lieu});

  final Portee portee;
  final Periode periode;

  /// L'identifiant de la ville, ou le code du pays.
  final String lieu;

  @override
  bool operator ==(Object other) =>
      other is RequeteClassement &&
      other.portee == portee &&
      other.periode == periode &&
      other.lieu == lieu;

  @override
  int get hashCode => Object.hash(portee, periode, lieu);
}
