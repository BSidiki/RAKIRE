import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../domain/me.dart';

/// Le compte connecté et la fermeture de session : opérations qui exigent un jeton, donc
/// le client authentifié, contrairement à celles de `AuthApi`.
class MeApi {
  MeApi(this._client);

  final GraphQLClient _client;

  static final String _moi = '''
${AppUser.fragment}
query Me {
  ${Me.fields}
}
''';

  static const String _deconnexion = '''
mutation Logout {
  logout
}
''';

  /// Le compte connecté, ou `null` si le serveur considère la requête comme anonyme.
  Future<Me?> moi() async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_moi),
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
    final donnees = resultat.data?['me'];
    return donnees == null ? null : Me.fromJson(donnees as Map<String, dynamic>);
  }

  /// Révoque le jeton de rafraîchissement de cet appareil.
  ///
  /// Un échec n'empêche pas la déconnexion locale : l'utilisateur a demandé à sortir, et
  /// les jetons de l'appareil sont effacés quoi qu'il arrive.
  Future<void> deconnecter() async {
    await _client.mutate(MutationOptions(document: gql(_deconnexion)));
  }
}
