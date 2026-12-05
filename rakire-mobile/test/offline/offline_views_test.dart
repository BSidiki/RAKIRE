import 'dart:async';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/auth/application/auth_controller.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/features/feed/data/feed_api.dart';
import 'package:rakire/features/offline/application/offline_controller.dart';
import 'package:rakire/features/offline/data/offline_store.dart';

class _FeedApiFactice extends FeedApi {
  _FeedApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final lots = <List<Map<String, dynamic>>>[];
  bool horsReseau = false;

  /// Si posé, l'envoi attend qu'on le libère : permet de signaler une vue pendant l'envoi.
  Completer<void>? bloquer;

  @override
  Future<void> enregistrerLesVues(List<Map<String, dynamic>> evenements) async {
    if (bloquer != null) await bloquer!.future;
    if (horsReseau) throw ApiError.reseau;
    lots.add(evenements);
  }
}

class _AuthFactice extends AuthController {
  @override
  Future<Me?> build() async => const Me(
        user: AppUser(id: 'u1', username: 'sidiki', displayName: 'Sidiki'),
        phone: '+22670000000',
        language: 'fr',
        dataSaver: false,
        unreadNotificationCount: 0,
      );
}

/// Voir offline_controller_test.dart : Windows tient parfois un fichier supprimé un instant.
Future<void> _supprimer(Directory dossier) async {
  for (var essai = 0; essai < 5; essai++) {
    if (!await dossier.exists()) return;
    try {
      await dossier.delete(recursive: true);
      return;
    } on FileSystemException {
      await Future<void>.delayed(const Duration(milliseconds: 100));
    }
  }
}

/// Les visionnages faits sans réseau sont gardés, puis remontés. Sans eux, un créateur
/// regardé hors-ligne ne serait jamais compté.
void main() {
  late Directory dossier;
  late _FeedApiFactice api;
  late ProviderContainer conteneur;

  setUp(() async {
    dossier = await Directory.systemTemp.createTemp('vues_');
    api = _FeedApiFactice();
    conteneur = ProviderContainer(overrides: [
      offlineStoreProvider.overrideWith((ref) async => OfflineStore(dossier)),
      feedApiProvider.overrideWithValue(api),
      authControllerProvider.overrideWith(_AuthFactice.new),
    ]);
    await conteneur.read(authControllerProvider.future);
  });
  tearDown(() async {
    conteneur.dispose();
    await _supprimer(dossier);
  });

  OfflineController controleur() => conteneur.read(offlineControllerProvider.notifier);
  Future<List<Map<String, dynamic>>> enAttente() => OfflineStore(dossier).lireVues();

  test('un visionnage hors-ligne est gardé, marqué hors-ligne, puis envoyé', () async {
    await controleur().signalerVue(videoId: 'v1', dureeVueMs: 4000, termine: true);
    expect((await enAttente()).single['offline'], isTrue);

    await controleur().envoyerLesVues();

    expect(api.lots.single.single['videoId'], 'v1');
    expect(await enAttente(), isEmpty);
  });

  test('sans réseau, rien n’est perdu', () async {
    await controleur().signalerVue(videoId: 'v1', dureeVueMs: 4000, termine: false);
    api.horsReseau = true;
    await controleur().envoyerLesVues();
    expect(await enAttente(), hasLength(1));
  });

  test('un visionnage vide n’est pas gardé', () async {
    await controleur().signalerVue(videoId: 'v1', dureeVueMs: 0, termine: false);
    expect(await enAttente(), isEmpty);
  });

  test('par lots de 200 au plus, comme l’accepte le serveur', () async {
    await OfflineStore(dossier).ecrireVues([
      for (var i = 0; i < 450; i++)
        {
          'videoId': 'v$i',
          'watchMs': 1000,
          'completed': false,
          'offline': true,
          'watchedAt': DateTime.now().toUtc().toIso8601String(),
        },
    ]);
    await controleur().envoyerLesVues();
    expect(api.lots.map((l) => l.length), [200, 200, 50]);
    expect(await enAttente(), isEmpty);
  });

  test('au-delà de trente jours, le serveur refuserait : on ne les envoie pas', () async {
    await OfflineStore(dossier).ecrireVues([
      {
        'videoId': 'vieille',
        'watchMs': 1000,
        'completed': false,
        'offline': true,
        'watchedAt':
            DateTime.now().toUtc().subtract(const Duration(days: 31)).toIso8601String(),
      },
    ]);
    await controleur().envoyerLesVues();
    expect(api.lots, isEmpty);
    expect(await enAttente(), isEmpty);
  });

  test('un visionnage signalé pendant un envoi n’est pas effacé par celui-ci', () async {
    await controleur().signalerVue(videoId: 'v1', dureeVueMs: 4000, termine: false);
    api.bloquer = Completer<void>();
    final envoi = controleur().envoyerLesVues();
    await Future<void>.delayed(const Duration(milliseconds: 20));

    await controleur().signalerVue(videoId: 'v2', dureeVueMs: 3000, termine: false);
    api.bloquer!.complete();
    api.bloquer = null;
    await envoi;

    // v1 est parti ; v2, arrivé pendant l'envoi, part au tour suivant de la même boucle.
    final envoyes = api.lots.expand((l) => l).map((v) => v['videoId']).toList();
    expect(envoyes, containsAll(['v1', 'v2']));
    expect(await enAttente(), isEmpty);
  });
}
