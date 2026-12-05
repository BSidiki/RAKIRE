import 'dart:async';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../data/upload_api.dart';
import '../domain/upload_ticket.dart';
import '../../../l10n/l10n.dart';

/// Où en est la publication.
enum PublishStep {
  /// Rien n'est encore choisi.
  repos,

  /// Une vidéo est sélectionnée, en attente de légende.
  prete,

  /// La vidéo est réencodée pour tenir dans la limite du serveur.
  compression,

  /// Le fichier part vers le stockage.
  envoi,

  /// Le serveur enregistre la vidéo.
  creation,

  /// Le serveur transcode et modère.
  traitement,

  /// La vidéo est en ligne.
  publiee,

  /// Refusée : [PublishState.motifDeRefus] dit pourquoi.
  refusee,

  /// Le suivi s'est interrompu avant la fin du traitement. La vidéo est chez le serveur,
  /// mais on ignore encore si elle sera publiée : on le dit, sans rien affirmer.
  enPreparation,
}

class PublishState {
  const PublishState({
    this.etape = PublishStep.repos,
    this.fichier,
    this.tailleOctets = 0,
    this.progression = 0,
    this.videoId,
    this.erreur,
    this.motifDeRefus,
  });

  final PublishStep etape;
  final File? fichier;
  final int tailleOctets;

  /// Entre 0 et 1, pendant l'envoi seulement.
  final double progression;

  final String? videoId;
  final String? erreur;

  /// Code `VideoRejectionReason` du serveur, quand la vidéo est refusée.
  final String? motifDeRefus;

  bool get occupe =>
      etape == PublishStep.compression ||
      etape == PublishStep.envoi ||
      etape == PublishStep.creation ||
      etape == PublishStep.traitement;

  /// Vrai quand le fichier devra être réencodé avant de partir.
  bool get seraCompresse => tailleOctets > VideoUploadRules.maxSizeBytes;

  PublishState copyWith({
    PublishStep? etape,
    File? fichier,
    int? tailleOctets,
    double? progression,
    String? videoId,
    String? erreur,
    bool effacerErreur = false,
    String? motifDeRefus,
  }) =>
      PublishState(
        etape: etape ?? this.etape,
        fichier: fichier ?? this.fichier,
        tailleOctets: tailleOctets ?? this.tailleOctets,
        progression: progression ?? this.progression,
        videoId: videoId ?? this.videoId,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
        motifDeRefus: motifDeRefus ?? this.motifDeRefus,
      );
}

/// Orchestre la publication d'une vidéo, en quatre temps.
///
/// Le découpage vient du serveur et n'est pas négociable : on demande un lien signé, on
/// dépose le fichier **directement** sur le stockage, on crée la vidéo avec la clé
/// obtenue, puis on attend que le transcodage et la modération aboutissent.
///
/// Rien n'est envoyé avant d'avoir vérifié la taille localement : faire monter quarante
/// mégaoctets à quelqu'un pour lui répondre « trop volumineux » serait dépenser son
/// forfait pour rien.
class PublishController extends Notifier<PublishState> {
  @override
  PublishState build() {
    ref.onDispose(() => _suivi?.cancel());
    return const PublishState();
  }

  StreamSubscription<PublishedVideo>? _suivi;

  UploadApi get _api => ref.read(uploadApiProvider);

  /// Retient le fichier choisi et vérifie tout de suite s'il est acceptable.
  ///
  /// La durée est vérifiée **ici**, avant tout envoi : le sélecteur de la galerie n'impose
  /// aucune limite, et une vidéo trop longue partait entière pour être refusée à
  /// l'arrivée — un forfait dépensé pour rien, et un refus dont personne n'était prévenu.
  Future<void> choisir(File fichier) async {
    final taille = await fichier.length();
    final duree = await ref.read(videoShrinkerProvider).duree(fichier);
    if (!ref.mounted) return;

    if (duree != null && duree > VideoUploadRules.dureeMax) {
      state = PublishState(
        erreur: textes.publishTooLong(VideoUploadRules.duree(duree),
            VideoUploadRules.duree(VideoUploadRules.dureeMax)),
      );
      return;
    }

    state = PublishState(
      etape: PublishStep.prete,
      fichier: fichier,
      tailleOctets: taille,
    );
  }

  void annuler() {
    _suivi?.cancel();
    _suivi = null;
    if (state.etape == PublishStep.compression) {
      ref.read(videoShrinkerProvider).annuler();
    }
    state = const PublishState();
  }

  /// Envoie puis publie.
  Future<void> publier({String? legende, List<String> hashtags = const []}) async {
    final fichier = state.fichier;
    if (fichier == null || state.occupe) {
      return;
    }

    final contentType = VideoUploadRules.typeDepuisChemin(fichier.path);
    if (contentType == null) {
      state = state.copyWith(erreur: ApiError('UPLOAD_TYPE_NOT_ALLOWED').message);
      return;
    }
    state = state.copyWith(
        etape: PublishStep.compression, progression: 0, effacerErreur: true);

    try {
      // Réencodage d'abord : la taille annoncée au serveur doit être celle du fichier
      // réellement envoyé, puisqu'elle est signée dans l'URL.
      final reduite = await ref.read(videoShrinkerProvider).reduire(
            fichier,
            cibleOctets: VideoUploadRules.maxSizeBytes,
            progression: (avancement) {
              if (ref.mounted) {
                state = state.copyWith(progression: avancement);
              }
            },
          );
      if (!ref.mounted) return;

      final aEnvoyer = reduite.fichier;
      final taille = await aEnvoyer.length();
      if (!ref.mounted) return;

      state = state.copyWith(etape: PublishStep.envoi, progression: 0);

      final ticket = await _api.demanderUnLien(
        contentType: contentType,
        sizeBytes: taille,
      );
      if (!ref.mounted) return;

      await ref.read(fileUploaderProvider).envoyer(
            fichier: aEnvoyer,
            url: ticket.uploadUrl,
            contentType: contentType,
            progression: (avancement) {
              if (ref.mounted) {
                state = state.copyWith(progression: avancement);
              }
            },
          );
      if (!ref.mounted) return;

      state = state.copyWith(etape: PublishStep.creation, progression: 1);

      final creee = await _api.creer(
        objectKey: ticket.objectKey,
        caption: legende,
        hashtags: hashtags,
      );
      if (!ref.mounted) return;

      state = state.copyWith(
          etape: PublishStep.traitement, videoId: creee.video.id);

      // La copie réencodée ne sert plus : la vidéo est chez le serveur. L'originale, elle,
      // n'a jamais été touchée.
      if (reduite.reencode) {
        await ref.read(videoShrinkerProvider).nettoyer();
      }

      _suivreLeTraitement(creee.video.id);
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(etape: PublishStep.prete, erreur: e.message);
    }
  }

  /// Attend la fin du transcodage et de la modération.
  ///
  /// Un échec de l'abonnement ne fait pas échouer la publication : la vidéo est déjà chez
  /// le serveur, qui la traitera de toute façon. Mais il ne vaut **pas** publication :
  /// l'application annonçait « en ligne » une vidéo que le serveur avait refusée. On dit
  /// seulement qu'elle est en préparation, et où la retrouver.
  void _suivreLeTraitement(String videoId) {
    _suivi?.cancel();
    void interrompu() {
      if (!ref.mounted || state.etape != PublishStep.traitement) return;
      state = state.copyWith(etape: PublishStep.enPreparation);
    }

    _suivi = _api.suivreLeStatut(videoId).listen(
      (etat) {
        if (!ref.mounted) return;
        if (etat.estPubliee) {
          state = state.copyWith(etape: PublishStep.publiee);
        } else if (etat.estRefusee) {
          state = state.copyWith(etape: PublishStep.refusee, motifDeRefus: etat.motifDeRefus);
        }
      },
      onError: (_) => interrompu(),
      onDone: interrompu,
    );
  }
}

final publishControllerProvider =
    NotifierProvider<PublishController, PublishState>(PublishController.new);
