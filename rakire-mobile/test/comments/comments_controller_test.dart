import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/comments/application/comments_controller.dart';
import 'package:rakire/features/comments/data/comments_api.dart';
import 'package:rakire/features/comments/domain/comment.dart';
import 'package:rakire/core/format/dates.dart';

const _awa = AppUser(id: 'u1', username: 'awa', displayName: 'Awa');

VideoComment _commentaire(String id, {String? parentId, int likes = 0}) =>
    VideoComment(
      id: id,
      author: _awa,
      content: 'texte $id',
      createdAt: DateTime(2026, 9, 25),
      likeCount: likes,
      parentId: parentId,
    );

/// Une API qui compte ce qu'on lui demande, sans rien envoyer.
class _ApiFactice extends CommentsApi {
  _ApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  int chargements = 0;
  int envois = 0;
  String? dernierParent;
  String? dernierContenu;
  ApiError? echecDuLike;
  List<VideoComment> existants = [_commentaire('c1'), _commentaire('c2')];

  @override
  Future<CommentPage> commentaires(String videoId,
      {String? apres, int taille = 20}) async {
    chargements++;
    return CommentPage(items: existants, nextCursor: null, hasMore: false);
  }

  @override
  Future<CommentPage> reponses(String commentId,
          {String? apres, int taille = 20}) async =>
      CommentPage(
          items: [_commentaire('r1', parentId: commentId)],
          nextCursor: null,
          hasMore: false);

  @override
  Future<VideoComment> ajouter(String videoId, String contenu,
      {String? parentId}) async {
    envois++;
    dernierParent = parentId;
    dernierContenu = contenu;
    return _commentaire('nouveau$envois', parentId: parentId);
  }

  @override
  Future<VideoComment> aimer(String commentId) async {
    if (echecDuLike != null) throw echecDuLike!;
    return _commentaire(commentId, likes: 1);
  }

  @override
  Future<void> supprimer(String commentId) async {}
}

void main() {
  late _ApiFactice api;
  late ProviderContainer conteneur;

  setUp(() {
    api = _ApiFactice();
    conteneur = ProviderContainer(
        overrides: [commentsApiProvider.overrideWithValue(api)]);
  });
  tearDown(() => conteneur.dispose());

  CommentsController controleur() {
    // autoDispose : on garde un abonnement pour que l'état survive au test.
    conteneur.listen(commentsControllerProvider('v1'), (_, __) {});
    return conteneur.read(commentsControllerProvider('v1').notifier);
  }

  CommentsState etat() => conteneur.read(commentsControllerProvider('v1'));

  test('demarrer ne charge qu une fois', () async {
    final c = controleur();
    await c.demarrer();
    await c.demarrer();
    expect(api.chargements, 1);
    expect(etat().commentaires, hasLength(2));
  });

  test('un commentaire vide ou trop long ne part pas sur le reseau', () async {
    final c = controleur();
    await c.demarrer();

    expect(await c.envoyer('   '), isFalse);
    expect(await c.envoyer('x' * (CommentRules.longueurMax + 1)), isFalse);

    expect(api.envois, 0);
    expect(etat().erreur, isNotNull);
  });

  test('un nouveau commentaire arrive en tete de liste', () async {
    final c = controleur();
    await c.demarrer();

    expect(await c.envoyer('  Bravo !  '), isTrue);

    expect(api.dernierContenu, 'Bravo !', reason: 'le texte part sans espaces superflus');
    expect(etat().commentaires.first.id, 'nouveau1');
  });

  test('une reponse rejoint le fil de son parent', () async {
    final c = controleur();
    await c.demarrer();

    c.repondre(etat().commentaires.first);
    expect(await c.envoyer('Merci'), isTrue);

    expect(api.dernierParent, 'c1');
    expect(etat().reponses['c1']!.map((r) => r.id), ['nouveau1']);
    expect(etat().repondreA, isNull, reason: 'le mode reponse se referme');
  });

  test('repondre a une reponse vise le meme fil', () async {
    // Deux niveaux seulement : le serveur n'accepte pas de reponse a une reponse.
    final c = controleur();
    await c.demarrer();
    await c.chargerReponses('c1');

    c.repondre(etat().reponses['c1']!.first);

    expect(etat().repondreA!.id, 'c1');
  });

  test('un commentaire ne s aime qu une fois', () async {
    // Le serveur n'offre pas de retrait : l'application ne propose pas un geste qu'elle ne
    // saurait pas defaire.
    final c = controleur();
    await c.demarrer();

    await c.aimer(etat().commentaires.first);
    await c.aimer(etat().commentaires.first);

    expect(etat().aimes, {'c1'});
    expect(etat().commentaires.first.likeCount, 1);
  });

  test('un like refuse revient en arriere et reste possible', () async {
    final c = controleur();
    await c.demarrer();
    api.echecDuLike = ApiError('USER_BLOCKED');

    await c.aimer(etat().commentaires.first);

    expect(etat().aimes, isEmpty);
    expect(etat().commentaires.first.likeCount, 0);
    expect(etat().erreur, isNotNull);
  });

  test('supprimer retire le commentaire de la liste', () async {
    final c = controleur();
    await c.demarrer();

    await c.supprimer(etat().commentaires.first);

    expect(etat().commentaires.map((x) => x.id), ['c2']);
  });

  test('l age d un commentaire se dit en mots courts', () {
    final maintenant = DateTime(2026, 9, 25, 12);
    expect(ilYa(maintenant.subtract(const Duration(seconds: 20)), maintenant: maintenant),
        "à l'instant");
    expect(ilYa(maintenant.subtract(const Duration(minutes: 5)), maintenant: maintenant),
        '5 min');
    expect(ilYa(maintenant.subtract(const Duration(hours: 3)), maintenant: maintenant),
        '3 h');
    expect(ilYa(maintenant.subtract(const Duration(days: 2)), maintenant: maintenant),
        '2 j');
  });
}
