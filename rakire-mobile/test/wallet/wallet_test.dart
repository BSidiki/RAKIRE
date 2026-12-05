import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/format/nombres.dart';
import 'package:rakire/features/wallet/application/wallet_controllers.dart';
import 'package:rakire/features/wallet/data/wallet_api.dart';
import 'package:rakire/features/wallet/domain/wallet.dart';

class _Api extends WalletApi {
  _Api()
      : super(GraphQLClient(link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final suivi = StreamController<Paiement>.broadcast();
  String statutRelu = 'PENDING';
  ApiError? echec;
  int soldesLus = 0;

  @override
  Future<Paiement> acheter(String lotId, Operateur operateur, String telephone) async {
    if (echec != null) throw echec!;
    return const Paiement(id: 'p1', statut: 'PENDING', instructions: 'Validez sur votre téléphone');
  }

  @override
  Stream<Paiement> suivre(String id) => suivi.stream;

  @override
  Future<Paiement?> paiement(String id) async => Paiement(id: id, statut: statutRelu);

  @override
  Future<Portefeuille> soldes() async {
    soldesLus++;
    return const Portefeuille(pieces: 0, gainsXof: 0);
  }
}

const _lot = LotDePieces(id: 'l1', pieces: 500, prixXof: 500);

void main() {
  late _Api api;
  late ProviderContainer conteneur;

  setUp(() {
    api = _Api();
    conteneur = ProviderContainer(overrides: [walletApiProvider.overrideWithValue(api)]);
    addTearDown(conteneur.dispose);
    conteneur.listen(achatProvider, (_, _) {});
  });

  Future<void> acheter() => conteneur
      .read(achatProvider.notifier)
      .acheter(_lot, Operateur.orangeMoney, '+22670000000');

  test('lancé, l’achat attend la validation, avec la consigne de l’opérateur', () async {
    await acheter();
    final etat = conteneur.read(achatProvider);
    expect(etat.etape, EtapeAchat.attente);
    expect(etat.paiement?.instructions, 'Validez sur votre téléphone');
  });

  test('la confirmation temps réel conclut l’achat et relit les soldes', () async {
    conteneur.listen(portefeuilleProvider, (_, _) {});
    await acheter();
    await pumpEventQueue();
    final avant = api.soldesLus;

    api.suivi.add(const Paiement(id: 'p1', statut: 'SUCCESS'));
    await pumpEventQueue();

    expect(conteneur.read(achatProvider).etape, EtapeAchat.reussi);
    await pumpEventQueue();
    expect(api.soldesLus, greaterThan(avant), reason: 'les pièces doivent apparaître');
  });

  test('socket muette : la relecture trouve la confirmation quand même', () async {
    api.statutRelu = 'SUCCESS';
    await acheter();
    await pumpEventQueue();
    // La première relecture part dès l'abonnement : la confirmation a pu le précéder.
    expect(conteneur.read(achatProvider).etape, EtapeAchat.reussi);
  });

  test('un refus de l’opérateur termine l’achat en échec', () async {
    await acheter();
    api.suivi.add(const Paiement(id: 'p1', statut: 'FAILED'));
    await pumpEventQueue();
    expect(conteneur.read(achatProvider).etape, EtapeAchat.echoue);
  });

  test('un achat refusé au lancement revient au choix, avec le message', () async {
    api.echec = ApiError('NOT_FOUND');
    await acheter();
    final etat = conteneur.read(achatProvider);
    expect(etat.etape, EtapeAchat.choix);
    expect(etat.erreur, isNotEmpty);
  });

  test('un état final ne revient pas en arrière', () async {
    await acheter();
    api.suivi.add(const Paiement(id: 'p1', statut: 'SUCCESS'));
    await pumpEventQueue();
    api.suivi.add(const Paiement(id: 'p1', statut: 'PENDING'));
    await pumpEventQueue();
    expect(conteneur.read(achatProvider).etape, EtapeAchat.reussi);
  });

  test('bonus des gros lots, 1 pièce = 1 F', () {
    expect(const LotDePieces(id: 'a', pieces: 500, prixXof: 500).bonus, 0);
    expect(const LotDePieces(id: 'b', pieces: 5500, prixXof: 5000).bonus, 500);
  });

  test('libellés des mouvements, et nombres groupés', () {
    final m = Mouvement(
        id: 'm', type: 'GIFT_RECEIVED', piecesDelta: 0, xofDelta: 60, date: DateTime(2026));
    expect(m.libelle, 'Cadeau reçu');
    expect(entierLisible(12500), '12 500');
    expect(entierLisible(200), '200');
  });
}
