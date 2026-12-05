import '../../../core/domain/user.dart';
import '../../feed/domain/video.dart';

/// Un profil et ses vidéos, tels qu'affichés sur un écran de profil.
class Profile {
  const Profile({
    required this.user,
    required this.videos,
    this.cursor,
    this.hasMore = true,
  });

  final AppUser user;
  final List<FeedVideo> videos;
  final String? cursor;
  final bool hasMore;

  Profile copyWith({
    AppUser? user,
    List<FeedVideo>? videos,
    String? cursor,
    bool? hasMore,
  }) =>
      Profile(
        user: user ?? this.user,
        videos: videos ?? this.videos,
        cursor: cursor ?? this.cursor,
        hasMore: hasMore ?? this.hasMore,
      );

  /// Champs d'un profil complet.
  ///
  /// Plus large que `UserBase`, qui sert aux vignettes d'auteur dans le fil : ici on a
  /// besoin de la biographie et des deux compteurs d'abonnements.
  static const String fragment = '''
fragment UserProfile on User {
  id
  username
  displayName
  bio
  avatarUrl
  city { id name }
  followerCount
  followingCount
  isFollowedByMe
  followsMe
  canMessage
}
''';
}

/// Une ville proposée dans les réglages.
class City {
  const City({required this.id, required this.name});

  final String id;
  final String name;

  factory City.fromJson(Map<String, dynamic> json) => City(
        id: json['id'] as String,
        name: json['name'] as String,
      );
}
