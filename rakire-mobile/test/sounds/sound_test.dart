import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/feed/application/feed_controller.dart';
import 'package:rakire/features/feed/data/feed_api.dart';
import 'package:rakire/features/feed/domain/video.dart';
import 'package:rakire/features/sounds/domain/sound.dart';

class _FeedApiFactice extends FeedApi {
  _FeedApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final sons = <String>[];

  @override
  Future<VideoPage> parSon(String soundId, {String? apres, required int taille}) async {
    sons.add(soundId);
    return const VideoPage(items: [], nextCursor: null, hasMore: false);
  }
}

void main() {
  test('un son original se présente par son créateur, un morceau par son artiste', () {
    final original = Sound.fromJson({
      'id': 's1',
      'title': 'Son original de awa',
      'audioUrl': 'http://x/son.m4a',
      'source': 'ORIGINAL',
      'owner': {'id': 'a', 'username': 'awa', 'displayName': 'Awa'},
    });
    expect(original.auteur, '@awa');
    expect(original.original, isTrue);

    final morceau = Sound.fromJson({
      'id': 's2',
      'title': 'Wend Kuuni',
      'artistName': 'Artiste partenaire',
      'audioUrl': 'http://x/son.m4a',
      'source': 'PARTNER_ARTIST',
    });
    expect(morceau.auteur, 'Artiste partenaire');
    expect(morceau.original, isFalse);
  });

  test('les vidéos d’un son se lisent comme un fil', () async {
    final api = _FeedApiFactice();
    final conteneur = ProviderContainer(overrides: [feedApiProvider.overrideWithValue(api)]);
    addTearDown(conteneur.dispose);
    conteneur.listen(soundFeedProvider('s1'), (_, _) {});

    await conteneur.read(soundFeedProvider('s1').notifier).demarrer();

    expect(api.sons, ['s1']);
    expect(conteneur.read(soundFeedProvider('s1')).estVide, isTrue);
  });

  test('un son sans créateur connu n’affiche pas d’auteur inventé', () {
    const s = Sound(id: 's', title: 'Son', audioUrl: 'u', owner: null);
    expect(s.auteur, isNull);
    const avec = Sound(
        id: 's', title: 'Son', audioUrl: 'u',
        owner: AppUser(id: 'k', username: 'kouka', displayName: 'Kouka'));
    expect(avec.auteur, '@kouka');
  });
}
