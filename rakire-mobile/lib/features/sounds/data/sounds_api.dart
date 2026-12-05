import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../domain/sound.dart';

/// Les sons : tendances, recherche, fiche d'un son.
///
/// Les vidéos d'un son passent par `FeedApi.parSon`, pour se lire comme un fil.
class SoundsApi {
  SoundsApi(this._client);

  final GraphQLClient _client;

  static final String _fragments = '${AppUser.fragment}\n${Sound.fragment}';

  static final String _tendances = '''
$_fragments
query TrendingSounds(\$first: Int!, \$after: String) {
  trendingSounds(first: \$first, after: \$after) { items { ...SoundCard } nextCursor hasMore }
}
''';

  static final String _recherche = '''
$_fragments
query SearchSounds(\$query: String!, \$first: Int!, \$after: String) {
  searchSounds(query: \$query, first: \$first, after: \$after) {
    items { ...SoundCard } nextCursor hasMore
  }
}
''';

  static final String _son = '''
$_fragments
query Sound(\$id: ID!) { sound(id: \$id) { ...SoundCard } }
''';

  Future<SoundPage> tendances({String? apres, int taille = 20}) async {
    final d = await _lire(_tendances, {'first': taille, if (apres != null) 'after': apres});
    return SoundPage.fromJson(d['trendingSounds'] as Map<String, dynamic>);
  }

  Future<SoundPage> rechercher(String requete, {String? apres, int taille = 20}) async {
    final d = await _lire(_recherche,
        {'query': requete, 'first': taille, if (apres != null) 'after': apres});
    return SoundPage.fromJson(d['searchSounds'] as Map<String, dynamic>);
  }

  /// `null` si le son n'existe pas, ou a été retiré.
  Future<Sound?> son(String id) async {
    final d = await _lire(_son, {'id': id});
    final s = d['sound'];
    return s == null ? null : Sound.fromJson(s as Map<String, dynamic>);
  }

  Future<Map<String, dynamic>> _lire(String document, Map<String, dynamic> variables) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(document),
      variables: variables,
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    if (resultat.hasException) throw ApiError.depuis(resultat.exception!);
    return resultat.data!;
  }
}
