import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../feed/application/feed_controller.dart';
import '../data/comments_api.dart';
import '../domain/comment.dart';
import '../../../l10n/l10n.dart';

/// L'état de la feuille de commentaires d'une vidéo.
class CommentsState {
  const CommentsState({
    this.commentaires = const [],
    this.cursor,
    this.hasMore = true,
    this.chargement = true,
    this.envoi = false,
    this.erreur,
    this.reponses = const {},
    this.reponsesEnChargement = const {},
    this.aimes = const {},
    this.repondreA,
  });

  final List<VideoComment> commentaires;
  final String? cursor;
  final bool hasMore;
  final bool chargement;
  final bool envoi;
  final String? erreur;

  /// Réponses déjà chargées, par commentaire parent.
  final Map<String, List<VideoComment>> reponses;
  final Set<String> reponsesEnChargement;

  /// Commentaires aimés pendant cette session.
  ///
  /// Le serveur n'offre ni retrait d'un like ni « l'ai-je aimé ? » : l'application se
  /// souvient de ce qu'elle a fait elle-même, pour ne pas proposer un geste qu'elle ne
  /// saurait pas défaire.
  final Set<String> aimes;

  /// Le commentaire auquel on est en train de répondre, s'il y en a un.
  final VideoComment? repondreA;

  CommentsState copyWith({
    List<VideoComment>? commentaires,
    String? cursor,
    bool? hasMore,
    bool? chargement,
    bool? envoi,
    String? erreur,
    bool effacerErreur = false,
    Map<String, List<VideoComment>>? reponses,
    Set<String>? reponsesEnChargement,
    Set<String>? aimes,
    VideoComment? repondreA,
    bool effacerReponse = false,
  }) =>
      CommentsState(
        commentaires: commentaires ?? this.commentaires,
        cursor: cursor ?? this.cursor,
        hasMore: hasMore ?? this.hasMore,
        chargement: chargement ?? this.chargement,
        envoi: envoi ?? this.envoi,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
        reponses: reponses ?? this.reponses,
        reponsesEnChargement: reponsesEnChargement ?? this.reponsesEnChargement,
        aimes: aimes ?? this.aimes,
        repondreA: effacerReponse ? null : (repondreA ?? this.repondreA),
      );
}

/// Les commentaires d'une vidéo : lecture, écriture, réponses, like, suppression.
class CommentsController extends Notifier<CommentsState> {
  CommentsController(this.videoId);

  final String videoId;
  bool _demarre = false;

  @override
  CommentsState build() => const CommentsState();

  CommentsApi get _api => ref.read(commentsApiProvider);

  /// Premier chargement, au plus une fois, déclenché par l'écran après la première image.
  Future<void> demarrer() async {
    if (_demarre) return;
    _demarre = true;
    await _chargerPage(apres: null);
  }

  Future<void> chargerLaSuite() async {
    if (state.chargement || !state.hasMore || state.cursor == null) return;
    await _chargerPage(apres: state.cursor);
  }

  Future<void> _chargerPage({required String? apres}) async {
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final page = await _api.commentaires(videoId, apres: apres);
      if (!ref.mounted) return;
      state = state.copyWith(
        commentaires: apres == null
            ? page.items
            : [...state.commentaires, ...page.items],
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        chargement: false,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Ouvre le fil de réponses d'un commentaire.
  Future<void> chargerReponses(String parentId) async {
    if (state.reponsesEnChargement.contains(parentId)) return;
    state = state.copyWith(
        reponsesEnChargement: {...state.reponsesEnChargement, parentId});
    try {
      final page = await _api.reponses(parentId);
      if (!ref.mounted) return;
      state = state.copyWith(
        reponses: {...state.reponses, parentId: page.items},
        reponsesEnChargement: {...state.reponsesEnChargement}..remove(parentId),
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(
        reponsesEnChargement: {...state.reponsesEnChargement}..remove(parentId),
        erreur: e.message,
      );
    }
  }

  void repondre(VideoComment commentaire) {
    // Deux niveaux seulement : répondre à une réponse, c'est répondre au même fil.
    final parent = commentaire.estUneReponse
        ? state.commentaires.firstWhere((c) => c.id == commentaire.parentId,
            orElse: () => commentaire)
        : commentaire;
    state = state.copyWith(repondreA: parent);
  }

  void annulerReponse() => state = state.copyWith(effacerReponse: true);

  /// Publie un commentaire, ou une réponse si l'on répond à quelqu'un.
  ///
  /// @return vrai si le texte est parti, pour que l'écran vide le champ.
  Future<bool> envoyer(String texte) async {
    final contenu = texte.trim();
    if (contenu.isEmpty || state.envoi) return false;
    if (contenu.length > CommentRules.longueurMax) {
      state = state.copyWith(
          erreur: textes.commentsTooLong(CommentRules.longueurMax));
      return false;
    }

    final parent = state.repondreA;
    state = state.copyWith(envoi: true, effacerErreur: true);
    try {
      final cree = await _api.ajouter(videoId, contenu, parentId: parent?.id);
      if (!ref.mounted) return true;

      if (parent == null) {
        // Le plus récent en tête : c'est l'ordre de la liste, et c'est là qu'on le cherche.
        state = state.copyWith(
            commentaires: [cree, ...state.commentaires], envoi: false);
      } else {
        final existantes = state.reponses[parent.id] ?? const <VideoComment>[];
        state = state.copyWith(
          reponses: {...state.reponses, parent.id: [...existantes, cree]},
          envoi: false,
          effacerReponse: true,
        );
      }
      _ajusterLeCompteur(1);
      return true;
    } on ApiError catch (e) {
      if (!ref.mounted) return false;
      state = state.copyWith(envoi: false, erreur: e.message);
      return false;
    }
  }

  /// Aime un commentaire, une seule fois.
  Future<void> aimer(VideoComment commentaire) async {
    if (state.aimes.contains(commentaire.id)) return;

    // Bascule immédiate : sur un réseau lent, un cœur qui met deux secondes à réagir donne
    // une application cassée. Retour en arrière si le serveur refuse.
    state = state.copyWith(aimes: {...state.aimes, commentaire.id});
    _remplacer(commentaire.copyWith(likeCount: commentaire.likeCount + 1));

    try {
      final aJour = await _api.aimer(commentaire.id);
      if (!ref.mounted) return;
      _remplacer(aJour);
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(
        aimes: {...state.aimes}..remove(commentaire.id),
        erreur: e.message,
      );
      _remplacer(commentaire);
    }
  }

  /// Supprime un commentaire. Le serveur n'accepte que l'auteur du commentaire ou celui de
  /// la vidéo ; l'écran ne propose le geste qu'à eux.
  Future<void> supprimer(VideoComment commentaire) async {
    try {
      await _api.supprimer(commentaire.id);
      if (!ref.mounted) return;
      if (commentaire.estUneReponse) {
        final fil = state.reponses[commentaire.parentId] ?? const <VideoComment>[];
        state = state.copyWith(reponses: {
          ...state.reponses,
          commentaire.parentId!: fil.where((c) => c.id != commentaire.id).toList(),
        });
      } else {
        state = state.copyWith(
          commentaires:
              state.commentaires.where((c) => c.id != commentaire.id).toList(),
        );
      }
      _ajusterLeCompteur(-1);
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(erreur: e.message);
    }
  }

  void _remplacer(VideoComment nouveau) {
    if (nouveau.estUneReponse) {
      final fil = state.reponses[nouveau.parentId];
      if (fil == null) return;
      state = state.copyWith(reponses: {
        ...state.reponses,
        nouveau.parentId!: [for (final c in fil) c.id == nouveau.id ? nouveau : c],
      });
    } else {
      state = state.copyWith(commentaires: [
        for (final c in state.commentaires) c.id == nouveau.id ? nouveau : c
      ]);
    }
  }

  /// Tient à jour le compteur affiché sur la vidéo, dans les deux fils.
  void _ajusterLeCompteur(int delta) {
    for (final fil in [pourToiFeedProvider, abonnementsFeedProvider]) {
      if (ref.exists(fil)) {
        ref.read(fil.notifier).ajusterCommentaires(videoId, delta);
      }
    }
  }
}

/// Une feuille de commentaires par vidéo ouverte, libérée à la fermeture.
final commentsControllerProvider = NotifierProvider.autoDispose
    .family<CommentsController, CommentsState, String>(CommentsController.new);
