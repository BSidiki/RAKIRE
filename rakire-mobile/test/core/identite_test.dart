import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/graphql/token_store.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/auth/application/auth_controller.dart';
import 'package:rakire/features/auth/data/me_api.dart';
import 'package:rakire/features/auth/domain/me.dart';

class _StoreEnMemoire implements TokenStore {
  StoredTokens? _jetons = StoredTokens(
    accessToken: 'a',
    refreshToken: 'r',
    expiresAt: DateTime.now().add(const Duration(minutes: 10)),
  );

  @override
  Future<StoredTokens?> lire() async => _jetons;

  @override
  Future<void> ecrire(StoredTokens jetons) async => _jetons = jetons;

  @override
  Future<void> effacer() async => _jetons = null;
}

class _MeApiFactice extends MeApi {
  _MeApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  @override
  Future<Me?> moi() async => null;

  @override
  Future<void> deconnecter() async {}
}

/// Le client GraphQL — et sa socket temps réel — ne survivent pas à un changement d'identité.
///
/// La socket s'identifie une seule fois, à son ouverture. Si elle survivait à la
/// déconnexion, la personne suivante sur le même téléphone — cas courant, un téléphone
/// partagé ou prêté — recevrait les notifications de la précédente.
void main() {
  test('se deconnecter remplace le client, donc ferme la socket', () async {
    final conteneur = ProviderContainer(overrides: [
      tokenStoreProvider.overrideWithValue(_StoreEnMemoire()),
      meApiProvider.overrideWithValue(_MeApiFactice()),
    ]);
    addTearDown(conteneur.dispose);
    await conteneur.read(authControllerProvider.future);

    final avant = conteneur.read(graphQlClientProvider);
    await conteneur.read(authControllerProvider.notifier).deconnecter();
    final apres = conteneur.read(graphQlClientProvider);

    expect(identical(avant, apres), isFalse,
        reason: 'un client neuf, donc une socket neuve sans l’identite precedente');
  });
}
