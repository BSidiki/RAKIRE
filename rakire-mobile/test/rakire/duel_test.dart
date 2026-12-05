import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/format/dates.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/rakire/application/rakire_controllers.dart';
import 'package:rakire/features/rakire/data/rakire_api.dart';
import 'package:rakire/features/rakire/domain/duel.dart';

const _awa = AppUser(id: 'awa', username: 'awa', displayName: 'Awa');
const _kouka = AppUser(id: 'kouka', username: 'kouka', displayName: 'Kouka');
final _fin = DateTime.now().add(const Duration(hours: 3));

Duel _duel({
  int pourAwa = 0,
  int pourKouka = 0,
  DuelStatut statut = DuelStatut.actif,
  DateTime? finDuVote,
  String? monVote,
}) =>
    Duel(
      id: 'd1',
      alliance: const Alliance(id: '1', groupeA: 'Groupe test A', groupeB: 'Groupe test B'),
      defieur: _awa,
      adversaire: _kouka,
      statut: statut,
      expireLe: DateTime.now().add(const Duration(hours: 48)),
      finDuVote: finDuVote ?? _fin,
      votesDefieur: pourAwa,
      votesAdversaire: pourKouka,
      monVoteId: monVote,
    );

class _ApiFactice extends RakireApi {
  _ApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final flux = StreamController<Map<String, dynamic>>();
  Duel? relu = _duel();
  ApiError? refusDuVote;
  int votes = 0;

  @override
  Stream<Map<String, dynamic>> scores(String duelId) => flux.stream;

  @override
  Future<Duel?> duel(String id) async => relu;

  @override
  Future<Duel> voter(String duelId, String pourQui) async {
    votes++;
    if (refusDuVote != null) throw refusDuVote!;
    return _duel(pourAwa: 1, monVote: pourQui);
  }

  @override
  Future<List<Duel>> invitations() async =>
      [_duel(statut: DuelStatut.enAttente)];

  @override
  Future<DuelPage> enCours({String? apres, int taille = 20}) async =>
      DuelPage(items: [_duel()], nextCursor: null, hasMore: false);
}

void main() {
  group('Duel', () {
    test('les pourcentages font toujours 100, et rien avant le premier vote', () {
      expect(_duel().pourcentDefieur, isNull);
      final d = _duel(pourAwa: 1, pourKouka: 2);
      expect(d.pourcentDefieur, 33);
      expect(d.pourcentAdversaire, 67);
      expect(d.pourcentDefieur! + d.pourcentAdversaire!, 100);
    });

    test('un participant ne vote pas, ni celui qui a déjà voté', () {
      final maintenant = DateTime.now();
      expect(_duel().peutVoter('awa', maintenant), isFalse);
      expect(_duel().peutVoter('kouka', maintenant), isFalse);
      expect(_duel().peutVoter('spectateur', maintenant), isTrue);
      expect(_duel(monVote: 'awa').peutVoter('spectateur', maintenant), isFalse);
    });

    test('le vote se ferme à l’heure, même si le serveur n’a pas encore clôturé', () {
      final passe = _duel(finDuVote: DateTime.now().subtract(const Duration(seconds: 1)));
      expect(passe.voteOuvert(DateTime.now()), isFalse);
      expect(_duel(statut: DuelStatut.enAttente).voteOuvert(DateTime.now()), isFalse);
    });

    test('une mise à jour en direct garde mon vote', () {
      // La diffusion est commune à tous : elle ne sait pas pour qui j'ai voté.
      final maj = _duel(monVote: 'kouka').avecScores({
        'id': 'd1',
        'status': 'FINISHED',
        'challengerVotes': 4,
        'opponentVotes': 5,
        'winner': {'id': 'kouka'},
      });
      expect(maj.monVoteId, 'kouka');
      expect(maj.votesAdversaire, 5);
      expect(maj.statut, DuelStatut.termine);
      expect(maj.gagnant?.username, 'kouka');
    });

    test('l’alliance est le titre ; les côtés restent des personnes', () {
      final d = _duel();
      expect(d.alliance.titre, 'Groupe test A – Groupe test B');
      expect(d.defieur.username, 'awa');
    });
  });

  group('tempsRestant', () {
    final t0 = DateTime(2026, 9, 25, 12);
    test('heures, minutes, secondes', () {
      expect(tempsRestant(t0.add(const Duration(hours: 3, minutes: 12, seconds: 45)),
          maintenant: t0), '03:12:45');
    });
    test('au-delà d’un jour', () {
      expect(tempsRestant(t0.add(const Duration(days: 1, hours: 2, minutes: 5)),
          maintenant: t0), '1 j 02:05');
    });
    test('jamais négatif', () {
      expect(tempsRestant(t0.subtract(const Duration(minutes: 1)), maintenant: t0),
          '00:00:00');
    });
  });

  group('DuelController', () {
    late _ApiFactice api;
    late ProviderContainer conteneur;

    setUp(() {
      api = _ApiFactice();
      conteneur = ProviderContainer(overrides: [rakireApiProvider.overrideWithValue(api)]);
    });
    tearDown(() => conteneur.dispose());

    DuelController controleur() {
      conteneur.listen(duelControllerProvider('d1'), (_, _) {});
      return conteneur.read(duelControllerProvider('d1').notifier);
    }

    test('les scores arrivent en direct', () async {
      final c = controleur();
      await c.ouvrir();
      api.flux.add({'id': 'd1', 'challengerVotes': 7, 'opponentVotes': 3, 'status': 'ACTIVE'});
      await Future<void>.delayed(Duration.zero);
      expect(conteneur.read(duelControllerProvider('d1')).duel!.pourcentDefieur, 70);
    });

    test('les scores d’un autre duel sont ignorés', () async {
      final c = controleur();
      await c.ouvrir();
      api.flux.add({'id': 'autre', 'challengerVotes': 9, 'opponentVotes': 0});
      await Future<void>.delayed(Duration.zero);
      expect(conteneur.read(duelControllerProvider('d1')).duel!.totalVotes, 0);
    });

    test('voter enregistre mon choix', () async {
      final c = controleur();
      await c.ouvrir();
      expect(await c.voter('awa'), isNull);
      expect(conteneur.read(duelControllerProvider('d1')).duel!.monVoteId, 'awa');
    });

    test('déjà voté ailleurs : le message, puis le vrai état relu', () async {
      final c = controleur();
      await c.ouvrir();
      api.refusDuVote = ApiError('ALREADY_VOTED');
      api.relu = _duel(pourKouka: 1, monVote: 'kouka');

      final message = await c.voter('awa');
      await Future<void>.delayed(Duration.zero);

      expect(message, 'Vous avez déjà voté pour ce duel.');
      final etat = conteneur.read(duelControllerProvider('d1'));
      expect(etat.enVote, isFalse);
      expect(etat.duel!.monVoteId, 'kouka');
    });

    test('un duel disparu (alliance suspendue) est dit introuvable', () async {
      api.relu = null;
      final c = controleur();
      await c.ouvrir();
      expect(conteneur.read(duelControllerProvider('d1')).introuvable, isTrue);
    });
  });

  test('l’onglet Rakiré lit invitations et duels en cours', () async {
    final api = _ApiFactice();
    final conteneur =
        ProviderContainer(overrides: [rakireApiProvider.overrideWithValue(api)]);
    addTearDown(conteneur.dispose);
    conteneur.listen(rakireHubProvider, (_, _) {});

    await conteneur.read(rakireHubProvider.notifier).rafraichir();

    final etat = conteneur.read(rakireHubProvider);
    expect(etat.charge, isTrue);
    expect(etat.invitations, hasLength(1));
    expect(etat.enCours, hasLength(1));
  });
}
