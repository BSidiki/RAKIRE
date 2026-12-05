import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../data/profile_api.dart';
import '../domain/profile.dart';

/// L'état d'un écran de profil.
class ProfileState {
  const ProfileState({
    this.profil,
    this.chargement = true,
    this.chargementDesVideos = false,
    this.introuvable = false,
    this.erreur,
  });

  final Profile? profil;
  final bool chargement;
  final bool chargementDesVideos;

  /// Compte inexistant ou suspendu : le serveur ne distingue pas les deux, nous non plus.
  final bool introuvable;

  final String? erreur;

  ProfileState copyWith({
    Profile? profil,
    bool? chargement,
    bool? chargementDesVideos,
    bool? introuvable,
    String? erreur,
    bool effacerErreur = false,
  }) =>
      ProfileState(
        profil: profil ?? this.profil,
        chargement: chargement ?? this.chargement,
        chargementDesVideos: chargementDesVideos ?? this.chargementDesVideos,
        introuvable: introuvable ?? this.introuvable,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
      );
}

/// Charge un profil, ses vidéos, et gère les relations avec lui.
class ProfileController extends Notifier<ProfileState> {
  ProfileController(this.username);

  /// Le profil affiché. Un contrôleur par profil ouvert.
  final String username;

  bool _demarre = false;

  @override
  ProfileState build() => const ProfileState();

  /// Premier chargement, au plus une fois.
  ///
  /// Comme pour le fil, l'écran déclenche après la première image : modifier un provider
  /// pendant la construction du widget qui le lit fait échouer Flutter sur un élément
  /// démonté.
  Future<void> demarrer() async {
    if (_demarre) return;
    _demarre = true;
    await recharger();
  }

  Future<void> recharger() async {
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final profil = await ref.read(profileApiProvider).profil(username);
      if (!ref.mounted) return;
      state = ProfileState(
        profil: profil,
        chargement: false,
        introuvable: profil == null,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Page suivante de la grille de vidéos.
  Future<void> chargerPlusDeVideos() async {
    final profil = state.profil;
    if (profil == null ||
        state.chargementDesVideos ||
        !profil.hasMore ||
        profil.cursor == null) {
      return;
    }
    state = state.copyWith(chargementDesVideos: true);
    try {
      final page = await ref
          .read(profileApiProvider)
          .videos(username, after: profil.cursor!);
      if (!ref.mounted) return;
      state = ProfileState(
        profil: profil.copyWith(
          videos: [...profil.videos, ...page.items],
          cursor: page.nextCursor,
          hasMore: page.hasMore,
        ),
        chargement: false,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargementDesVideos: false, erreur: e.message);
    }
  }

  /// S'abonner ou se désabonner.
  ///
  /// Le bouton bascule avant la réponse du serveur : sur une connexion lente, un bouton
  /// qui met deux secondes à réagir donne une application cassée. L'état précédent est
  /// remis en cas d'échec.
  Future<void> basculerAbonnement() async {
    final profil = state.profil;
    if (profil == null) return;

    final avant = profil.user;
    final suivreMaintenant = !avant.isFollowedByMe;

    state = state.copyWith(
      profil: profil.copyWith(
        user: avant.copyWith(
          isFollowedByMe: suivreMaintenant,
          followerCount: avant.followerCount + (suivreMaintenant ? 1 : -1),
        ),
      ),
    );

    try {
      final api = ref.read(profileApiProvider);
      final aJour = suivreMaintenant
          ? await api.suivre(avant.id)
          : await api.nePlusSuivre(avant.id);
      if (!ref.mounted) return;
      state = state.copyWith(profil: state.profil!.copyWith(user: aJour));
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(
        profil: state.profil!.copyWith(user: avant),
        erreur: e.message,
      );
    }
  }

  /// Bloquer ou débloquer.
  ///
  /// Rechargement complet plutôt qu'une retouche locale : bloquer supprime les abonnements
  /// **dans les deux sens** côté serveur et ferme l'accès aux vidéos. Repeindre un bouton
  /// laisserait un écran qui ment.
  Future<void> bloquer() => _relationLourde((api, id) => api.bloquer(id));

  Future<void> debloquer() => _relationLourde((api, id) => api.debloquer(id));

  Future<void> _relationLourde(
      Future<void> Function(ProfileApi api, String id) action) async {
    final profil = state.profil;
    if (profil == null) return;
    try {
      await action(ref.read(profileApiProvider), profil.user.id);
      if (!ref.mounted) return;
      await recharger();
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(erreur: e.message);
    }
  }
}

/// Un contrôleur par profil ouvert, libéré à la fermeture de l'écran : revenir sur un
/// profil doit en montrer l'état réel, pas celui d'une visite précédente.
final profileControllerProvider = NotifierProvider.autoDispose
    .family<ProfileController, ProfileState, String>(ProfileController.new);
