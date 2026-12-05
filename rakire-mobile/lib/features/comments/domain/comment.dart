import '../../../core/domain/user.dart';

/// Un commentaire, de premier niveau ou en réponse.
///
/// Deux niveaux seulement : une réponse ne reçoit pas de réponse. C'est le serveur qui le
/// décide ; l'application se contente de ne pas le proposer.
class VideoComment {
  const VideoComment({
    required this.id,
    required this.author,
    required this.content,
    required this.createdAt,
    this.likeCount = 0,
    this.parentId,
  });

  final String id;
  final AppUser author;
  final String content;
  final DateTime createdAt;
  final int likeCount;
  final String? parentId;

  bool get estUneReponse => parentId != null;

  VideoComment copyWith({int? likeCount}) => VideoComment(
        id: id,
        author: author,
        content: content,
        createdAt: createdAt,
        likeCount: likeCount ?? this.likeCount,
        parentId: parentId,
      );

  factory VideoComment.fromJson(Map<String, dynamic> json) => VideoComment(
        id: json['id'] as String,
        author: AppUser.fromJson(json['author'] as Map<String, dynamic>),
        content: json['content'] as String,
        createdAt: DateTime.parse(json['createdAt'] as String),
        likeCount: (json['likeCount'] as num?)?.toInt() ?? 0,
        parentId: json['parentId'] as String?,
      );

  static const String fragment = '''
fragment CommentCard on Comment {
  id
  content
  likeCount
  parentId
  createdAt
  author { ...UserBase }
}
''';
}

/// Une page de commentaires.
class CommentPage {
  const CommentPage({
    required this.items,
    required this.nextCursor,
    required this.hasMore,
  });

  final List<VideoComment> items;
  final String? nextCursor;
  final bool hasMore;

  factory CommentPage.fromJson(Map<String, dynamic> json) => CommentPage(
        items: ((json['items'] as List?) ?? const [])
            .map((e) => VideoComment.fromJson(e as Map<String, dynamic>))
            .toList(),
        nextCursor: json['nextCursor'] as String?,
        hasMore: json['hasMore'] as bool? ?? false,
      );
}

/// Ce que le serveur accepte pour un commentaire.
class CommentRules {
  const CommentRules._();

  /// Identique au serveur : refuser avant l'envoi évite un aller-retour pour rien.
  static const int longueurMax = 500;
}
