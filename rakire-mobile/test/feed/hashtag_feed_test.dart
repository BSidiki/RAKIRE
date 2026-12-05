import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/feed/application/feed_controller.dart';
import 'package:rakire/features/feed/data/feed_api.dart';
import 'package:rakire/features/feed/domain/video.dart';

class _FeedApiFactice extends FeedApi {
  _FeedApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final tags = <String>[];

  @override
  Future<VideoPage> parHashtag(String tag, {String? apres, required int taille}) async {
    tags.add(tag);
    return VideoPage(items: [
      FeedVideo(
          id: 'v-$tag',
          author: const AppUser(id: 'a', username: 'awa', displayName: 'Awa')),
    ], nextCursor: null, hasMore: false);
  }

  @override
  Future<FeedVideo> aimer(String videoId) async => FeedVideo(
      id: videoId,
      author: const AppUser(id: 'a', username: 'awa', displayName: 'Awa'),
      likeCount: 1,
      likedByMe: true);
}

/// Un mot-dièse se lit comme un fil : même contrôleur, autre source.
void main() {
  late _FeedApiFactice api;
  late ProviderContainer conteneur;

  setUp(() {
    api = _FeedApiFactice();
    conteneur = ProviderContainer(overrides: [feedApiProvider.overrideWithValue(api)]);
  });
  tearDown(() => conteneur.dispose());

  test('chaque mot-dièse a sa propre liste', () async {
    conteneur.listen(hashtagFeedProvider('ouaga'), (_, _) {});
    conteneur.listen(hashtagFeedProvider('danse'), (_, _) {});
    await conteneur.read(hashtagFeedProvider('ouaga').notifier).demarrer();
    await conteneur.read(hashtagFeedProvider('danse').notifier).demarrer();

    expect(api.tags, ['ouaga', 'danse']);
    expect(conteneur.read(hashtagFeedProvider('ouaga')).videos.single.id, 'v-ouaga');
  });

  test('on y aime une vidéo comme dans le fil', () async {
    final provider = hashtagFeedProvider('ouaga');
    conteneur.listen(provider, (_, _) {});
    final c = conteneur.read(provider.notifier);
    await c.demarrer();
    await c.basculerLike('v-ouaga');
    expect(conteneur.read(provider).videos.single.likedByMe, isTrue);
  });
}
