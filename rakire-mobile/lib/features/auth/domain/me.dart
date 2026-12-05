import '../../../core/domain/user.dart';

/// Le compte connecté, avec ce que le serveur ne montre qu'à son propriétaire.
class Me {
  const Me({
    required this.user,
    required this.phone,
    required this.language,
    required this.dataSaver,
    required this.unreadNotificationCount,
    this.dmPolicy = 'MUTUAL',
    this.role = 'USER',
  });

  final AppUser user;

  /// Affiché uniquement dans les réglages du compte, jamais sur un profil public.
  final String phone;

  /// Langue choisie : décide de la langue des notifications composées par le serveur.
  final String language;

  /// Mode économie de données, tenu par le serveur et non par le téléphone : il détermine
  /// la qualité que le serveur propose, y compris pour le préchargement hors-ligne.
  final bool dataSaver;

  final int unreadNotificationCount;

  /// Qui peut m'écrire : `MUTUAL`, `FOLLOWERS` ou `NOBODY`.
  final String dmPolicy;

  /// `USER`, `CREATOR`, `MODERATOR` ou `ADMIN`. Ne sert qu'à montrer ou non l'entrée de la
  /// modération : le serveur revérifie le rôle, en base, à chaque décision.
  final String role;

  bool get estModerateur => role == 'MODERATOR' || role == 'ADMIN';

  factory Me.fromJson(Map<String, dynamic> json) => Me(
        user: AppUser.fromJson(json['user'] as Map<String, dynamic>),
        phone: json['phone'] as String,
        language: json['language'] as String? ?? 'fr',
        dataSaver: json['dataSaver'] as bool? ?? false,
        unreadNotificationCount:
            (json['unreadNotificationCount'] as num?)?.toInt() ?? 0,
        dmPolicy: json['dmPolicy'] as String? ?? 'MUTUAL',
        role: (json['user'] as Map<String, dynamic>)['role'] as String? ?? 'USER',
      );

  static const String fields = '''
me {
  # La biographie n'est pas dans UserBase, que chaque vidéo du fil transporte : elle
  # n'est demandée qu'ici, pour les réglages.
  user { ...UserBase bio role liveEnabled }
  phone
  language
  dataSaver
  dmPolicy
  unreadNotificationCount
}
''';
}
