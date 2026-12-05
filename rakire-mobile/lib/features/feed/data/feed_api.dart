import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../domain/video.dart';

/// Les fils et les interactions sur les vidéos.
class FeedApi {
  FeedApi(this._client);

  final GraphQLClient _client;

  static final String _pourToi = '''
${AppUser.fragment}
${FeedVideo.fragment}
query ForYou(\$first: Int!, \$after: String) {
  forYouFeed(first: \$first, after: \$after) {
    items { ...VideoCard }
    nextCursor
    hasMore
  }
}
''';

  static final String _abonnements = '''
${AppUser.fragment}
${FeedVideo.fragment}
query Following(\$first: Int!, \$after: String) {
  followingFeed(first: \$first, after: \$after) {
    items { ...VideoCard }
    nextCursor
    hasMore
  }
}
''';

  static final String _aimer = '''
${AppUser.fragment}
${FeedVideo.fragment}
mutation Like(\$id: ID!) {
  likeVideo(id: \$id) { ...VideoCard }
}
''';

  static final String _neePlusAimer = '''
${AppUser.fragment}
${FeedVideo.fragment}
mutation Unlike(\$id: ID!) {
  unlikeVideo(id: \$id) { ...VideoCard }
}
''';

  static final String _parHashtag = '''
${AppUser.fragment}
${FeedVideo.fragment}
query ParHashtag(\$tag: String!, \$first: Int!, \$after: String) {
  videosByHashtag(tag: \$tag, first: \$first, after: \$after) {
    items { ...VideoCard }
    nextCursor
    hasMore
  }
}
''';

  static final String _parSon = '''
${AppUser.fragment}
${FeedVideo.fragment}
query ParSon(\$id: ID!, \$first: Int!, \$after: String) {
  sound(id: \$id) {
    id
    videos(first: \$first, after: \$after) { items { ...VideoCard } nextCursor hasMore }
  }
}
''';

  static final String _parAuteur = '''
${AppUser.fragment}
${FeedVideo.fragment}
query ParAuteur(\$username: String!, \$first: Int!, \$after: String) {
  user(username: \$username) {
    id
    videos(first: \$first, after: \$after) { items { ...VideoCard status rejectionReason } nextCursor hasMore }
  }
}
''';

  static const String _partager = '''
mutation Share(\$id: ID!) { shareVideo(id: \$id) }
''';

  static final String _enregistrerVues = '''
mutation RecordViews(\$events: [ViewEventInput!]!) {
  recordViews(events: \$events)
}
''';

  Future<VideoPage> pourToi({String? apres, required int taille}) =>
      _page(_pourToi, 'forYouFeed', apres, taille);

  Future<VideoPage> abonnements({String? apres, required int taille}) =>
      _page(_abonnements, 'followingFeed', apres, taille);

  Future<VideoPage> parHashtag(String tag, {String? apres, required int taille}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_parHashtag),
      variables: {'tag': tag, 'first': taille, if (apres != null) 'after': apres},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    return VideoPage.fromJson(resultat.data!['videosByHashtag'] as Map<String, dynamic>);
  }

  /// Les vidéos publiques qui reprennent un son ; une page vide si le son a disparu.
  Future<VideoPage> parSon(String soundId, {String? apres, required int taille}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_parSon),
      variables: {'id': soundId, 'first': taille, if (apres != null) 'after': apres},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    final son = resultat.data!['sound'] as Map<String, dynamic>?;
    if (son == null) return const VideoPage(items: [], nextCursor: null, hasMore: false);
    return VideoPage.fromJson(son['videos'] as Map<String, dynamic>);
  }

  /// Les vidéos d'un profil que je peux voir ; une page vide si le compte a disparu.
  Future<VideoPage> parAuteur(String username, {String? apres, required int taille}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_parAuteur),
      variables: {'username': username, 'first': taille, if (apres != null) 'after': apres},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    final user = resultat.data!['user'] as Map<String, dynamic>?;
    if (user == null) return const VideoPage(items: [], nextCursor: null, hasMore: false);
    return VideoPage.fromJson(user['videos'] as Map<String, dynamic>);
  }

  Future<FeedVideo> aimer(String videoId) =>
      _muterVideo(_aimer, 'likeVideo', videoId);

  Future<FeedVideo> nePlusAimer(String videoId) =>
      _muterVideo(_neePlusAimer, 'unlikeVideo', videoId);

  /// Compte un partage et rend le lien public de la vidéo.
  Future<String> partager(String videoId) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_partager),
      variables: {'id': videoId},
    ));
    _verifier(resultat);
    return resultat.data!['shareVideo'] as String;
  }

  /// Envoie les visionnages **par lots**, jamais un par un.
  ///
  /// Le serveur est fait pour ça : chaque requête coûte des octets et de la batterie, et
  /// une vidéo courte en produirait une par seconde de défilement.
  Future<void> enregistrerLesVues(List<Map<String, dynamic>> evenements) async {
    if (evenements.isEmpty) {
      return;
    }
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_enregistrerVues),
      variables: {'events': evenements},
    ));
    _verifier(resultat);
  }

  Future<VideoPage> _page(
      String document, String champ, String? apres, int taille) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(document),
      variables: {'first': taille, if (apres != null) 'after': apres},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    return VideoPage.fromJson(resultat.data![champ] as Map<String, dynamic>);
  }

  Future<FeedVideo> _muterVideo(
      String document, String champ, String videoId) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(document),
      variables: {'id': videoId},
    ));
    _verifier(resultat);
    return FeedVideo.fromJson(resultat.data![champ] as Map<String, dynamic>);
  }

  void _verifier(QueryResult resultat) {
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
  }
}
