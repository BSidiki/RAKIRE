import '../../../core/domain/user.dart';
import '../../feed/domain/video.dart';
import 'report.dart';
import '../../../l10n/l10n.dart';

/// Un signalement dans la file des modérateurs.
class SignalementEnFile {
  const SignalementEnFile({
    required this.id,
    required this.typeDeCible,
    required this.cibleId,
    required this.motif,
    required this.nombre,
    required this.cree,
    this.precisions,
    this.preTri,
    this.automatique = false,
    this.apercu = const Apercu(existe: true),
  });

  final String id;

  /// `TargetType` du serveur : `VIDEO`, `COMMENT`, `USER`, `SOUND`, `LIVE`, `MESSAGE`,
  /// `EVENT`, `DUEL`.
  final String typeDeCible;
  final String cibleId;
  final MotifSignalement? motif;

  /// Signalements en attente sur la même cible : un contenu signalé vingt fois se voit.
  final int nombre;
  final DateTime cree;
  final String? precisions;

  /// L'avis le plus sévère des analyseurs automatiques (`REVIEW`, `BLOCK`), s'il y en a.
  /// Un avis, pas une décision : c'est un humain qui tranche (règle 4.6).
  final String? preTri;

  /// Vient de l'analyse à la publication, pas d'une personne (R42 du serveur).
  final bool automatique;
  final Apercu apercu;

  bool get urgent => motif == MotifSignalement.miseEnDangerDUnEnfant;

  /// Ce qu'une sanction peut viser. Un duel oppose deux personnes : le serveur ne saurait
  /// laquelle suspendre, on ne le propose donc pas.
  bool get visableParUneSanction =>
      typeDeCible != 'DUEL' && typeDeCible != 'EVENT';

  factory SignalementEnFile.fromJson(Map<String, dynamic> json) {
    final analyses = ((json['autoModeration'] as List?) ?? const [])
        .map((e) => (e as Map<String, dynamic>)['decision'] as String)
        .toList();
    return SignalementEnFile(
      id: json['id'] as String,
      typeDeCible: json['targetType'] as String,
      cibleId: json['targetId'] as String,
      motif: MotifSignalement.values
          .where((m) => m.code == json['reason'])
          .firstOrNull,
      nombre: (json['reportCount'] as num?)?.toInt() ?? 1,
      cree: DateTime.parse(json['createdAt'] as String),
      precisions: json['details'] as String?,
      preTri: analyses.contains('BLOCK')
          ? 'BLOCK'
          : analyses.contains('REVIEW')
              ? 'REVIEW'
              : null,
      automatique: json['automatic'] as bool? ?? false,
      apercu: json['preview'] == null
          ? const Apercu(existe: true)
          : Apercu.fromJson(json['preview'] as Map<String, dynamic>),
    );
  }

  /// Exige [AppUser.fragment] et [FeedVideo.fragment].
  static const String fragment = '''
fragment QueueReport on Report {
  id
  targetType
  targetId
  reason
  details
  reportCount
  automatic
  createdAt
  autoModeration { decision }
  preview {
    exists
    text
    author { ...UserBase }
    imageUrl
    video { ...VideoCard }
    status
  }
}
''';
}

/// Ce qui a été signalé, tel que le serveur le montre au modérateur.
class Apercu {
  const Apercu({
    required this.existe,
    this.texte,
    this.auteur,
    this.image,
    this.video,
    this.statut,
  });

  /// Faux si le contenu a été supprimé depuis.
  final bool existe;
  final String? texte;
  final AppUser? auteur;
  final String? image;
  final FeedVideo? video;
  final String? statut;

  factory Apercu.fromJson(Map<String, dynamic> json) => Apercu(
        existe: json['exists'] as bool? ?? true,
        texte: json['text'] as String?,
        auteur: json['author'] == null
            ? null
            : AppUser.fromJson(json['author'] as Map<String, dynamic>),
        image: json['imageUrl'] as String?,
        video: json['video'] == null
            ? null
            : FeedVideo.fromJson(json['video'] as Map<String, dynamic>),
        statut: json['status'] as String?,
      );
}

/// Les décisions possibles : `ModerationAction` du serveur.
enum Decision {
  aucune('NO_ACTION', false),
  masquer('HIDE_CONTENT', false),
  retirer('REMOVE_CONTENT', false),
  suspendre('SUSPEND_USER', true),
  bannir('BAN_USER', true);

  const Decision(this.code, this.visePersonne);

  final String code;

  String get libelle => switch (this) {
        aucune => textes.moderationDecisionNone,
        masquer => textes.moderationDecisionHide,
        retirer => textes.moderationDecisionRemove,
        suspendre => textes.moderationDecisionSuspend,
        bannir => textes.moderationDecisionBan,
      };

  String get effet => switch (this) {
        aucune => textes.moderationDecisionNoneEffect,
        masquer => textes.moderationDecisionHideEffect,
        retirer => textes.moderationDecisionRemoveEffect,
        suspendre => textes.moderationDecisionSuspendEffect,
        bannir => textes.moderationDecisionBanEffect,
      };

  /// Vise une personne et non un contenu : exige une note, côté serveur comme ici.
  final bool visePersonne;
}
