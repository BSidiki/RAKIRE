import '../../feed/domain/video.dart';

/// Une vidéo disponible sans réseau.
///
/// On garde la réponse du serveur telle quelle ([donnees]) plutôt qu'un modèle à nous : la
/// même classe [FeedVideo] l'affiche en ligne et hors-ligne, et rien n'est à maintenir en
/// double.
class OfflineVideo {
  const OfflineVideo({
    required this.id,
    required this.donnees,
    required this.fichier,
    required this.tailleOctets,
    required this.telechargeeLe,
    this.miniature,
  });

  final String id;
  final Map<String, dynamic> donnees;

  /// Nom du fichier vidéo dans le dossier hors-ligne (pas un chemin absolu : le dossier de
  /// l'application peut changer d'emplacement d'une installation à l'autre sur iOS).
  final String fichier;
  final String? miniature;
  final int tailleOctets;
  final DateTime telechargeeLe;

  FeedVideo get video => FeedVideo.fromJson(donnees);

  Map<String, dynamic> toJson() => {
        'id': id,
        'donnees': donnees,
        'fichier': fichier,
        'miniature': miniature,
        'tailleOctets': tailleOctets,
        'telechargeeLe': telechargeeLe.toIso8601String(),
      };

  factory OfflineVideo.fromJson(Map<String, dynamic> json) => OfflineVideo(
        id: json['id'] as String,
        donnees: (json['donnees'] as Map).cast<String, dynamic>(),
        fichier: json['fichier'] as String,
        miniature: json['miniature'] as String?,
        tailleOctets: (json['tailleOctets'] as num).toInt(),
        telechargeeLe: DateTime.parse(json['telechargeeLe'] as String),
      );
}

/// Ce que l'utilisateur a choisi, et où en est le préchargement.
class OfflineReglages {
  const OfflineReglages({
    this.budgetOctets = 0,
    this.dernierRenouvellement,
    this.invitationVue = false,
  });

  /// 0 : désactivé. C'est la valeur par défaut — occuper de l'espace sur le téléphone de
  /// quelqu'un se demande.
  final int budgetOctets;
  final DateTime? dernierRenouvellement;

  /// L'invitation à activer le préchargement n'est montrée qu'une fois.
  final bool invitationVue;

  bool get actif => budgetOctets > 0;

  OfflineReglages copyWith({
    int? budgetOctets,
    DateTime? dernierRenouvellement,
    bool? invitationVue,
  }) =>
      OfflineReglages(
        budgetOctets: budgetOctets ?? this.budgetOctets,
        dernierRenouvellement: dernierRenouvellement ?? this.dernierRenouvellement,
        invitationVue: invitationVue ?? this.invitationVue,
      );

  Map<String, dynamic> toJson() => {
        'budgetOctets': budgetOctets,
        'dernierRenouvellement': dernierRenouvellement?.toIso8601String(),
        'invitationVue': invitationVue,
      };

  factory OfflineReglages.fromJson(Map<String, dynamic> json) => OfflineReglages(
        budgetOctets: (json['budgetOctets'] as num?)?.toInt() ?? 0,
        dernierRenouvellement: json['dernierRenouvellement'] == null
            ? null
            : DateTime.parse(json['dernierRenouvellement'] as String),
        invitationVue: json['invitationVue'] as bool? ?? false,
      );
}
