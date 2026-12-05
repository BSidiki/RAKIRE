import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../domain/comment.dart';

/// Les commentaires d'une vidéo : lecture, écriture, suppression, like.
class CommentsApi {
  CommentsApi(this._client);

  final GraphQLClient _client;

  static final String _commentaires = '''
${AppUser.fragment}
${VideoComment.fragment}
query Comments(\$videoId: ID!, \$first: Int!, \$after: String) {
  video(id: \$videoId) {
    id
    comments(first: \$first, after: \$after) {
      items { ...CommentCard }
      nextCursor
      hasMore
    }
  }
}
''';

  static final String _reponses = '''
${AppUser.fragment}
${VideoComment.fragment}
query Replies(\$commentId: ID!, \$first: Int!, \$after: String) {
  comment(id: \$commentId) {
    id
    replies(first: \$first, after: \$after) {
      items { ...CommentCard }
      nextCursor
      hasMore
    }
  }
}
''';

  static final String _ajouter = '''
${AppUser.fragment}
${VideoComment.fragment}
mutation AddComment(\$videoId: ID!, \$content: String!, \$parentId: ID) {
  addComment(videoId: \$videoId, content: \$content, parentId: \$parentId) {
    ...CommentCard
  }
}
''';

  static const String _supprimer = '''
mutation DeleteComment(\$id: ID!) { deleteComment(id: \$id) }
''';

  static final String _aimer = '''
${AppUser.fragment}
${VideoComment.fragment}
mutation LikeComment(\$id: ID!) { likeComment(id: \$id) { ...CommentCard } }
''';

  /// Commentaires de premier niveau, du plus récent au plus ancien.
  Future<CommentPage> commentaires(String videoId,
      {String? apres, int taille = 20}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_commentaires),
      variables: {
        'videoId': videoId,
        'first': taille,
        if (apres != null) 'after': apres,
      },
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    final video = resultat.data?['video'] as Map<String, dynamic>?;
    if (video == null) {
      // Vidéo retirée ou devenue privée entre-temps : aucun commentaire à montrer.
      return const CommentPage(items: [], nextCursor: null, hasMore: false);
    }
    return CommentPage.fromJson(video['comments'] as Map<String, dynamic>);
  }

  /// Réponses à un commentaire, chargées seulement à la demande.
  ///
  /// Les charger avec chaque commentaire ferait payer ces octets pour des fils que
  /// personne n'ouvre.
  Future<CommentPage> reponses(String commentId,
      {String? apres, int taille = 20}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_reponses),
      variables: {
        'commentId': commentId,
        'first': taille,
        if (apres != null) 'after': apres,
      },
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    final commentaire = resultat.data?['comment'] as Map<String, dynamic>?;
    if (commentaire == null) {
      // Commentaire supprimé entre-temps, ou vidéo devenue invisible.
      return const CommentPage(items: [], nextCursor: null, hasMore: false);
    }
    return CommentPage.fromJson(commentaire['replies'] as Map<String, dynamic>);
  }

  Future<VideoComment> ajouter(String videoId, String contenu,
      {String? parentId}) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_ajouter),
      variables: {
        'videoId': videoId,
        'content': contenu,
        if (parentId != null) 'parentId': parentId,
      },
    ));
    _verifier(resultat);
    return VideoComment.fromJson(
        resultat.data!['addComment'] as Map<String, dynamic>);
  }

  Future<void> supprimer(String commentId) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_supprimer),
      variables: {'id': commentId},
    ));
    _verifier(resultat);
  }

  Future<VideoComment> aimer(String commentId) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_aimer),
      variables: {'id': commentId},
    ));
    _verifier(resultat);
    return VideoComment.fromJson(
        resultat.data!['likeComment'] as Map<String, dynamic>);
  }

  void _verifier(QueryResult resultat) {
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
  }
}
