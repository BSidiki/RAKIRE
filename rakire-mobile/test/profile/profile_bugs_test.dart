import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/features/feed/application/feed_controller.dart';
import 'package:rakire/features/feed/data/feed_api.dart';
import 'package:rakire/features/feed/domain/video.dart';

const _awa = AppUser(id: 'a', username: 'awa', displayName: 'Awa');

class _FeedApiFactice extends FeedApi {
  _FeedApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final appels = <String?>[];

  @override
  Future<VideoPage> parAuteur(String username, {String? apres, required int taille}) async {
    appels.add(apres);
    return VideoPage(
        items: [FeedVideo(id: 'suite', author: _awa)], nextCursor: null, hasMore: false);
  }
}

void main() {
  group('la biographie', () {
    // Le bogue : enregistrée, puis vide en revenant dans les réglages. Le serveur l'avait,
    // mais le compte connecté était relu sans elle.
    test('est demandée avec le compte connecté', () {
      expect(Me.fields, contains('bio'));
    });

    test('est lue depuis la réponse', () {
      final me = Me.fromJson({
        'user': {'id': 'u', 'username': 'u', 'displayName': 'U', 'bio': 'moaga fort fort'},
        'phone': '+22670000000',
      });
      expect(me.user.bio, 'moaga fort fort');
    });
  });

  group('les vidéos d’un profil en plein écran', () {
    late _FeedApiFactice api;
    late ProviderContainer conteneur;

    setUp(() {
      api = _FeedApiFactice();
      conteneur = ProviderContainer(overrides: [feedApiProvider.overrideWithValue(api)]);
    });
    tearDown(() => conteneur.dispose());

    test('reprennent la grille sans rien retélécharger, puis continuent au curseur',
        () async {
      final provider = profilFeedProvider(
        'awa',
        FeedState(
          videos: [FeedVideo(id: 'v1', author: _awa), FeedVideo(id: 'v2', author: _awa)],
          cursor: 'curseur-grille',
          hasMore: true,
        ),
      );
      conteneur.listen(provider, (_, _) {});
      final c = conteneur.read(provider.notifier);

      await c.demarrer();
      expect(api.appels, isEmpty, reason: 'la grille avait déjà tout');
      expect(conteneur.read(provider).videos.map((v) => v.id), ['v1', 'v2']);

      await c.chargerLaSuite();
      expect(api.appels, ['curseur-grille']);
      expect(conteneur.read(provider).videos.map((v) => v.id), ['v1', 'v2', 'suite']);
    });
  });
}
