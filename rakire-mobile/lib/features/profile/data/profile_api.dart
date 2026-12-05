import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../auth/domain/me.dart';
import '../../feed/domain/video.dart';
import '../../upload/domain/upload_ticket.dart';
import '../domain/profile.dart';

/// Les opérations de profil : consultation, relations, réglages.
class ProfileApi {
  ProfileApi(this._client);

  final GraphQLClient _client;

  static final String _profil = '''
${Profile.fragment}
${AppUser.fragment}
${FeedVideo.fragment}
query Profil(\$username: String!, \$first: Int!, \$after: String) {
  user(username: \$username) {
    ...UserProfile
    videos(first: \$first, after: \$after) {
      items { ...VideoCard status rejectionReason }
      nextCursor
      hasMore
    }
  }
}
''';

  static final String _pageDeVideos = '''
${AppUser.fragment}
${FeedVideo.fragment}
query ProfilVideos(\$username: String!, \$first: Int!, \$after: String) {
  user(username: \$username) {
    id
    videos(first: \$first, after: \$after) {
      items { ...VideoCard status rejectionReason }
      nextCursor
      hasMore
    }
  }
}
''';

  static final String _suivre = '''
${Profile.fragment}
mutation Follow(\$userId: ID!) {
  follow(userId: \$userId) { ...UserProfile }
}
''';

  static final String _nePlusSuivre = '''
${Profile.fragment}
mutation Unfollow(\$userId: ID!) {
  unfollow(userId: \$userId) { ...UserProfile }
}
''';

  static const String _bloquer = '''
mutation Block(\$userId: ID!) { blockUser(userId: \$userId) }
''';

  static const String _debloquer = '''
mutation Unblock(\$userId: ID!) { unblockUser(userId: \$userId) }
''';

  static final String _modifier = '''
${AppUser.fragment}
mutation UpdateProfile(\$input: UpdateProfileInput!) {
  updateProfile(input: \$input) {
    user { ...UserBase bio role liveEnabled }
    phone
    language
    dataSaver
    dmPolicy
    unreadNotificationCount
  }
}
''';

  static const String _villes = '''
query Cities(\$countryCode: String!) {
  cities(countryCode: \$countryCode) { id name }
}
''';

  static const String _lienAvatar = '''
mutation AvatarUpload(\$contentType: String!, \$sizeBytes: Long) {
  requestAvatarUpload(contentType: \$contentType, sizeBytes: \$sizeBytes) {
    uploadUrl
    objectKey
    expiresAt
    maxSizeBytes
  }
}
''';

  /// Le profil et sa première page de vidéos, en une seule requête.
  ///
  /// Rend `null` si le compte n'existe pas, ou s'il est suspendu : le serveur traite les
  /// deux cas de la même façon, et l'application ne doit pas les distinguer non plus.
  Future<Profile?> profil(String username, {int taille = 18}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_profil),
      variables: {'username': username, 'first': taille},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);

    final donnees = resultat.data?['user'];
    if (donnees == null) {
      return null;
    }
    final json = donnees as Map<String, dynamic>;
    final page = VideoPage.fromJson(json['videos'] as Map<String, dynamic>);
    return Profile(
      user: AppUser.fromJson(json),
      videos: page.items,
      cursor: page.nextCursor,
      hasMore: page.hasMore,
    );
  }

  /// Page suivante des vidéos d'un profil.
  Future<VideoPage> videos(String username,
      {required String after, int taille = 18}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_pageDeVideos),
      variables: {'username': username, 'first': taille, 'after': after},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);

    final donnees = resultat.data?['user'];
    if (donnees == null) {
      return const VideoPage(items: [], nextCursor: null, hasMore: false);
    }
    return VideoPage.fromJson(
        (donnees as Map<String, dynamic>)['videos'] as Map<String, dynamic>);
  }

  Future<AppUser> suivre(String userId) =>
      _muterUtilisateur(_suivre, 'follow', userId);

  Future<AppUser> nePlusSuivre(String userId) =>
      _muterUtilisateur(_nePlusSuivre, 'unfollow', userId);

  /// Bloque un compte.
  ///
  /// Côté serveur, bloquer supprime les abonnements **dans les deux sens** : le profil
  /// doit donc être rechargé, pas seulement repeint.
  Future<void> bloquer(String userId) => _muterBooleen(_bloquer, userId);

  Future<void> debloquer(String userId) => _muterBooleen(_debloquer, userId);

  /// Met à jour son propre profil et rend le compte à jour.
  Future<Me> modifier(Map<String, dynamic> champs) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_modifier),
      variables: {'input': champs},
    ));
    _verifier(resultat);
    return Me.fromJson(resultat.data!['updateProfile'] as Map<String, dynamic>);
  }

  /// Villes proposées pour le profil, par pays.
  Future<List<City>> villes(String countryCode) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_villes),
      variables: {'countryCode': countryCode},
    ));
    _verifier(resultat);
    return ((resultat.data?['cities'] as List?) ?? const [])
        .map((e) => City.fromJson(e as Map<String, dynamic>))
        .toList(growable: false);
  }

  /// Lien signé pour envoyer un nouvel avatar.
  Future<UploadTicket> lienAvatar({
    required String contentType,
    required int sizeBytes,
  }) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_lienAvatar),
      variables: {'contentType': contentType, 'sizeBytes': sizeBytes},
    ));
    _verifier(resultat);
    return UploadTicket.fromJson(
        resultat.data!['requestAvatarUpload'] as Map<String, dynamic>);
  }

  Future<AppUser> _muterUtilisateur(
      String document, String champ, String userId) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(document),
      variables: {'userId': userId},
    ));
    _verifier(resultat);
    return AppUser.fromJson(resultat.data![champ] as Map<String, dynamic>);
  }

  Future<void> _muterBooleen(String document, String userId) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(document),
      variables: {'userId': userId},
    ));
    _verifier(resultat);
  }

  void _verifier(QueryResult resultat) {
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
  }
}
