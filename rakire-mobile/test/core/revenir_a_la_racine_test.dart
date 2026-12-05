import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/app.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/features/auth/application/auth_controller.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/l10n/l10n.dart';

Me _me(String id, {bool economie = false}) => Me(
      user: AppUser(id: id, username: id, displayName: id),
      phone: '+22670000000',
      language: 'fr',
      dataSaver: economie,
      unreadNotificationCount: 0,
    );

/// Déconnecté au départ ; le test ouvre et ferme la session à la main.
class _AuthPilotee extends AuthController {
  @override
  Future<Me?> build() async => null;

  void connecter(Me me) => state = AsyncData(me);
  void couper() => state = const AsyncData(null);
}

/// Le bogue signalé : après un code accepté, l'écran du code restait affiché par-dessus
/// l'accueil, et un second « Continuer » répondait « code expiré ».
void main() {
  Future<ProviderContainer> monter(WidgetTester tester) async {
    final conteneur =
        ProviderContainer(overrides: [authControllerProvider.overrideWith(_AuthPilotee.new)]);
    addTearDown(conteneur.dispose);
    await tester.pumpWidget(UncontrolledProviderScope(
      container: conteneur,
      child: MaterialApp(
        localizationsDelegates: delegues,
        supportedLocales: AppLocalizations.supportedLocales,
        home: RevenirALaRacine(child: Text('racine')),
      ),
    ));
    await tester.pumpAndSettle();
    return conteneur;
  }

  Future<void> empiler(WidgetTester tester, String nom) async {
    final navigateur = tester.state<NavigatorState>(find.byType(Navigator));
    navigateur.push(MaterialPageRoute<void>(builder: (_) => Text(nom)));
    await tester.pumpAndSettle();
    expect(find.text(nom), findsOneWidget);
  }

  _AuthPilotee auth(ProviderContainer c) =>
      c.read(authControllerProvider.notifier) as _AuthPilotee;

  testWidgets('un code accepté ferme l’écran du code', (tester) async {
    final c = await monter(tester);
    await c.read(authControllerProvider.future);
    await empiler(tester, 'écran du code');

    auth(c).connecter(_me('u1'));
    await tester.pumpAndSettle();

    expect(find.text('écran du code'), findsNothing);
    expect(find.text('racine'), findsOneWidget);
  });

  testWidgets('se déconnecter depuis les réglages ferme les réglages', (tester) async {
    final c = await monter(tester);
    await c.read(authControllerProvider.future);
    auth(c).connecter(_me('u1'));
    await tester.pumpAndSettle();
    await empiler(tester, 'réglages');

    auth(c).couper();
    await tester.pumpAndSettle();

    expect(find.text('réglages'), findsNothing);
  });

  testWidgets('modifier son profil ne ferme rien', (tester) async {
    final c = await monter(tester);
    await c.read(authControllerProvider.future);
    auth(c).connecter(_me('u1'));
    await tester.pumpAndSettle();
    await empiler(tester, 'réglages');

    c.read(authControllerProvider.notifier).remplacer(_me('u1', economie: true));
    await tester.pumpAndSettle();

    expect(find.text('réglages'), findsOneWidget);
  });

  test('seul un changement de compte est un changement d’identité', () {
    final u1 = AsyncData<Me?>(_me('u1'));
    expect(RevenirALaRacine.identiteChangee(const AsyncData(null), u1), isTrue);
    expect(RevenirALaRacine.identiteChangee(u1, const AsyncData(null)), isTrue);
    expect(RevenirALaRacine.identiteChangee(u1, AsyncData(_me('u1', economie: true))), isFalse);
    expect(RevenirALaRacine.identiteChangee(const AsyncLoading(), u1), isFalse,
        reason: 'le démarrage n’a rien empilé à fermer');
  });
}
