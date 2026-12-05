import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/features/live/application/live_controllers.dart';
import 'package:rakire/features/live/data/live_api.dart';
import 'package:rakire/features/live/domain/live.dart';

const _hote = AppUser(id: 'h', username: 'hote', displayName: 'Hôte');
const _awa = AppUser(id: 'a', username: 'awa', displayName: 'Awa');

class _Api extends LiveApi {
  _Api() : super(GraphQLClient(link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final flux = StreamController<ActiviteDeDirect>.broadcast();
  String? adresse;
  int fichesLues = 0;
  final bannis = <String>[];

  @override
  Future<Direct?> fiche(String id) async {
    fichesLues++;
    return Direct(id: id, hote: _hote, statut: 'LIVE', adresseDeLecture: adresse, spectateurs: 3);
  }

  @override
  Stream<ActiviteDeDirect> activite(String liveId) => flux.stream;

  @override
  Future<void> bannir(String liveId, String userId) async => bannis.add(userId);
}

MessageDuChat _message(int i, {AppUser auteur = _awa}) =>
    MessageDuChat(id: 'm$i', auteur: auteur, contenu: 'message $i');

void main() {
  test('la clé voyage à part du chemin : racine + « id?key=clé »', () {
    const o = OuvertureDeDirect(
      direct: Direct(id: 'd1', hote: _hote, statut: 'LIVE'),
      adresse: 'rtmp://diffusion:1935/live/d1',
      cle: 'a+b/c',
    );
    final (racine, cleDeFlux) = o.rtmp;
    expect(racine, 'rtmp://diffusion:1935/live');
    expect(cleDeFlux, 'd1?key=a%2Bb%2Fc');
  });

  test('lecture des événements du serveur, et un type inconnu ignoré', () {
    final chat = LiveApi.lireActivite({
      'type': 'CHAT',
      'message': {
        'id': 'm',
        'content': 'Bonsoir',
        'author': {'id': 'a', 'username': 'awa', 'displayName': 'Awa'},
      },
    });
    expect(chat, isA<MessageDuChat>());
    final cadeau = LiveApi.lireActivite({
      'type': 'GIFT',
      'gift': {
        'id': 'g',
        'quantity': 2,
        'sender': {'id': 'a', 'username': 'awa', 'displayName': 'Awa'},
        'gift': {
          'id': '5', 'name': 'Balafon', 'code': 'balafon', 'iconUrl': 'x',
          'category': 'STANDARD', 'coinCost': 250,
        },
      },
    });
    expect((cadeau as CadeauDuDirect).cadeau.code, 'balafon');
    expect(cadeau.quantite, 2);
    expect(LiveApi.lireActivite({'type': 'VIEWERS', 'viewerCount': 12}), isA<Spectateurs>());
    expect(LiveApi.lireActivite({'type': 'ENDED'}), isA<FinDuDirect>());
    expect(LiveApi.lireActivite({'type': 'NOUVEAUTE'}), isNull);
  });

  group('DirectController', () {
    late _Api api;
    late ProviderContainer conteneur;

    setUp(() async {
      api = _Api();
      conteneur = ProviderContainer(overrides: [liveApiProvider.overrideWithValue(api)]);
      addTearDown(conteneur.dispose);
      conteneur.listen(directProvider('d1'), (_, _) {});
      await pumpEventQueue();
    });

    DirectState etat() => conteneur.read(directProvider('d1'));

    test('le chat ne garde que les derniers messages', () async {
      for (var i = 0; i < ChatRules.gardes + 20; i++) {
        api.flux.add(_message(i));
      }
      await pumpEventQueue();
      expect(etat().messages, hasLength(ChatRules.gardes));
      expect(etat().messages.last.id, 'm${ChatRules.gardes + 19}');
    });

    test('les spectateurs suivent le serveur ; l’image arrivée, la fiche est relue', () async {
      final avant = api.fichesLues;
      api.adresse = 'http://diffusion/live/d1/index.m3u8';
      api.flux.add(const Spectateurs(7));
      await pumpEventQueue();
      expect(etat().spectateurs, 7);
      expect(api.fichesLues, greaterThan(avant));
      expect(etat().direct?.adresseDeLecture, isNotNull);
    });

    test('un cadeau passe par le flux d’animation, pas par l’état', () async {
      final recus = <CadeauDuDirect>[];
      conteneur.read(directProvider('d1').notifier).cadeaux.listen(recus.add);
      final c = LiveApi.lireActivite({
        'type': 'GIFT',
        'gift': {
          'id': 'g', 'quantity': 1,
          'sender': {'id': 'a', 'username': 'awa', 'displayName': 'Awa'},
          'gift': {'id': '1', 'name': 'Cœur', 'code': 'coeur', 'iconUrl': 'x',
            'category': 'STANDARD', 'coinCost': 5},
        },
      })!;
      api.flux.add(c);
      await pumpEventQueue();
      expect(recus, hasLength(1));
    });

    test('la fin du direct est annoncée', () async {
      api.flux.add(const FinDuDirect());
      await pumpEventQueue();
      expect(etat().termine, isTrue);
    });

    test('bannir retire aussi les messages de la personne', () async {
      api.flux
        ..add(_message(1))
        ..add(_message(2, auteur: _hote));
      await pumpEventQueue();
      await conteneur.read(directProvider('d1').notifier).bannir('a');
      expect(api.bannis, ['a']);
      expect(etat().messages.map((m) => m.auteur.id), ['h']);
    });
  });
}
