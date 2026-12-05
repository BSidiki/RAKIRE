import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/graphql/token_store.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/auth/application/auth_controller.dart';
import 'package:rakire/features/auth/data/me_api.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/features/push/application/push_controller.dart';
import 'package:rakire/features/push/data/devices_api.dart';
import 'package:rakire/features/push/data/messagerie.dart';
import 'package:rakire/features/push/domain/push.dart';

/// Le journal commun des faux : l'ordre des appels compte (retirer avant de fermer).
final _journal = <String>[];

class _Store implements TokenStore {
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
  Future<void> effacer() async {
    _journal.add('session fermée');
    _jetons = null;
  }
}

GraphQLClient get _client =>
    GraphQLClient(link: HttpLink('http://localhost/graphql'), cache: GraphQLCache());

class _MeApi extends MeApi {
  _MeApi() : super(_client);

  @override
  Future<Me?> moi() async => const Me(
        user: AppUser(id: 'u1', username: 'awa', displayName: 'Awa'),
        phone: '+22670000000',
        language: 'fr',
        dataSaver: false,
        unreadNotificationCount: 0,
      );

  @override
  Future<void> deconnecter() async => _journal.add('déconnexion serveur');
}

class _Devices extends DevicesApi {
  _Devices() : super(_client);

  @override
  Future<void> enregistrer(String jeton, String plateforme) async =>
      _journal.add('enregistrer $jeton');

  @override
  Future<void> retirer(String jeton) async => _journal.add('retirer $jeton');
}

class _Messagerie implements Messagerie {
  bool autorise = true;
  final renouvellements = StreamController<String>.broadcast();

  @override
  Future<bool> demanderPermission() async => autorise;

  @override
  Future<String?> jeton() async => 'jeton-1';

  @override
  Stream<String> get jetonsRenouveles => renouvellements.stream;

  @override
  Stream<PushRecu> get auPremierPlan => const Stream.empty();

  @override
  Stream<PushRecu> get ouvertes => const Stream.empty();

  @override
  Future<PushRecu?> ouvertureInitiale() async => null;

  @override
  Future<void> supprimerJeton() async => _journal.add('jeton local supprimé');
}

void main() {
  late _Messagerie messagerie;
  late ProviderContainer conteneur;

  Future<void> connecter() async {
    messagerie = _Messagerie();
    _journal.clear();
    conteneur = ProviderContainer(overrides: [
      tokenStoreProvider.overrideWithValue(_Store()),
      meApiProvider.overrideWithValue(_MeApi()),
      devicesApiProvider.overrideWithValue(_Devices()),
      messagerieProvider.overrideWithValue(messagerie),
    ]);
    addTearDown(conteneur.dispose);
    conteneur.listen(pushControllerProvider, (_, _) {});
    await conteneur.read(authControllerProvider.future);
    await pumpEventQueue();
  }

  test('connecté : le jeton de l’appareil est rattaché au compte', () async {
    await connecter();
    expect(_journal, ['enregistrer jeton-1']);
    expect(conteneur.read(pushControllerProvider), 'jeton-1');
  });

  test('un jeton renouvelé est renvoyé au serveur', () async {
    await connecter();
    messagerie.renouvellements.add('jeton-2');
    await pumpEventQueue();
    expect(_journal.last, 'enregistrer jeton-2');
  });

  test('permission refusée : rien n’est envoyé', () async {
    messagerie = _Messagerie()..autorise = false;
    _journal.clear();
    conteneur = ProviderContainer(overrides: [
      tokenStoreProvider.overrideWithValue(_Store()),
      meApiProvider.overrideWithValue(_MeApi()),
      devicesApiProvider.overrideWithValue(_Devices()),
      messagerieProvider.overrideWithValue(messagerie),
    ]);
    addTearDown(conteneur.dispose);
    conteneur.listen(pushControllerProvider, (_, _) {});
    await conteneur.read(authControllerProvider.future);
    await pumpEventQueue();
    expect(_journal, isEmpty);
  });

  test('se déconnecter retire l’appareil AVANT de fermer la session, puis détruit le jeton',
      () async {
    await connecter();
    _journal.clear();
    await conteneur.read(authControllerProvider.notifier).deconnecter();
    await pumpEventQueue();
    expect(_journal, [
      'retirer jeton-1',
      'déconnexion serveur',
      'session fermée',
      'jeton local supprimé',
    ]);
  });

  test('session perdue sans déconnexion : le jeton local est détruit quand même', () async {
    await connecter();
    _journal.clear();
    // Ce que fait une session expirée ou révoquée : le compte disparaît sans passer par
    // deconnecter(), donc sans pouvoir prévenir le serveur.
    conteneur.read(authControllerProvider.notifier).state = const AsyncData(null);
    await pumpEventQueue();
    expect(_journal, ['jeton local supprimé']);
  });

  test('une notification de duel ouvre le duel ; les autres, les alertes', () {
    expect(PushRecu.depuis({'type': 'DUEL_INVITE', 'targetType': 'DUEL', 'targetId': 'd1'}).duelId,
        'd1');
    expect(PushRecu.depuis({'type': 'LIKE', 'targetType': 'VIDEO', 'targetId': 'v1'}).duelId,
        isNull);
  });
}
