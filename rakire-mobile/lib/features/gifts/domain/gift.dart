import '../../../l10n/l10n.dart';

/// Un cadeau du catalogue.
///
/// L'icône est **embarquée** : un emoji choisi par le [code] du cadeau, sans rien
/// télécharger à l'ouverture du catalogue — sur un forfait payé au mégaoctet, dix images
/// par ouverture se paieraient. Un cadeau ajouté au serveur après cette version, au code
/// inconnu, retombe sur son image ([iconUrl]).
class Cadeau {
  const Cadeau({
    required this.id,
    required this.nom,
    required this.code,
    required this.iconUrl,
    required this.categorie,
    required this.prix,
  });

  final String id;

  /// Le nom tel que le serveur le connaît, en français ; [libelle] le traduit s'il peut.
  final String nom;
  final String code;
  final String iconUrl;

  /// `STANDARD` ou `RAKIRE` (cadeaux de réconciliation, après un duel).
  final String categorie;

  /// En pièces.
  final int prix;

  bool get reconciliation => categorie == 'RAKIRE';

  static const Map<String, String> _emojis = {
    'coeur': '❤️',
    'bissap': '🌺',
    'zoom-koom': '🥤',
    'riz-gras': '🍛',
    'balafon': '🎶',
    'djembe': '🪘',
    'faso-dan-fani': '🧵',
    'etalon': '🐎',
    'kola': '🌰',
    'main-tendue': '🤝',
  };

  /// L'emoji embarqué, ou `null` pour un cadeau que cette version ne connaît pas.
  String? get emoji => _emojis[code];

  /// Le nom dans la langue de l'application ; celui du serveur pour un cadeau inconnu.
  String get libelle => switch (code) {
        'coeur' => textes.giftNameHeart,
        'bissap' => textes.giftNameBissap,
        'zoom-koom' => textes.giftNameZoomKoom,
        'riz-gras' => textes.giftNameRizGras,
        'balafon' => textes.giftNameBalafon,
        'djembe' => textes.giftNameDjembe,
        'faso-dan-fani' => textes.giftNameFasoDanFani,
        'etalon' => textes.giftNameEtalon,
        'kola' => textes.giftNameKola,
        'main-tendue' => textes.giftNameHandshake,
        _ => nom,
      };

  static const String fields = 'id name code iconUrl category coinCost';

  factory Cadeau.fromJson(Map<String, dynamic> json) => Cadeau(
        id: json['id'] as String,
        nom: json['name'] as String,
        code: json['code'] as String,
        iconUrl: json['iconUrl'] as String,
        categorie: json['category'] as String,
        prix: (json['coinCost'] as num).toInt(),
      );
}

/// Où le cadeau est offert : la vidéo, le direct ou le duel du destinataire. Le serveur
/// vérifie que le contexte désigne bien le destinataire.
class ContexteDuCadeau {
  const ContexteDuCadeau({required this.destinataireId, this.videoId, this.liveId, this.duelId});

  final String destinataireId;
  final String? videoId;
  final String? liveId;
  final String? duelId;
}
