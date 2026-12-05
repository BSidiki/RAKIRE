import '../../../core/domain/user.dart';

/// Une notification de la boîte « Alertes ».
///
/// Le texte arrive **déjà rédigé**, dans la langue de l'utilisateur : le serveur le compose
/// à la lecture. L'application ne fabrique aucune phrase à partir du type, ce qui permettra
/// d'ajouter le mooré ou le dioula sans toucher à l'application.
class AppNotification {
  const AppNotification({
    required this.id,
    required this.type,
    required this.text,
    required this.read,
    required this.createdAt,
    this.actor,
    this.targetType,
    this.targetId,
    this.imageUrl,
  });

  final String id;

  /// `NEW_FOLLOWER`, `LIKE`, `COMMENT`, `REPLY`… — sert seulement à choisir une icône.
  final String type;
  final String text;
  final bool read;
  final DateTime createdAt;

  /// Qui a déclenché la notification, s'il y a quelqu'un (pas pour un message système).
  final AppUser? actor;
  final String? targetType;
  final String? targetId;
  final String? imageUrl;

  AppNotification commeLue() => AppNotification(
        id: id,
        type: type,
        text: text,
        read: true,
        createdAt: createdAt,
        actor: actor,
        targetType: targetType,
        targetId: targetId,
        imageUrl: imageUrl,
      );

  factory AppNotification.fromJson(Map<String, dynamic> json) => AppNotification(
        id: json['id'] as String,
        type: json['type'] as String,
        text: json['text'] as String,
        read: json['read'] as bool? ?? false,
        createdAt: DateTime.parse(json['createdAt'] as String),
        actor: json['actor'] == null
            ? null
            : AppUser.fromJson(json['actor'] as Map<String, dynamic>),
        targetType: json['targetType'] as String?,
        targetId: json['targetId'] as String?,
        imageUrl: json['imageUrl'] as String?,
      );

  static const String fragment = '''
fragment NotificationCard on Notification {
  id
  type
  text
  read
  createdAt
  targetType
  targetId
  imageUrl
  actor { ...UserBase }
}
''';
}

class NotificationPage {
  const NotificationPage({
    required this.items,
    required this.nextCursor,
    required this.hasMore,
  });

  final List<AppNotification> items;
  final String? nextCursor;
  final bool hasMore;

  factory NotificationPage.fromJson(Map<String, dynamic> json) => NotificationPage(
        items: ((json['items'] as List?) ?? const [])
            .map((e) => AppNotification.fromJson(e as Map<String, dynamic>))
            .toList(),
        nextCursor: json['nextCursor'] as String?,
        hasMore: json['hasMore'] as bool? ?? false,
      );
}
