import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/page.dart';
import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../feed/domain/video.dart';
import '../domain/queue.dart';

/// La file des signalements et les décisions. Réservé aux modérateurs, côté serveur.
class ModerationApi {
  ModerationApi(this._client);

  final GraphQLClient _client;

  static final String _file = '''
${AppUser.fragment}
${FeedVideo.fragment}
${SignalementEnFile.fragment}
query Queue(\$first: Int!, \$after: String) {
  reportsQueue(first: \$first, after: \$after) { items { ...QueueReport } nextCursor hasMore }
}
''';

  static const String _trancher = r'''
mutation Resolve($id: ID!, $action: ModerationAction!, $note: String) {
  resolveReport(id: $id, action: $action, note: $note) { id status }
}
''';

  Future<Page<SignalementEnFile>> file({String? apres, int taille = 20}) async {
    final r = await _client.query(QueryOptions(
      document: gql(_file),
      variables: {'first': taille, if (apres != null) 'after': apres},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    if (r.hasException) throw ApiError.depuis(r.exception!);
    final page = r.data!['reportsQueue'] as Map<String, dynamic>;
    return Page(
      items: (page['items'] as List)
          .map((e) => SignalementEnFile.fromJson(e as Map<String, dynamic>))
          .toList(),
      nextCursor: page['nextCursor'] as String?,
      hasMore: page['hasMore'] as bool? ?? false,
    );
  }

  Future<void> trancher(String signalementId, Decision decision, {String? note}) async {
    final propre = note?.trim();
    final r = await _client.mutate(MutationOptions(
      document: gql(_trancher),
      variables: {
        'id': signalementId,
        'action': decision.code,
        if (propre != null && propre.isNotEmpty) 'note': propre,
      },
    ));
    if (r.hasException) throw ApiError.depuis(r.exception!);
  }
}
