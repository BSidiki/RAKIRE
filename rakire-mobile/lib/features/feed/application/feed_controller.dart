import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/config/app_config.dart';
import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../data/feed_api.dart';
import '../domain/video.dart';

/// Lequel des deux fils est affiché.
enum FeedKind { pourToi, abonnements }

/// L'état d'un fil : ce qu'on a déjà, et de quoi demander la suite.
class FeedState {
  const FeedState({
    this.videos = const [],
    this.cursor,
    this.hasMore = true,
    this.chargement = false,
    this.erreur,
  });

  final List<FeedVideo> videos;
  final String? cursor;
  final bool hasMore;
  final bool chargement;
  final String? erreur;

  bool get estVide => videos.isEmpty;

  FeedState copyWith({
    List<FeedVideo>? videos,
    String? cursor,
    bool? hasMore,
    bool? chargement,
    String? erreur,
    bool effacerErreur = false,
  }) =>
      FeedState(
        videos: videos ?? this.videos,
        cursor: cursor ?? this.cursor,
        hasMore: hasMore ?? this.hasMore,
        chargement: chargement ?? this.chargement,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
      );
}

/// Charge un fil page par page et tient les compteurs à jour.
///
/// La pagination suit le curseur rendu par le serveur, jamais un numéro de page. Pour le
/// fil « Pour toi » ce n'est pas un détail : le curseur **fige l'instant de référence** du
/// classement. Le recalculer à chaque page ferait remonter, tout en bas de l'écran, la
/// dernière vidéo de la page précédente.
/// Ce qui fournit les pages d'un fil : « Pour toi », un mot-dièse, un son…
typedef SourceDeFil = Future<VideoPage> Function(FeedApi api, String? apres, int taille);

class FeedController extends Notifier<FeedState> {
  /// L'un des deux fils de l'accueil.
  FeedController(FeedKind sorte) : _source = _sourcePour(sorte), _deja = null;

  /// Toute autre liste de vidéos lue comme un fil : mêmes likes, partages, abonnements.
  ///
  /// [deja] reprend une liste déjà chargée ailleurs (la grille d'un profil) : rien n'est
  /// retéléchargé, et la pagination reprend à son curseur.
  FeedController.depuis(this._source, {FeedState? deja}) : _deja = deja;

  final FeedState? _deja;

  final SourceDeFil _source;

  static SourceDeFil _sourcePour(FeedKind sorte) => switch (sorte) {
        FeedKind.pourToi => (api, apres, taille) => api.pourToi(apres: apres, taille: taille),
        FeedKind.abonnements => (api, apres, taille) =>
            api.abonnements(apres: apres, taille: taille),
      };

  bool _demarre = false;

  @override
  FeedState build() {
    // Rien n'est lancé ici. Modifier l'état d'un provider pendant — ou juste après — la
    // construction du widget qui l'a créé revient à demander une reconstruction à un
    // élément parfois déjà démonté : « _lifecycleState != defunct ». C'est l'écran qui
    // déclenche le premier chargement, une fois la première image affichée.
    final deja = _deja;
    if (deja != null) {
      _demarre = true;
      return deja;
    }
    return const FeedState(chargement: true);
  }

  FeedApi get _api => ref.read(feedApiProvider);

  /// Premier chargement, au plus une fois par contrôleur.
  ///
  /// Idempotent à dessein : l'écran est reconstruit à chaque bascule d'onglet et
  /// rappellerait cette méthode, ce qui rechargerait le fil et perdrait la position de
  /// lecture. Le provider survit à l'écran, son contenu aussi.
  Future<void> demarrer() async {
    if (_demarre) {
      return;
    }
    _demarre = true;
    await rafraichir();
  }

  /// Repart de la première page, en oubliant le curseur.
  Future<void> rafraichir() async {
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final page = await _charger(apres: null);
      if (!ref.mounted) return;
      state = FeedState(
        videos: page.items,
        cursor: page.nextCursor,
        hasMore: page.hasMore,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Charge la page suivante, si elle existe et qu'aucune n'est déjà en route.
  Future<void> chargerLaSuite() async {
    if (state.chargement || !state.hasMore || state.cursor == null) {
      return;
    }
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final page = await _charger(apres: state.cursor);
      if (!ref.mounted) return;
      state = FeedState(
        videos: [...state.videos, ...page.items],
        cursor: page.nextCursor,
        hasMore: page.hasMore,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Aime ou retire son like.
  ///
  /// L'affichage bascule tout de suite, avant la réponse du serveur : sur une connexion
  /// lente, un cœur qui met deux secondes à réagir donne une application cassée. En cas
  /// d'échec, l'état précédent est remis — le serveur reste la référence.
  Future<void> basculerLike(String videoId) async {
    final avant = state.videos;
    final index = avant.indexWhere((v) => v.id == videoId);
    if (index < 0) {
      return;
    }
    final video = avant[index];
    final aimeMaintenant = !video.likedByMe;

    _remplacer(
        index,
        video.copyWith(
          likedByMe: aimeMaintenant,
          likeCount: video.likeCount + (aimeMaintenant ? 1 : -1),
        ));

    try {
      final aJour = aimeMaintenant
          ? await _api.aimer(videoId)
          : await _api.nePlusAimer(videoId);
      if (!ref.mounted) return;
      final position = state.videos.indexWhere((v) => v.id == videoId);
      if (position >= 0) {
        _remplacer(position, aJour);
      }
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      final position = state.videos.indexWhere((v) => v.id == videoId);
      if (position >= 0) {
        _remplacer(position, video);
      }
      state = state.copyWith(erreur: e.message);
    }
  }

  /// S'abonner à l'auteur d'une vidéo, depuis le « + » de son avatar.
  ///
  /// Toutes les vidéos de cet auteur changent d'un coup : le « + » disparaît de chacune.
  /// Bascule immédiate, retour en arrière si le serveur refuse.
  Future<void> suivreAuteur(String auteurId) async {
    final avant = state.videos;
    _changerAuteur(auteurId, (auteur) => auteur.copyWith(
          isFollowedByMe: true,
          followerCount: auteur.followerCount + 1,
        ));
    try {
      final aJour = await ref.read(profileApiProvider).suivre(auteurId);
      if (!ref.mounted) return;
      _changerAuteur(auteurId, (_) => aJour);
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(videos: avant, erreur: e.message);
    }
  }

  void _changerAuteur(String auteurId, AppUser Function(AppUser) changer) {
    state = state.copyWith(videos: [
      for (final v in state.videos)
        v.author.id == auteurId ? v.copyWith(author: changer(v.author)) : v,
    ]);
  }

  /// Reporte sur la vidéo un commentaire ajouté ou supprimé depuis sa feuille.
  void ajusterCommentaires(String videoId, int delta) {
    final index = state.videos.indexWhere((v) => v.id == videoId);
    if (index < 0) return;
    final video = state.videos[index];
    final total = video.commentCount + delta;
    _remplacer(index, video.copyWith(commentCount: total < 0 ? 0 : total));
  }

  /// Obtient le lien public de la vidéo et compte le partage.
  ///
  /// Le partage est compté dès que le lien est demandé, avant que l'utilisateur ait
  /// choisi où l'envoyer : le serveur doit fournir le lien avant la feuille de partage, et
  /// ne sait pas ce qu'il en advient ensuite. Le compteur mesure donc des intentions de
  /// partage — ce que le serveur assume, son partage n'étant pas idempotent à dessein.
  Future<String?> lienDePartage(String videoId) async {
    try {
      final lien = await _api.partager(videoId);
      if (!ref.mounted) return lien;
      final index = state.videos.indexWhere((v) => v.id == videoId);
      if (index >= 0) {
        final video = state.videos[index];
        _remplacer(index, video.copyWith(shareCount: video.shareCount + 1));
      }
      return lien;
    } on ApiError catch (e) {
      if (!ref.mounted) return null;
      state = state.copyWith(erreur: e.message);
      return null;
    }
  }

  void _remplacer(int index, FeedVideo video) {
    final liste = [...state.videos];
    liste[index] = video;
    state = state.copyWith(videos: liste);
  }

  Future<VideoPage> _charger({required String? apres}) =>
      _source(_api, apres, AppConfig.feedPageSize);
}

/// Un provider par fil plutôt qu'une famille : il n'y en a que deux, ils sont nommés, et
/// l'argument reste typé — ce que la famille de Riverpod 3 ne garantit plus.
final pourToiFeedProvider = NotifierProvider<FeedController, FeedState>(
    () => FeedController(FeedKind.pourToi));

final abonnementsFeedProvider = NotifierProvider<FeedController, FeedState>(
    () => FeedController(FeedKind.abonnements));

/// Le provider correspondant à un onglet.
NotifierProvider<FeedController, FeedState> feedProviderPour(FeedKind sorte) =>
    switch (sorte) {
      FeedKind.pourToi => pourToiFeedProvider,
      FeedKind.abonnements => abonnementsFeedProvider,
    };

/// Les vidéos d'un mot-dièse (sans le croisillon), libérées en quittant l'écran.
final hashtagFeedProvider =
    NotifierProvider.autoDispose.family<FeedController, FeedState, String>(
        (tag) => FeedController.depuis(
            (api, apres, taille) => api.parHashtag(tag, apres: apres, taille: taille)));

/// Les vidéos qui reprennent un son.
final soundFeedProvider =
    NotifierProvider.autoDispose.family<FeedController, FeedState, String>(
        (soundId) => FeedController.depuis(
            (api, apres, taille) => api.parSon(soundId, apres: apres, taille: taille)));

/// Les vidéos d'un profil, reprises de sa grille pour être lues en plein écran.
///
/// Créé à la demande et non global : il porte la liste déjà chargée, propre à cet instant.
NotifierProvider<FeedController, FeedState> profilFeedProvider(
        String username, FeedState deja) =>
    NotifierProvider.autoDispose<FeedController, FeedState>(() => FeedController.depuis(
          (api, apres, taille) async {
            // Sur son propre profil arrivent aussi les vidéos en préparation ou refusées :
            // elles n'ont rien à lire, et n'ont pas leur place dans le plein écran.
            final page = await api.parAuteur(username, apres: apres, taille: taille);
            return VideoPage(
              items: page.items.where((v) => v.estPubliee).toList(),
              nextCursor: page.nextCursor,
              hasMore: page.hasMore,
            );
          },
          deja: deja,
        ));
