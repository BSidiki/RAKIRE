import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/errors/api_error.dart';
import '../domain/report.dart';

/// Envoie un signalement au serveur, qui le range dans la file des modérateurs.
class ReportApi {
  ReportApi(this._client);

  final GraphQLClient _client;

  static const String _signaler = r'''
mutation Report($type: TargetType!, $id: ID!, $reason: ReportReason!, $details: String) {
  reportContent(targetType: $type, targetId: $id, reason: $reason, details: $details)
}
''';

  Future<void> signaler(CibleSignalement cible, MotifSignalement motif, {String? details}) async {
    final precisions = details?.trim();
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_signaler),
      variables: {
        'type': cible.type.code,
        'id': cible.id,
        'reason': motif.code,
        if (precisions != null && precisions.isNotEmpty) 'details': precisions,
      },
    ));
    if (resultat.hasException) throw ApiError.depuis(resultat.exception!);
  }
}
