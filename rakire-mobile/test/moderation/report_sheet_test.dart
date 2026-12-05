import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/moderation/data/report_api.dart';
import 'package:rakire/features/moderation/domain/report.dart';
import 'package:rakire/features/moderation/presentation/report_sheet.dart';
import 'package:rakire/l10n/l10n.dart';

class _ApiFactice extends ReportApi {
  _ApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final recus = <(CibleSignalement, MotifSignalement, String?)>[];
  ApiError? echec;

  @override
  Future<void> signaler(CibleSignalement cible, MotifSignalement motif, {String? details}) async {
    if (echec != null) throw echec!;
    recus.add((cible, motif, details));
  }
}

/// Tout contenu doit pouvoir être signalé (règle 4.6).
void main() {
  late _ApiFactice api;

  Future<void> ouvrir(WidgetTester tester, CibleSignalement cible) async {
    api = _ApiFactice();
    await tester.pumpWidget(ProviderScope(
      overrides: [reportApiProvider.overrideWithValue(api)],
      child: MaterialApp(
        localizationsDelegates: delegues,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Builder(
          builder: (context) => TextButton(
            onPressed: () => signaler(context, cible),
            child: const Text('ouvrir'),
          ),
        ),
      ),
    ));
    await tester.tap(find.text('ouvrir'));
    await tester.pumpAndSettle();
  }

  Finder bouton() => find.widgetWithText(FilledButton, 'Envoyer le signalement');

  testWidgets('rien ne part sans motif, puis motif et précisions arrivent au serveur',
      (tester) async {
    await ouvrir(tester, const CibleSignalement(TypeDeCible.video, 'v1'));
    expect(find.text('Signaler cette vidéo'), findsOneWidget);
    expect(tester.widget<FilledButton>(bouton()).onPressed, isNull);

    await tester.tap(find.text('Harcèlement ou moquerie'));
    await tester.pump();
    await tester.enterText(find.byType(TextField), '  taquinerie hors duel  ');
    await tester.ensureVisible(bouton());
    await tester.tap(bouton());
    await tester.pumpAndSettle();

    final (cible, motif, details) = api.recus.single;
    expect(cible.type.code, 'VIDEO');
    expect(cible.id, 'v1');
    expect(motif.code, 'HARASSMENT');
    expect(details, '  taquinerie hors duel  ', reason: 'l’API se charge de rogner');
    expect(find.text('Merci pour votre signalement'), findsOneWidget);
  });

  testWidgets('un enfant en danger : le motif vient en premier, avec un avertissement',
      (tester) async {
    await ouvrir(tester, const CibleSignalement(TypeDeCible.compte, 'u1'));
    final premier = tester.widget<RadioListTile<MotifSignalement>>(
        find.byType(RadioListTile<MotifSignalement>).first);
    expect(premier.value, MotifSignalement.miseEnDangerDUnEnfant);

    await tester.tap(find.text("Mise en danger d'un enfant"));
    await tester.pump();
    expect(find.textContaining('traité en priorité'), findsOneWidget);
  });

  testWidgets('un échec se dit, et la feuille reste ouverte', (tester) async {
    await ouvrir(tester, const CibleSignalement(TypeDeCible.commentaire, 'c1'));
    api.echec = ApiError.reseau;
    await tester.ensureVisible(find.text('Spam'));
    await tester.tap(find.text('Spam'));
    await tester.pump();
    await tester.ensureVisible(bouton());
    await tester.tap(bouton());
    await tester.pumpAndSettle();

    expect(find.text(ApiError.reseau.message), findsOneWidget);
    expect(find.text('Merci pour votre signalement'), findsNothing);
  });

  test('les codes sont exactement ceux du serveur', () {
    // `ReportReason` et `TargetType` de moderation.graphqls : un code faux ferait échouer
    // chaque signalement de ce motif, sans que personne ne s'en aperçoive.
    expect(MotifSignalement.values.map((m) => m.code).toSet(), {
      'SPAM', 'HARASSMENT', 'HATE', 'NUDITY', 'VIOLENCE', 'SCAM', 'CHILD_SAFETY',
      'COPYRIGHT', 'OTHER',
    });
    expect(TypeDeCible.values.map((t) => t.code).toSet(),
        {'VIDEO', 'COMMENT', 'USER', 'SOUND', 'DUEL', 'MESSAGE', 'LIVE'});
  });
}
