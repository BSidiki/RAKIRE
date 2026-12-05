import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/application/liste_paginee.dart';
import 'package:rakire/core/domain/page.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/format/dates.dart';
import 'package:rakire/core/format/nombres.dart';
import 'package:rakire/features/events/domain/event.dart';

Map<String, dynamic> _json({List<Map<String, dynamic>>? tarifs, String statut = 'PUBLISHED'}) => {
      'id': 'e1',
      'organizer': {'id': 'o', 'username': 'orga', 'displayName': 'Orga'},
      'title': 'Concert au maquis',
      'venue': 'Maquis Le Palmier',
      'city': {'id': '1', 'name': 'Ouagadougou'},
      'startsAt': '2026-10-10T20:00:00Z',
      'status': statut,
      'ticketTypes': tarifs ??
          [
            {'id': 't1', 'name': 'VIP', 'priceXof': 10000, 'remaining': 5},
            {'id': 't2', 'name': 'Entrée', 'priceXof': 2000, 'remaining': 0},
          ],
    };

void main() {
  group('Evenement', () {
    test('lit la fiche et donne le prix le plus bas', () {
      final e = Evenement.fromJson(_json());
      expect(e.titre, 'Concert au maquis');
      expect(e.ville, 'Ouagadougou');
      expect(e.statut, StatutEvenement.publie);
      expect(e.prixMinimum, 2000);
      expect(e.tarifs.last.complet, isTrue);
      expect(e.complet, isFalse, reason: 'il reste des places VIP');
    });

    test('complet quand tous les tarifs le sont', () {
      final e = Evenement.fromJson(_json(tarifs: [
        {'id': 't1', 'name': 'Entrée', 'priceXof': 0, 'remaining': 0},
      ]));
      expect(e.complet, isTrue);
    });

    test('un brouillon se reconnaît', () {
      expect(Evenement.fromJson(_json(statut: 'DRAFT')).statut, StatutEvenement.brouillon);
    });
  });

  group('montantXof', () {
    test('groupe les milliers, sans centimes', () {
      expect(montantXof(2000), '2 000 F CFA');
      expect(montantXof(1500000), '1 500 000 F CFA');
      expect(montantXof(500), '500 F CFA');
    });
    test('zéro, c’est gratuit', () => expect(montantXof(0), 'Gratuit'));
  });

  test('dateEtHeure, en français, sans l’année courante', () {
    final d = DateTime(2026, 10, 10, 20, 5);
    expect(dateEtHeure(d, maintenant: DateTime(2026, 9, 26)), 'sam. 10 oct. · 20:05');
    expect(dateEtHeure(d, maintenant: DateTime(2025, 9, 26)), 'sam. 10 oct. 2026 · 20:05');
  });

  group('verifierBrouillon', () {
    final maintenant = DateTime(2026, 9, 26, 12);
    final demain = DateTime(2026, 9, 27, 20);
    const entree = TarifSaisi(nom: 'Entrée', prixXof: 2000, quantite: 100);

    String? verifier({
      String titre = 'Concert',
      String lieu = 'Maquis',
      String? ville = '1',
      DateTime? debut,
      DateTime? fin,
      List<TarifSaisi> tarifs = const [entree],
    }) =>
        verifierBrouillon(
          titre: titre,
          lieu: lieu,
          villeId: ville,
          debut: debut ?? demain,
          fin: fin,
          tarifs: tarifs,
          maintenant: maintenant,
        );

    test('un brouillon complet passe', () => expect(verifier(), isNull));
    test('une entrée gratuite est permise', () {
      expect(verifier(tarifs: const [TarifSaisi(nom: 'Entrée', prixXof: 0, quantite: 50)]),
          isNull);
    });
    test('refuse ce que le serveur refuserait', () {
      expect(verifier(titre: '  '), isNotNull);
      expect(verifier(titre: 'x' * 151), contains('150'));
      expect(verifier(lieu: ''), isNotNull);
      expect(verifier(ville: null), isNotNull);
      expect(verifier(debut: DateTime(2026, 9, 25)), contains('futur'));
      expect(verifier(fin: DateTime(2026, 9, 27, 18)), contains('fin'));
      expect(verifier(tarifs: const []), isNotNull);
      expect(verifier(tarifs: List.filled(11, entree)), contains('10'));
      expect(verifier(tarifs: const [TarifSaisi(nom: 'X', prixXof: 1000, quantite: 0)]),
          contains('places'));
    });
    test('un prix laissé vide se dit comme tel, pas comme « négatif »', () {
      final msg = verifier(tarifs: const [TarifSaisi(nom: 'X', prixXof: -1, quantite: 5)]);
      expect(msg, contains('Indiquez le prix'));
    });
  });

  group('ListeController', () {
    test('lit page par page, puis s’arrête', () async {
      final appels = <String?>[];
      final provider = NotifierProvider<ListeController<int>, ListeState<int>>(
        () => ListeController<int>((ref, apres) async {
          appels.add(apres);
          return apres == null
              ? const Page(items: [1, 2], nextCursor: 'p2', hasMore: true)
              : const Page(items: [3]);
        }),
      );
      final c = ProviderContainer();
      addTearDown(c.dispose);

      await c.read(provider.notifier).demarrer();
      await c.read(provider.notifier).demarrer();
      await c.read(provider.notifier).chargerLaSuite();
      await c.read(provider.notifier).chargerLaSuite();

      expect(appels, [null, 'p2'], reason: 'un seul démarrage, pas de page au-delà');
      expect(c.read(provider).items, [1, 2, 3]);
    });

    test('une erreur garde ce qui était déjà là', () async {
      var echec = false;
      final provider = NotifierProvider<ListeController<int>, ListeState<int>>(
        () => ListeController<int>((ref, apres) async {
          if (echec) throw ApiError.reseau;
          return const Page(items: [1], nextCursor: 'p2', hasMore: true);
        }),
      );
      final c = ProviderContainer();
      addTearDown(c.dispose);
      await c.read(provider.notifier).demarrer();
      echec = true;
      await c.read(provider.notifier).chargerLaSuite();

      expect(c.read(provider).items, [1]);
      expect(c.read(provider).erreur, isNotNull);
    });
  });
}
