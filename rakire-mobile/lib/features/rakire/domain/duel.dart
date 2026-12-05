import '../../../core/domain/user.dart';
import '../../feed/domain/video.dart';

/// Une alliance reconnue, telle que le comité l'a validée.
///
/// Elle qualifie deux **groupes**, jamais des personnes : personne n'y est rattaché, et
/// l'application ne demande à personne d'où il vient (règle 4.1).
class Alliance {
  const Alliance({
    required this.id,
    required this.groupeA,
    required this.groupeB,
    this.description,
    this.sujetsInterdits,
  });

  final String id;
  final String groupeA;
  final String groupeB;
  final String? description;

  /// Ce que l'alliance ne couvre pas : à lire avant de défier, pas après un signalement.
  final String? sujetsInterdits;

  /// « Groupe A – Groupe B », le titre d'un duel.
  String get titre => '$groupeA – $groupeB';

  factory Alliance.fromJson(Map<String, dynamic> json) => Alliance(
        id: json['id'] as String,
        groupeA: (json['groupA'] as Map<String, dynamic>)['name'] as String,
        groupeB: (json['groupB'] as Map<String, dynamic>)['name'] as String,
        description: json['description'] as String?,
        sujetsInterdits: json['forbiddenTopics'] as String?,
      );

  static const String fragment = '''
fragment AllianceCard on RakireAlliance {
  id
  groupA { name }
  groupB { name }
  description
  forbiddenTopics
}
''';
}

/// `DuelStatus` du serveur.
enum DuelStatut { enAttente, refuse, expire, actif, termine, annule, inconnu }

DuelStatut _statut(String? valeur) => switch (valeur) {
      'PENDING' => DuelStatut.enAttente,
      'DECLINED' => DuelStatut.refuse,
      'EXPIRED' => DuelStatut.expire,
      'ACTIVE' => DuelStatut.actif,
      'FINISHED' => DuelStatut.termine,
      'CANCELLED' => DuelStatut.annule,
      _ => DuelStatut.inconnu,
    };

/// Un duel rakiré : deux **personnes**, qui ont toutes deux accepté, et une alliance.
///
/// L'alliance est le titre ; chaque côté porte un @pseudo, jamais un nom de groupe. Mettre
/// « Manga » d'un côté et « Saponé » de l'autre dirait de qui vient chacun, ce que la
/// plateforme ne sait pas et ne doit pas afficher (CLAUDE.md, 4.1).
class Duel {
  const Duel({
    required this.id,
    required this.alliance,
    required this.defieur,
    required this.adversaire,
    required this.statut,
    required this.expireLe,
    this.videoDefi,
    this.videoReponse,
    this.finDuVote,
    this.votesDefieur = 0,
    this.votesAdversaire = 0,
    this.gagnantId,
    this.monVoteId,
  });

  final String id;
  final Alliance alliance;
  final AppUser defieur;
  final AppUser adversaire;
  final FeedVideo? videoDefi;
  final FeedVideo? videoReponse;
  final DuelStatut statut;

  /// Fin de l'invitation : sans réponse d'ici là, elle s'éteint — le silence n'est pas un
  /// accord.
  final DateTime expireLe;
  final DateTime? finDuVote;
  final int votesDefieur;
  final int votesAdversaire;
  final String? gagnantId;

  /// Le participant pour lequel j'ai voté, si j'ai voté.
  final String? monVoteId;

  int get totalVotes => votesDefieur + votesAdversaire;

  /// Part du défieur en pour cent, arrondie ; l'autre côté prend le complément, pour que
  /// l'écran n'affiche jamais 101 %. `null` tant que personne n'a voté.
  int? get pourcentDefieur => totalVotes == 0
      ? null
      : (votesDefieur * 100 / totalVotes).round();

  int? get pourcentAdversaire {
    final p = pourcentDefieur;
    return p == null ? null : 100 - p;
  }

  bool estParticipant(String? moiId) =>
      moiId != null && (moiId == defieur.id || moiId == adversaire.id);

  /// Le vote n'est ouvert que sur un duel actif, avant l'heure de fin.
  bool voteOuvert(DateTime maintenant) =>
      statut == DuelStatut.actif &&
      finDuVote != null &&
      maintenant.isBefore(finDuVote!);

  /// Ce que je peux faire face à ce duel. Le serveur revérifie tout ; ceci n'évite que de
  /// proposer un bouton voué à l'échec.
  bool peutVoter(String? moiId, DateTime maintenant) =>
      voteOuvert(maintenant) && !estParticipant(moiId) && monVoteId == null;

  AppUser? get gagnant => gagnantId == null
      ? null
      : (gagnantId == defieur.id ? defieur : adversaire);

  /// Applique une mise à jour en direct des scores, sans toucher au reste.
  ///
  /// La diffusion n'apporte que les compteurs et l'état : `myVote` dépend de qui regarde,
  /// et n'a pas de sens dans un message commun à tous les spectateurs. Il est conservé.
  Duel avecScores(Map<String, dynamic> scores) {
    final fin = scores['votingEndsAt'] as String?;
    final gagnant = (scores['winner'] as Map<String, dynamic>?)?['id'] as String?;
    return Duel(
      id: id,
      alliance: alliance,
      defieur: defieur,
      adversaire: adversaire,
      videoDefi: videoDefi,
      videoReponse: videoReponse,
      statut: scores.containsKey('status') ? _statut(scores['status'] as String?) : statut,
      expireLe: expireLe,
      finDuVote: fin == null ? finDuVote : DateTime.parse(fin),
      votesDefieur: (scores['challengerVotes'] as num?)?.toInt() ?? votesDefieur,
      votesAdversaire: (scores['opponentVotes'] as num?)?.toInt() ?? votesAdversaire,
      gagnantId: gagnant ?? gagnantId,
      monVoteId: monVoteId,
    );
  }

  factory Duel.fromJson(Map<String, dynamic> json) {
    FeedVideo? video(String cle) => json[cle] == null
        ? null
        : FeedVideo.fromJson(json[cle] as Map<String, dynamic>);
    String? idDe(String cle) => (json[cle] as Map<String, dynamic>?)?['id'] as String?;
    final fin = json['votingEndsAt'] as String?;
    return Duel(
      id: json['id'] as String,
      alliance: Alliance.fromJson(json['alliance'] as Map<String, dynamic>),
      defieur: AppUser.fromJson(json['challenger'] as Map<String, dynamic>),
      adversaire: AppUser.fromJson(json['opponent'] as Map<String, dynamic>),
      videoDefi: video('challengeVideo'),
      videoReponse: video('responseVideo'),
      statut: _statut(json['status'] as String?),
      expireLe: DateTime.parse(json['expiresAt'] as String),
      finDuVote: fin == null ? null : DateTime.parse(fin),
      votesDefieur: (json['challengerVotes'] as num?)?.toInt() ?? 0,
      votesAdversaire: (json['opponentVotes'] as num?)?.toInt() ?? 0,
      gagnantId: idDe('winner'),
      monVoteId: idDe('myVote'),
    );
  }

  /// Exige [AppUser.fragment], [FeedVideo.fragment] et [Alliance.fragment].
  static const String fragment = '''
fragment DuelCard on RakireDuel {
  id
  status
  expiresAt
  votingEndsAt
  challengerVotes
  opponentVotes
  alliance { ...AllianceCard }
  challenger { ...UserBase }
  opponent { ...UserBase }
  challengeVideo { ...VideoCard }
  responseVideo { ...VideoCard }
  winner { id }
  myVote { id }
}
''';
}

/// Une page de duels en cours.
class DuelPage {
  const DuelPage({required this.items, this.nextCursor, this.hasMore = false});

  final List<Duel> items;
  final String? nextCursor;
  final bool hasMore;

  factory DuelPage.fromJson(Map<String, dynamic> json) => DuelPage(
        items: ((json['items'] as List?) ?? const [])
            .map((e) => Duel.fromJson(e as Map<String, dynamic>))
            .toList(),
        nextCursor: json['nextCursor'] as String?,
        hasMore: json['hasMore'] as bool? ?? false,
      );
}

/// Une de mes vidéos, avec ce qu'il faut pour savoir si elle peut entrer dans un duel.
class MaVideo {
  const MaVideo({required this.video, required this.publique, required this.publiee});

  final FeedVideo video;
  final bool publique;
  final bool publiee;

  /// Un duel est public par nature : il est regardé et voté. Une vidéo privée y
  /// deviendrait visible par ce biais — le serveur la refuse, on ne la propose pas.
  bool get engageable => publique && publiee;

  factory MaVideo.fromJson(Map<String, dynamic> json) => MaVideo(
        video: FeedVideo.fromJson(json),
        publique: json['visibility'] == 'PUBLIC',
        publiee: json['status'] == 'PUBLISHED',
      );
}
