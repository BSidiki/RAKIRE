import '../../../core/domain/user.dart';
import '../../gifts/domain/gift.dart';

/// Un direct, tel que le serveur l'expose.
class Direct {
  const Direct({
    required this.id,
    required this.hote,
    required this.statut,
    this.titre,
    this.adresseDeLecture,
    this.spectateurs = 0,
    this.debut,
  });

  final String id;
  final AppUser hote;
  final String? titre;

  /// `SCHEDULED`, `LIVE`, `ENDED` ou `TERMINATED`.
  final String statut;

  /// L'adresse HLS ; nulle tant que l'image de l'hôte n'est pas arrivée.
  final String? adresseDeLecture;
  final int spectateurs;
  final DateTime? debut;

  bool get enDirect => statut == 'LIVE';

  static const String fragment = '''
fragment LiveCard on LiveStream {
  id title status playbackUrl viewerCount startedAt
  host { ...UserBase }
}
''';

  factory Direct.fromJson(Map<String, dynamic> json) => Direct(
        id: json['id'] as String,
        hote: AppUser.fromJson(json['host'] as Map<String, dynamic>),
        titre: json['title'] as String?,
        statut: json['status'] as String,
        adresseDeLecture: json['playbackUrl'] as String?,
        spectateurs: (json['viewerCount'] as num?)?.toInt() ?? 0,
        debut: json['startedAt'] == null ? null : DateTime.parse(json['startedAt'] as String),
      );
}

/// Ce que le serveur rend, une seule fois, à l'ouverture d'un direct.
class OuvertureDeDirect {
  const OuvertureDeDirect({required this.direct, required this.adresse, required this.cle});

  final Direct direct;

  /// `rtmp://…/live/{id}` : l'adresse propre à ce direct.
  final String adresse;

  /// La clé de diffusion. Montrée une seule fois : le serveur n'en garde que le condensat.
  final String cle;

  /// L'adresse complète de publication, clé comprise : `rtmp://…/live/{id}?key={clé}`.
  String get adresseDePublication => '$adresse?key=${Uri.encodeQueryComponent(cle)}';

  /// Découpage attendu par les logiciels de diffusion (OBS…) : une racine, et
  /// une « clé de flux » ajoutée derrière elle — ici `{id}?key={clé}`, pour que la clé
  /// voyage à part du chemin, qui est public.
  (String racine, String cleDeFlux) get rtmp {
    final i = adresse.lastIndexOf('/');
    return (adresse.substring(0, i), '${adresse.substring(i + 1)}?key=${Uri.encodeQueryComponent(cle)}');
  }
}

/// Un événement du direct, reçu en temps réel.
sealed class ActiviteDeDirect {
  const ActiviteDeDirect();
}

class MessageDuChat extends ActiviteDeDirect {
  const MessageDuChat({required this.id, required this.auteur, required this.contenu});

  final String id;
  final AppUser auteur;
  final String contenu;
}

class CadeauDuDirect extends ActiviteDeDirect {
  const CadeauDuDirect({required this.id, required this.expediteur, required this.cadeau, required this.quantite});

  final String id;
  final AppUser expediteur;
  final Cadeau cadeau;
  final int quantite;
}

class Spectateurs extends ActiviteDeDirect {
  const Spectateurs(this.nombre);

  final int nombre;
}

class FinDuDirect extends ActiviteDeDirect {
  const FinDuDirect();
}

/// Les règles du chat, identiques au serveur.
class ChatRules {
  const ChatRules._();

  static const int longueurMax = 300;

  /// Messages gardés à l'écran : un direct va vite, et une liste qui grandit sans fin
  /// ferait ramer les petits téléphones.
  static const int gardes = 80;
}
