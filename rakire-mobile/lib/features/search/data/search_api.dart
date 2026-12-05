import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';

/// Une page de comptes trouvés.
class UserPage {
  const UserPage({required this.items, this.nextCursor, this.hasMore = false});

  final List<AppUser> items;
  final String? nextCursor;
  final bool hasMore;

  factory UserPage.fromJson(Map<String, dynamic> json) => UserPage(
        items: ((json['items'] as List?) ?? const [])
            .map((e) => AppUser.fromJson(e as Map<String, dynamic>))
            .toList(),
        nextCursor: json['nextCursor'] as String?,
        hasMore: json['hasMore'] as bool? ?? false,
      );
}

/// La loupe : comptes, et bientôt sons.
class SearchApi {
  SearchApi(this._client);

  final GraphQLClient _client;

  static final String _comptes = '''
${AppUser.fragment}
query SearchUsers(\$query: String!, \$first: Int!, \$after: String) {
  searchUsers(query: \$query, first: \$first, after: \$after) {
    items { ...UserBase }
    nextCursor
    hasMore
  }
}
''';

  Future<UserPage> comptes(String requete, {String? apres, int taille = 20}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_comptes),
      variables: {'query': requete, 'first': taille, if (apres != null) 'after': apres},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    if (resultat.hasException) throw ApiError.depuis(resultat.exception!);
    return UserPage.fromJson(resultat.data!['searchUsers'] as Map<String, dynamic>);
  }
}
