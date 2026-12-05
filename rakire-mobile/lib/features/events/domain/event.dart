import '../../../core/domain/user.dart';
import '../../feed/domain/video.dart';
import '../../../l10n/l10n.dart';

/// `EventStatus` du serveur.
enum StatutEvenement { brouillon, publie, annule, termine, inconnu }

StatutEvenement _statut(String? valeur) => switch (valeur) {
      'DRAFT' => StatutEvenement.brouillon,
      'PUBLISHED' => StatutEvenement.publie,
      'CANCELLED' => StatutEvenement.annule,
      'ENDED' => StatutEvenement.termine,
      _ => StatutEvenement.inconnu,
    };

/// Un tarif : « Entrée », « VIP »…
class Tarif {
  const Tarif({
    required this.id,
    required this.nom,
    required this.prixXof,
    required this.restantes,
  });

  final String id;
  final String nom;

  /// En francs CFA, entier : pas de centimes (règle 4.3 du serveur).
  final int prixXof;
  final int restantes;

  bool get complet => restantes <= 0;

  factory Tarif.fromJson(Map<String, dynamic> json) => Tarif(
        id: json['id'] as String,
        nom: json['name'] as String,
        prixXof: (json['priceXof'] as num).toInt(),
        restantes: (json['remaining'] as num?)?.toInt() ?? 0,
      );
}

/// Un événement : concert, match, soirée…
class Evenement {
  const Evenement({
    required this.id,
    required this.organisateur,
    required this.titre,
    required this.lieu,
    required this.villeId,
    required this.ville,
    required this.debut,
    required this.statut,
    this.description,
    this.affiche,
    this.fin,
    this.tarifs = const [],
    this.videos = const [],
  });

  final String id;
  final AppUser organisateur;
  final String titre;
  final String? description;
  final String lieu;
  final String villeId;
  final String ville;
  final String? affiche;
  final DateTime debut;
  final DateTime? fin;
  final StatutEvenement statut;
  final List<Tarif> tarifs;

  /// Les vidéos qui en font la promotion, sur la fiche seulement.
  final List<FeedVideo> videos;

  /// « à partir de 2 000 F CFA » : le tarif le moins cher.
  int? get prixMinimum => tarifs.isEmpty
      ? null
      : tarifs.map((t) => t.prixXof).reduce((a, b) => a < b ? a : b);

  bool get complet => tarifs.isNotEmpty && tarifs.every((t) => t.complet);

  factory Evenement.fromJson(Map<String, dynamic> json) {
    final ville = json['city'] as Map<String, dynamic>;
    final fin = json['endsAt'] as String?;
    final videos = json['videos'] as Map<String, dynamic>?;
    return Evenement(
      id: json['id'] as String,
      organisateur: AppUser.fromJson(json['organizer'] as Map<String, dynamic>),
      titre: json['title'] as String,
      description: json['description'] as String?,
      lieu: json['venue'] as String,
      villeId: ville['id'] as String,
      ville: ville['name'] as String,
      affiche: json['coverUrl'] as String?,
      debut: DateTime.parse(json['startsAt'] as String),
      fin: fin == null ? null : DateTime.parse(fin),
      statut: _statut(json['status'] as String?),
      tarifs: ((json['ticketTypes'] as List?) ?? const [])
          .map((e) => Tarif.fromJson(e as Map<String, dynamic>))
          .toList(),
      videos: ((videos?['items'] as List?) ?? const [])
          .map((e) => FeedVideo.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  /// Exige [AppUser.fragment].
  static const String fragment = '''
fragment EventCard on Event {
  id
  organizer { ...UserBase }
  title
  description
  venue
  city { id name }
  coverUrl
  startsAt
  endsAt
  status
  ticketTypes { id name priceXof remaining }
}
''';
}

/// Un tarif saisi dans le formulaire de création.
class TarifSaisi {
  const TarifSaisi({required this.nom, required this.prixXof, required this.quantite});

  final String nom;
  final int prixXof;
  final int quantite;

  Map<String, dynamic> toJson() =>
      {'name': nom.trim(), 'priceXof': prixXof, 'quantity': quantite};
}

/// Limites du serveur, reprises pour prévenir avant l'envoi.
class ReglesEvenement {
  const ReglesEvenement._();

  static const int titreMax = 150;
  static const int lieuMax = 200;
  static const int tarifsMax = 10;
}

/// Vérifie un brouillon avant l'envoi, avec les mêmes règles que le serveur.
///
/// @return le premier problème à corriger, ou `null` si tout est bon. Le serveur revérifie :
/// ceci évite seulement un aller-retour, payé en données, pour une faute évidente.
String? verifierBrouillon({
  required String titre,
  required String lieu,
  required String? villeId,
  required DateTime? debut,
  DateTime? fin,
  required List<TarifSaisi> tarifs,
  DateTime? maintenant,
}) {
  if (titre.trim().isEmpty) return textes.eventTitleRequired;
  if (titre.trim().length > ReglesEvenement.titreMax) {
    return textes.eventTitleTooLong(ReglesEvenement.titreMax);
  }
  if (lieu.trim().isEmpty) return textes.eventVenueRequired;
  if (lieu.trim().length > ReglesEvenement.lieuMax) {
    return textes.eventVenueTooLong(ReglesEvenement.lieuMax);
  }
  if (villeId == null) return textes.eventCityRequired;
  if (debut == null) return textes.eventStartRequired;
  if (!debut.isAfter(maintenant ?? DateTime.now())) {
    return textes.eventStartInPast;
  }
  if (fin != null && fin.isBefore(debut)) return textes.eventEndBeforeStart;
  if (tarifs.isEmpty) return textes.eventTicketRequired;
  if (tarifs.length > ReglesEvenement.tarifsMax) {
    return textes.eventTooManyTickets(ReglesEvenement.tarifsMax);
  }
  for (final t in tarifs) {
    if (t.nom.trim().isEmpty) return textes.eventTicketNameRequired;
    // La saisie n'accepte que des chiffres : un prix « négatif » est un champ laissé vide.
    if (t.prixXof < 0) return textes.eventTicketPriceRequired;
    if (t.quantite <= 0) return textes.eventTicketQuantityRequired;
  }
  return null;
}
