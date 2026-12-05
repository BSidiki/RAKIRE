import 'dart:io';

import 'package:video_compress/video_compress.dart';

import '../../../core/errors/api_error.dart';

/// Le résultat d'une réduction.
class ShrinkResult {
  const ShrinkResult({required this.fichier, required this.reencode});

  final File fichier;

  /// Faux quand l'original tenait déjà : rien n'a été réencodé.
  final bool reencode;
}

/// Réduit une vidéo pour qu'elle tienne dans ce que le serveur accepte.
///
/// Interface séparée de son implémentation pour deux raisons : la logique de publication
/// se teste sans lancer de transcodage, et la bibliothèque employée est de celles qu'on
/// peut avoir à remplacer — rien d'autre dans l'application ne la connaît.
abstract interface class VideoShrinker {
  /// Rend un fichier dont la taille est sous [cibleOctets].
  ///
  /// [progression] reçoit une valeur entre 0 et 1. Réencoder une vidéo sur un téléphone
  /// modeste prend des dizaines de secondes : sans retour visible, l'utilisateur croit
  /// l'application bloquée.
  Future<ShrinkResult> reduire(
    File source, {
    required int cibleOctets,
    void Function(double)? progression,
  });

  Future<void> annuler();

  /// La durée de la vidéo, lue dans le fichier ; `null` si elle n'a pas pu être lue.
  Future<Duration?> duree(File source);

  /// Supprime les fichiers intermédiaires. À n'appeler qu'une fois l'envoi terminé.
  Future<void> nettoyer();
}

/// Réduction par réencodage, sur le téléphone.
class PluginVideoShrinker implements VideoShrinker {
  const PluginVideoShrinker();

  /// Les paliers essayés, du plus beau au plus léger.
  ///
  /// On s'arrête au premier qui tient. Chaque passe supplémentaire coûte une minute de
  /// processeur et de batterie : mieux vaut deux tentatives que cinq, quitte à livrer une
  /// image un peu moins fine.
  static const List<VideoQuality> _paliers = [
    VideoQuality.Res1280x720Quality,
    VideoQuality.Res960x540Quality,
  ];

  @override
  Future<ShrinkResult> reduire(
    File source, {
    required int cibleOctets,
    void Function(double)? progression,
  }) async {
    // Un fichier qui tient déjà n'est pas réencodé. Le refaire dégraderait l'image pour
    // rien, en consommant du temps et de la batterie.
    if (await source.length() <= cibleOctets) {
      return ShrinkResult(fichier: source, reencode: false);
    }

    final abonnement =
        VideoCompress.compressProgress$.subscribe((pourcentage) {
      progression?.call((pourcentage / 100).clamp(0.0, 1.0));
    });

    try {
      for (final palier in _paliers) {
        final resultat = await VideoCompress.compressVideo(
          source.path,
          quality: palier,
          // Jamais : ce fichier est la vidéo de l'utilisateur, dans sa galerie.
          deleteOrigin: false,
          includeAudio: true,
        );

        if (resultat == null || resultat.isCancel == true) {
          throw ApiError('UPLOAD_CANCELLED');
        }

        final reduite = File(resultat.path!);
        if (await reduite.length() <= cibleOctets) {
          return ShrinkResult(fichier: reduite, reencode: true);
        }
      }

      // Même au palier le plus bas, la vidéo reste trop lourde : elle est simplement trop
      // longue. Le dire clairement vaut mieux qu'un troisième réencodage.
      throw ApiError('UPLOAD_TOO_LARGE');
    } on ApiError {
      rethrow;
    } catch (e) {
      throw ApiError('COMPRESSION_FAILED', serverMessage: e.toString());
    } finally {
      abonnement.unsubscribe();
    }
  }

  @override
  Future<void> annuler() => VideoCompress.cancelCompression();

  @override
  Future<Duration?> duree(File source) async {
    try {
      final ms = (await VideoCompress.getMediaInfo(source.path)).duration;
      return ms == null || ms <= 0 ? null : Duration(milliseconds: ms.round());
    } catch (_) {
      // Durée illisible ici : le serveur la vérifiera, et dira pourquoi s'il refuse.
      return null;
    }
  }

  @override
  Future<void> nettoyer() async {
    try {
      await VideoCompress.deleteAllCache();
    } catch (_) {
      // Du cache non nettoyé n'empêche rien : le système le récupérera.
    }
  }
}
