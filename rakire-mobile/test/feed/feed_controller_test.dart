import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/feed/application/feed_controller.dart';
import 'package:rakire/features/feed/data/feed_api.dart';
import 'package:rakire/features/feed/domain/video.dart';

/// Une API qui compte les appels sans rien envoyer.
class _FeedApiFactice extends FeedApi {
  _FeedApiFactice()
      : super(GraphQLClient(
          link: HttpLink('http://localhost/graphql'),
          cache: GraphQLCache(),
        ));

  int appels = 0;

  @override
  Future<VideoPage> pourToi({String? apres, required int taille}) async {
    appels++;
    return const VideoPage(items: [], nextCursor: null, hasMore: false);
  }
}

void main() {
  late _FeedApiFactice api;
  late ProviderContainer conteneur;

  setUp(() {
    api = _FeedApiFactice();
    conteneur = ProviderContainer(
      overrides: [feedApiProvider.overrideWithValue(api)],
    );
  });

  tearDown(() => conteneur.dispose());

  test("lire le fil ne declenche aucun chargement", () async {
    // Le point du test : charger depuis build() revenait a modifier un provider pendant
    // la construction du widget qui le lit, ce qui plantait sur un element demonte
    // (« _lifecycleState != defunct »). Le chargement appartient a l'ecran.
    final etat = conteneur.read(pourToiFeedProvider);

    expect(etat.estVide, isTrue);
    expect(etat.chargement, isTrue, reason: "l'ecran doit montrer une attente");
    expect(api.appels, 0);
  });

  test('demarrer ne charge qu une seule fois', () async {
    // L'ecran est reconstruit a chaque bascule d'onglet et rappelle demarrer : sans
    // garde, le fil serait recharge et la position de lecture perdue.
    final controleur = conteneur.read(pourToiFeedProvider.notifier);

    await controleur.demarrer();
    await controleur.demarrer();
    await controleur.demarrer();

    expect(api.appels, 1);
  });

  test('rafraichir recharge, lui, a chaque appel', () async {
    final controleur = conteneur.read(pourToiFeedProvider.notifier);

    await controleur.demarrer();
    await controleur.rafraichir();

    expect(api.appels, 2);
    expect(conteneur.read(pourToiFeedProvider).chargement, isFalse);
  });

  test('une page vide laisse un fil vide sans erreur', () async {
    await conteneur.read(pourToiFeedProvider.notifier).demarrer();

    final etat = conteneur.read(pourToiFeedProvider);
    expect(etat.estVide, isTrue);
    expect(etat.erreur, isNull);
    expect(etat.hasMore, isFalse);
  });
}
