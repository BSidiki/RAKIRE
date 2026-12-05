import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/widgets/demande_de_texte.dart';
import 'package:rakire/l10n/l10n.dart';

/// Le bogue signalé : activer une alliance affichait des erreurs, alors que l'activation
/// avait abouti. Le champ du motif était libéré pendant l'animation de fermeture.
void main() {
  Future<BuildContext> monter(WidgetTester tester) async {
    late BuildContext ctx;
    await tester.pumpWidget(MaterialApp(
      localizationsDelegates: delegues,
      supportedLocales: AppLocalizations.supportedLocales,
      home: Builder(builder: (c) {
        ctx = c;
        return const SizedBox();
      }),
    ));
    return ctx;
  }

  testWidgets('confirmer rend le texte, sans aucune erreur à la fermeture', (tester) async {
    final ctx = await monter(tester);
    final futur = demanderUnTexte(ctx,
        titre: 'Activer ?', explication: 'Vérifiez les sources.', libelle: 'Note');
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'sources vérifiées');
    await tester.tap(find.text('Confirmer'));
    await tester.pumpAndSettle();

    expect(await futur, 'sources vérifiées');
    expect(tester.takeException(), isNull);
  });

  testWidgets('obligatoire : impossible de confirmer sans texte', (tester) async {
    final ctx = await monter(tester);
    demanderUnTexte(ctx,
        titre: 'Suspendre ?', explication: 'Effet immédiat.', libelle: 'Motif',
        obligatoire: true);
    await tester.pumpAndSettle();

    final bouton = find.widgetWithText(FilledButton, 'Confirmer');
    expect(tester.widget<FilledButton>(bouton).onPressed, isNull);
    await tester.enterText(find.byType(TextField), 'contestée');
    await tester.pump();
    expect(tester.widget<FilledButton>(bouton).onPressed, isNotNull);
  });

  testWidgets('renoncer rend null, sans erreur', (tester) async {
    final ctx = await monter(tester);
    final futur = demanderUnTexte(ctx, titre: 'T', explication: 'E', libelle: 'L');
    await tester.pumpAndSettle();
    await tester.tap(find.text('Retour'));
    await tester.pumpAndSettle();

    expect(await futur, isNull);
    expect(tester.takeException(), isNull);
  });
}
