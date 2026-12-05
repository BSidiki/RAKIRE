import '../../../l10n/l10n.dart';

/// Ce qu'on peut signaler : `TargetType` du serveur.
enum TypeDeCible {
  video('VIDEO'),
  commentaire('COMMENT'),
  compte('USER'),
  son('SOUND'),
  duel('DUEL'),
  message('MESSAGE'),
  live('LIVE');

  const TypeDeCible(this.code);

  final String code;

  /// « Signaler cette vidéo » : la phrase entière, que chaque langue accorde à sa façon.
  String get titre => switch (this) {
        video => textes.reportTitleVideo,
        commentaire => textes.reportTitleComment,
        compte => textes.reportTitleUser,
        son => textes.reportTitleSound,
        duel => textes.reportTitleDuel,
        message => textes.reportTitleMessage,
        live => textes.reportTitleLive,
      };
}

class CibleSignalement {
  const CibleSignalement(this.type, this.id);

  final TypeDeCible type;
  final String id;
}

/// Les motifs de signalement : `ReportReason` du serveur.
///
/// L'ordre est voulu. La mise en danger d'un enfant vient en premier : le serveur la traite
/// avant tout le reste, et personne ne doit avoir à la chercher. Harcèlement et haine
/// suivent, parce que c'est là que la rakiré peut déraper : une taquinerie hors d'un duel
/// accepté, ou visant un groupe non allié, est un contenu offensant (règle 4.1).
enum MotifSignalement {
  miseEnDangerDUnEnfant('CHILD_SAFETY'),
  harcelement('HARASSMENT'),
  haine('HATE'),
  violence('VIOLENCE'),
  nudite('NUDITY'),
  arnaque('SCAM'),
  spam('SPAM'),
  droitsDAuteur('COPYRIGHT'),
  autre('OTHER');

  const MotifSignalement(this.code);

  final String code;

  String get libelle => switch (this) {
        miseEnDangerDUnEnfant => textes.reportReasonChildSafety,
        harcelement => textes.reportReasonHarassment,
        haine => textes.reportReasonHate,
        violence => textes.reportReasonViolence,
        nudite => textes.reportReasonNudity,
        arnaque => textes.reportReasonScam,
        spam => textes.reportReasonSpam,
        droitsDAuteur => textes.reportReasonCopyright,
        autre => textes.reportReasonOther,
      };

  String get explication => switch (this) {
        miseEnDangerDUnEnfant => textes.reportReasonChildSafetyDetail,
        harcelement => textes.reportReasonHarassmentDetail,
        haine => textes.reportReasonHateDetail,
        violence => textes.reportReasonViolenceDetail,
        nudite => textes.reportReasonNudityDetail,
        arnaque => textes.reportReasonScamDetail,
        spam => textes.reportReasonSpamDetail,
        droitsDAuteur => textes.reportReasonCopyrightDetail,
        autre => textes.reportReasonOtherDetail,
      };
}

/// Longueur maximale des précisions, comme côté serveur.
const int precisionsMax = 500;
