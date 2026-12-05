import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../domain/leaderboard.dart';

/// Les classements, recalculés chaque heure par le serveur.
class RankingsApi {
  RankingsApi(this._client);

  final GraphQLClient _client;

  static const String _champs = '''
periodStart
city { name }
entries { rank score user { ...UserBase } }
''';

  static final String _ville = '''
${AppUser.fragment}
query CityLeaderboard(\$lieu: ID!, \$period: RankingPeriod!) {
  cityLeaderboard(cityId: \$lieu, period: \$period, first: 50) { $_champs }
}
''';

  static final String _pays = '''
${AppUser.fragment}
query CountryLeaderboard(\$lieu: String!, \$period: RankingPeriod!) {
  countryLeaderboard(countryCode: \$lieu, period: \$period, first: 50) { $_champs }
}
''';

  Future<Leaderboard> palmares(RequeteClassement requete) async {
    final ville = requete.portee == Portee.ville;
    final resultat = await _client.query(QueryOptions(
      document: gql(ville ? _ville : _pays),
      variables: {
        'lieu': requete.lieu,
        'period': requete.periode == Periode.semaine ? 'WEEK' : 'MONTH',
      },
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    if (resultat.hasException) throw ApiError.depuis(resultat.exception!);
    return Leaderboard.fromJson(resultat.data![ville ? 'cityLeaderboard' : 'countryLeaderboard']
        as Map<String, dynamic>);
  }
}
