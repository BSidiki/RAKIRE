import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/feed/domain/video.dart';
import 'package:rakire/features/profile/application/profile_controller.dart';
import 'package:rakire/features/profile/data/profile_api.dart';
import 'package:rakire/features/profile/domain/profile.dart';

const _awa = AppUser(
  id: 'u1',
  username: 'awa',
  displayName: 'Awa',
  followerCount: 10,
);

/// Une API de profil qui compte les appels sans rien envoyer.
class _ProfileApiFactice extends ProfileApi {
  _ProfileApiFactice()
      : super(GraphQLClient(
          link: HttpLink('http://localhost/graphql'),
          cache: GraphQLCache(),
        ));

  int chargements = 0;
  int abonnements = 0;
  int desabonnements = 0;
  int blocages = 0;
  ApiError? echecSurAbonnement;

  /// L'état rendu au prochain chargement.
  AppUser rendu = _awa;

  @override
  Future<Profile?> profil(String username, {int taille = 18}) async {
    chargements++;
    return Profile(user: rendu, videos: const [], hasMore: false);
  }

  @override
  Future<VideoPage> videos(String username,
          {required String after, int taille = 18}) async =>
      const VideoPage(items: [], nextCursor: null, hasMore: false);

  @override
  Future<AppUser> suivre(String userId) async {
    abonnements++;
    if (echecSurAbonnement != null) throw echecSurAbonnement!;
    return _awa.copyWith(isFollowedByMe: true, followerCount: 11);
  }

  @override
  Future<AppUser> nePlusSuivre(String userId) async {
    desabonnements++;
    return _awa.copyWith(isFollowedByMe: false, followerCount: 10);
  }

  @override
  Future<void> bloquer(String userId) async => blocages++;
}

void main() {
  late _ProfileApiFactice api;
  late ProviderContainer conteneur;

  setUp(() {
    api = _ProfileApiFactice();
    conteneur = ProviderContainer(
      overrides: [profileApiProvider.overrideWithValue(api)],
    );
  });

  tearDown(() => conteneur.dispose());

  ProfileController controleur() =>
      conteneur.read(profileControllerProvider('awa').notifier);

  ProfileState etat() => conteneur.read(profileControllerProvider('awa'));

  test('lire le profil ne declenche aucun chargement', () async {
    // Charger depuis build() reviendrait a modifier un provider pendant la construction
    // du widget qui le lit : c'est l'ecran qui declenche, apres la premiere image.
    etat();
    expect(api.chargements, 0);
  });

  test('demarrer ne charge qu une seule fois', () async {
    await controleur().demarrer();
    await controleur().demarrer();

    expect(api.chargements, 1);
  });

  test('l abonnement bascule avant la reponse du serveur', () async {
    // Sur une connexion lente, un bouton qui met deux secondes a reagir donne une
    // application cassee.
    await controleur().demarrer();
    expect(etat().profil!.user.isFollowedByMe, isFalse);

    final enCours = controleur().basculerAbonnement();

    expect(etat().profil!.user.isFollowedByMe, isTrue,
        reason: "l'affichage doit basculer immediatement");
    expect(etat().profil!.user.followerCount, 11);

    await enCours;
    expect(api.abonnements, 1);
  });

  test('un abonnement refuse revient a l etat precedent', () async {
    await controleur().demarrer();
    api.echecSurAbonnement = ApiError('USER_BLOCKED');

    await controleur().basculerAbonnement();

    expect(etat().profil!.user.isFollowedByMe, isFalse,
        reason: 'le serveur reste la reference');
    expect(etat().profil!.user.followerCount, 10);
    expect(etat().erreur, isNotNull);
  });

  test('se desabonner appelle bien unfollow', () async {
    api.rendu = _awa.copyWith(isFollowedByMe: true, followerCount: 11);
    await controleur().demarrer();

    await controleur().basculerAbonnement();

    expect(api.desabonnements, 1);
    expect(api.abonnements, 0);
    expect(etat().profil!.user.isFollowedByMe, isFalse);
  });

  test('bloquer recharge le profil au lieu de le repeindre', () async {
    // Bloquer supprime les abonnements des deux cotes et ferme l'acces aux videos :
    // repeindre un bouton laisserait un ecran qui ment.
    await controleur().demarrer();
    expect(api.chargements, 1);

    await controleur().bloquer();

    expect(api.blocages, 1);
    expect(api.chargements, 2, reason: 'le profil doit etre relu en entier');
  });

  test('un profil inexistant est signale comme introuvable', () async {
    final vide = ProviderContainer(overrides: [
      profileApiProvider.overrideWithValue(_ApiSansProfil()),
    ]);
    addTearDown(vide.dispose);

    await vide.read(profileControllerProvider('fantome').notifier).demarrer();

    final resultat = vide.read(profileControllerProvider('fantome'));
    expect(resultat.introuvable, isTrue);
    expect(resultat.profil, isNull);
  });
}

/// Le serveur traite un compte suspendu comme inexistant ; l'application aussi.
class _ApiSansProfil extends _ProfileApiFactice {
  @override
  Future<Profile?> profil(String username, {int taille = 18}) async => null;
}
