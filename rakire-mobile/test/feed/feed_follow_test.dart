import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/feed/application/feed_controller.dart';
import 'package:rakire/features/feed/data/feed_api.dart';
import 'package:rakire/features/feed/domain/video.dart';
import 'package:rakire/features/profile/data/profile_api.dart';

GraphQLClient _client() =>
    GraphQLClient(link: HttpLink('http://localhost/graphql'), cache: GraphQLCache());

const _kouka = AppUser(id: 'k', username: 'kouka_bf', displayName: 'Kouka', followerCount: 5);
const _awa = AppUser(id: 'a', username: 'awa', displayName: 'Awa');

class _FeedApiFactice extends FeedApi {
  _FeedApiFactice() : super(_client());

  @override
  Future<VideoPage> pourToi({String? apres, required int taille}) async =>
      const VideoPage(
        items: [
          FeedVideo(id: 'v1', author: _kouka),
          FeedVideo(id: 'v2', author: _awa),
          FeedVideo(id: 'v3', author: _kouka),
        ],
        nextCursor: null,
        hasMore: false,
      );
}

class _ProfileApiFactice extends ProfileApi {
  _ProfileApiFactice() : super(_client());

  ApiError? echec;
  int appels = 0;

  @override
  Future<AppUser> suivre(String userId) async {
    appels++;
    if (echec != null) throw echec!;
    return _kouka.copyWith(isFollowedByMe: true, followerCount: 6);
  }
}

void main() {
  late _ProfileApiFactice profils;
  late ProviderContainer conteneur;

  setUp(() {
    profils = _ProfileApiFactice();
    conteneur = ProviderContainer(overrides: [
      feedApiProvider.overrideWithValue(_FeedApiFactice()),
      profileApiProvider.overrideWithValue(profils),
    ]);
  });
  tearDown(() => conteneur.dispose());

  List<FeedVideo> videos() => conteneur.read(pourToiFeedProvider).videos;

  test('s abonner depuis une video change toutes les videos de l auteur', () async {
    final fil = conteneur.read(pourToiFeedProvider.notifier);
    await fil.demarrer();

    await fil.suivreAuteur('k');

    expect(profils.appels, 1);
    expect(videos().where((v) => v.author.id == 'k').every((v) => v.author.isFollowedByMe),
        isTrue, reason: 'le « + » disparait de chacune de ses videos');
    expect(videos().firstWhere((v) => v.author.id == 'a').author.isFollowedByMe, isFalse,
        reason: 'les autres auteurs ne sont pas touches');
  });

  test('un abonnement refuse remet le « + »', () async {
    final fil = conteneur.read(pourToiFeedProvider.notifier);
    await fil.demarrer();
    profils.echec = ApiError('USER_BLOCKED');

    await fil.suivreAuteur('k');

    expect(videos().any((v) => v.author.isFollowedByMe), isFalse);
    expect(conteneur.read(pourToiFeedProvider).erreur, isNotNull);
  });
}
