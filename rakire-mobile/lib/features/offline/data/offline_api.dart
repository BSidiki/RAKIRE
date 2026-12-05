import 'dart:async';
import 'dart:io';

import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../feed/domain/video.dart';

/// Le lot à précharger, choisi par le serveur dans un budget d'octets.
class OfflineApi {
  OfflineApi(this._client);

  final GraphQLClient _client;

  static final String _lot = '''
${AppUser.fragment}
${FeedVideo.fragment}
query OfflineBundle(\$max: Long!) { offlineBundle(maxSizeBytes: \$max) { ...VideoCard } }
''';

  /// Les vidéos du lot, **brutes** : elles sont stockées telles quelles pour être
  /// réaffichées sans réseau par [FeedVideo.fromJson].
  Future<List<Map<String, dynamic>>> lot(int budgetOctets) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_lot),
      variables: {'max': budgetOctets},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    if (resultat.hasException) throw ApiError.depuis(resultat.exception!);
    return (resultat.data!['offlineBundle'] as List)
        .map((e) => (e as Map).cast<String, dynamic>())
        .toList();
  }
}

/// Récupère des fichiers sur le réseau (playlists, morceaux, miniatures).
abstract class Telechargeur {
  Future<String> texte(Uri adresse);
  Future<List<int>> octets(Uri adresse);
}

/// Par `dart:io`, sans dépendance de plus : quelques requêtes GET, rien d'autre.
class HttpTelechargeur implements Telechargeur {
  HttpTelechargeur() : _client = HttpClient()..connectionTimeout = const Duration(seconds: 15);

  final HttpClient _client;

  @override
  Future<String> texte(Uri adresse) async =>
      String.fromCharCodes(await octets(adresse));

  @override
  Future<List<int>> octets(Uri adresse) async {
    final requete = await _client.getUrl(adresse);
    final reponse = await requete.close().timeout(const Duration(seconds: 30));
    if (reponse.statusCode != HttpStatus.ok) {
      await reponse.drain<void>();
      throw HttpException('HTTP ${reponse.statusCode}', uri: adresse);
    }
    final morceaux = <int>[];
    await for (final bloc in reponse.timeout(const Duration(seconds: 30))) {
      morceaux.addAll(bloc);
    }
    return morceaux;
  }
}
