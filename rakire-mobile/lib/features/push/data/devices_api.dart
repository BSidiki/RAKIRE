import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';

/// Les appareils qui reçoivent les notifications push du compte.
class DevicesApi {
  DevicesApi(this._client);

  final GraphQLClient _client;

  static const String _enregistrer = r'''
mutation RegisterDevice($token: String!, $platform: DevicePlatform!) {
  registerDevice(token: $token, platform: $platform)
}''';

  static const String _retirer = r'''
mutation UnregisterDevice($token: String!) { unregisterDevice(token: $token) }''';

  /// Rattache cet appareil au compte connecté. Un jeton déjà connu du serveur, laissé par
  /// un autre compte sur ce téléphone, passe au compte connecté.
  Future<void> enregistrer(String jeton, String plateforme) =>
      _muter(_enregistrer, {'token': jeton, 'platform': plateforme});

  /// Détache cet appareil du compte connecté.
  Future<void> retirer(String jeton) => _muter(_retirer, {'token': jeton});

  Future<void> _muter(String document, Map<String, dynamic> variables) async {
    final resultat = await _client
        .mutate(MutationOptions(document: gql(document), variables: variables));
    if (resultat.hasException) throw ApiError.depuis(resultat.exception!);
  }
}

final devicesApiProvider =
    Provider<DevicesApi>((ref) => DevicesApi(ref.watch(graphQlClientProvider)));

/// Le jeton de cet appareil tel qu'enregistré auprès du serveur, ou `null`.
///
/// Tenu à part du contrôleur de push : la déconnexion doit le lire, et le contrôleur, lui,
/// écoute l'authentification — les relier directement formerait un cycle.
class JetonEnregistre extends Notifier<String?> {
  @override
  String? build() => null;

  void retenir(String? jeton) => state = jeton;
}

final jetonEnregistreProvider =
    NotifierProvider<JetonEnregistre, String?>(JetonEnregistre.new);

/// Détache cet appareil du compte connecté, à la déconnexion volontaire et **avant** la
/// fermeture de la session. Ne lève jamais : se déconnecter doit toujours aboutir.
Future<void> oublierCetAppareil(Ref ref) async {
  final jeton = ref.read(jetonEnregistreProvider);
  if (jeton == null) return;
  try {
    await ref.read(devicesApiProvider).retirer(jeton);
  } catch (_) {
    // Le jeton sera de toute façon détruit sur le téléphone juste après.
  }
}
