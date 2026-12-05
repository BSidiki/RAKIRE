import '../../../l10n/l10n.dart';

/// L'autorisation d'envoyer un fichier, délivrée par le serveur.
///
/// C'est le serveur qui fabrique la clé d'objet, jamais l'application : elle contient
/// l'identifiant du propriétaire, ce qui rend la vérification d'appartenance immédiate
/// côté serveur. L'application ne fait que la reporter dans la mutation de création.
class UploadTicket {
  const UploadTicket({
    required this.uploadUrl,
    required this.objectKey,
    required this.expiresAt,
    required this.maxSizeBytes,
  });

  /// URL signée, valable quelques minutes, vers laquelle le fichier part **directement**.
  /// Il ne transite jamais par l'API : c'est ce qui permet d'envoyer une vidéo sans
  /// saturer le serveur.
  final String uploadUrl;

  final String objectKey;
  final DateTime expiresAt;

  /// Taille exacte signée dans l'URL. Le stockage refusera tout autre volume.
  final int maxSizeBytes;

  factory UploadTicket.fromJson(Map<String, dynamic> json) => UploadTicket(
        uploadUrl: json['uploadUrl'] as String,
        objectKey: json['objectKey'] as String,
        expiresAt: DateTime.parse(json['expiresAt'] as String),
        maxSizeBytes: (json['maxSizeBytes'] as num).toInt(),
      );
}

/// Ce que le serveur accepte pour une vidéo.
///
/// Recopié de sa configuration pour pouvoir refuser un fichier **avant** de consommer le
/// forfait de l'utilisateur : lui faire envoyer 40 Mo pour recevoir un refus serait lui
/// prendre son argent pour rien.
class VideoUploadRules {
  const VideoUploadRules._();

  /// 25 Mo, au-delà l'envoi ne tient pas dans la validité du lien sur un réseau mobile.
  static const int maxSizeBytes = 25 * 1024 * 1024;

  static const List<String> typesAcceptes = ['video/mp4', 'video/quicktime'];

  /// Durée maximale d'une vidéo : **la même que le serveur** (`app.media.max-duration`).
  ///
  /// Vérifiée au choix de la vidéo, galerie comprise, avant le moindre octet envoyé. Sans
  /// cela, une vidéo de quatre minutes partait entière — 17 Mo de forfait — pour être
  /// refusée à l'arrivée. L'ancienne limite d'une minute servait de borne à la taille,
  /// faute de compression dans l'application ; la compression existe désormais.
  static const Duration dureeMax = Duration(minutes: 3);

  /// « 3 min », « 1 min 30 », « 45 s ».
  static String duree(Duration d) {
    final m = d.inMinutes;
    final s = d.inSeconds % 60;
    if (m == 0) return textes.durationSeconds(s);
    return s == 0
        ? textes.durationMinutes(m)
        : textes.durationMinutesSeconds(m, s.toString().padLeft(2, '0'));
  }

  /// Pourquoi le serveur a refusé une vidéo, d'après le code `VideoRejectionReason`.
  ///
  /// Un code inconnu (serveur plus récent que l'application) retombe sur un message
  /// générique plutôt que sur un écran vide.
  static String motifDeRefus(String? code) => switch (code) {
        'TOO_LONG' => textes.rejectionTooLong(duree(dureeMax)),
        'NO_VIDEO_STREAM' => textes.rejectionNoVideoStream,
        'UNREADABLE' => textes.rejectionUnreadable,
        'PROCESSING_FAILED' => textes.rejectionProcessingFailed,
        _ => textes.rejectionUnknown,
      };

  /// Le type MIME deviné d'après l'extension.
  ///
  /// Le serveur revérifie le format réel de son côté : ce qui est déclaré ici ne prouve
  /// rien, cela sert seulement à demander le bon type de lien signé.
  static String? typeDepuisChemin(String chemin) {
    final minuscule = chemin.toLowerCase();
    if (minuscule.endsWith('.mp4')) return 'video/mp4';
    if (minuscule.endsWith('.mov')) return 'video/quicktime';
    return null;
  }
}
