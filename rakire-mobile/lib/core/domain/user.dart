/// Un profil public, tel que le serveur l'expose dans le type `User`.
///
/// Ce type ne contient **ni numéro de téléphone ni date de naissance** : le serveur ne les
/// met que dans `Me`, et l'application n'a aucune raison de les rapprocher ailleurs.
class AppUser {
  const AppUser({
    required this.id,
    required this.username,
    required this.displayName,
    this.bio,
    this.avatarUrl,
    this.cityName,
    this.cityId,
    this.cityCountryCode,
    this.followerCount = 0,
    this.followingCount = 0,
    this.isFollowedByMe = false,
    this.followsMe = false,
    this.canMessage = false,
    this.liveEnabled = false,
  });

  final String id;
  final String username;
  final String displayName;
  final String? bio;
  final String? avatarUrl;
  final String? cityName;

  /// La ville déclarée, pour le classement de sa ville.
  final String? cityId;

  /// Le pays de cette ville. Le type `User` n'expose pas de pays à part : c'est la seule
  /// indication publique qu'on en ait.
  final String? cityCountryCode;
  final int followerCount;
  final int followingCount;
  final bool isFollowedByMe;
  final bool followsMe;

  /// Le serveur m'autorise à écrire à ce compte. Faux sans dire pourquoi (blocage,
  /// préférence, âge) : distinguer les motifs révélerait qu'on a été bloqué.
  final bool canMessage;

  /// Autorisé à diffuser en direct. Ne sert qu'à montrer le bouton : le serveur revérifie
  /// ce droit, et l'âge, à l'ouverture de chaque direct.
  final bool liveEnabled;

  factory AppUser.fromJson(Map<String, dynamic> json) {
    final ville = json['city'] as Map<String, dynamic>?;
    return AppUser(
      id: json['id'] as String,
      username: json['username'] as String,
      displayName: json['displayName'] as String,
      bio: json['bio'] as String?,
      avatarUrl: json['avatarUrl'] as String?,
      cityName: ville?['name'] as String?,
      cityId: ville?['id'] as String?,
      cityCountryCode: ville?['countryCode'] as String?,
      followerCount: (json['followerCount'] as num?)?.toInt() ?? 0,
      followingCount: (json['followingCount'] as num?)?.toInt() ?? 0,
      isFollowedByMe: json['isFollowedByMe'] as bool? ?? false,
      followsMe: json['followsMe'] as bool? ?? false,
      canMessage: json['canMessage'] as bool? ?? false,
      liveEnabled: json['liveEnabled'] as bool? ?? false,
    );
  }

  AppUser copyWith({
    bool? isFollowedByMe,
    bool? followsMe,
    int? followerCount,
    String? avatarUrl,
  }) =>
      AppUser(
        id: id,
        username: username,
        displayName: displayName,
        bio: bio,
        avatarUrl: avatarUrl ?? this.avatarUrl,
        cityName: cityName,
        cityId: cityId,
        cityCountryCode: cityCountryCode,
        followerCount: followerCount ?? this.followerCount,
        followingCount: followingCount,
        isFollowedByMe: isFollowedByMe ?? this.isFollowedByMe,
        followsMe: followsMe ?? this.followsMe,
        canMessage: canMessage,
        liveEnabled: liveEnabled,
      );

  /// Champs demandés partout où un auteur est affiché.
  static const String fragment = '''
fragment UserBase on User {
  id
  username
  displayName
  avatarUrl
  city { id name countryCode }
  followerCount
  isFollowedByMe
}
''';
}
