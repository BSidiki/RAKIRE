import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/features/gifts/data/gifts_api.dart';
import 'package:rakire/features/gifts/domain/gift.dart';
import 'package:rakire/features/gifts/presentation/gift_sheet.dart';
import 'package:rakire/features/wallet/application/wallet_controllers.dart';
import 'package:rakire/features/wallet/domain/wallet.dart';
import 'package:rakire/l10n/l10n.dart';

GraphQLClient get _client =>
    GraphQLClient(link: HttpLink('http://localhost/graphql'), cache: GraphQLCache());

const _balafon = Cadeau(
    id: 'g5', nom: 'Balafon', code: 'balafon', iconUrl: 'x', categorie: 'STANDARD', prix: 250);
const _coeur = Cadeau(
    id: 'g1', nom: 'Cœur', code: 'coeur', iconUrl: 'x', categorie: 'STANDARD', prix: 5);

class _Api extends GiftsApi {
  _Api() : super(_client);

  final offerts = <(String, ContexteDuCadeau)>[];

  @override
  Future<List<Cadeau>> catalogue({String? categorie}) async => [_coeur, _balafon];

  @override
  Future<void> offrir(Cadeau cadeau, ContexteDuCadeau contexte, {int quantite = 1}) async =>
      offerts.add((cadeau.id, contexte));
}

void main() {
  test('icône embarquée par le code ; un cadeau inconnu garde son nom et son image', () {
    expect(_balafon.emoji, isNotNull);
    expect(_balafon.libelle, 'Balafon');
    const inconnu = Cadeau(
        id: 'n', nom: 'Nouveauté', code: 'nouveaute', iconUrl: 'https://cdn/x.png',
        categorie: 'STANDARD', prix: 30);
    expect(inconnu.emoji, isNull);
    expect(inconnu.libelle, 'Nouveauté');
  });

  Future<(_Api, List<Cadeau?>)> ouvrir(WidgetTester tester, {required int pieces}) async {
    final api = _Api();
    final rendus = <Cadeau?>[];
    await tester.pumpWidget(ProviderScope(
      overrides: [
        giftsApiProvider.overrideWithValue(api),
        portefeuilleProvider.overrideWith((ref) async => Portefeuille(pieces: pieces, gainsXof: 0)),
      ],
      child: MaterialApp(
        localizationsDelegates: delegues,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Builder(
          builder: (context) => TextButton(
            onPressed: () async => rendus.add(await showModalBottomSheet<Cadeau>(
              context: context,
              isScrollControlled: true,
              builder: (_) => const GiftSheet(
                contexte: ContexteDuCadeau(destinataireId: 'u2', videoId: 'v1'),
                destinataire: 'awa',
              ),
            )),
            child: const Text('ouvrir'),
          ),
        ),
      ),
    ));
    await tester.tap(find.text('ouvrir'));
    await tester.pumpAndSettle();
    return (api, rendus);
  }

  testWidgets('solde insuffisant : dit pourquoi, et n’envoie rien', (tester) async {
    final (api, _) = await ouvrir(tester, pieces: 100);
    await tester.tap(find.text('Balafon'));
    await tester.pumpAndSettle();

    expect(find.text("Vous n'avez pas assez de pièces."), findsOneWidget);
    final bouton = tester.widget<FilledButton>(find.byType(FilledButton));
    expect(bouton.onPressed, isNull);
    expect(api.offerts, isEmpty);
  });

  testWidgets('offrir envoie le cadeau avec son contexte, puis ferme en le rendant',
      (tester) async {
    final (api, rendus) = await ouvrir(tester, pieces: 1000);
    await tester.tap(find.text('Balafon'));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FilledButton));
    await tester.pumpAndSettle();

    expect(api.offerts.single.$1, 'g5');
    expect(api.offerts.single.$2.videoId, 'v1');
    expect(rendus.single?.id, 'g5');
    expect(find.byType(GiftSheet), findsNothing);
  });
}
