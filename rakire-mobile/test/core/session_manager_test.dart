import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/graphql/session_manager.dart';
import 'package:rakire/core/graphql/token_store.dart';

/// Un coffre en mémoire : les tests ne touchent pas au trousseau du téléphone.
class _StoreEnMemoire implements TokenStore {
  StoredTokens? _jetons;
  int effacements = 0;

  @override
  Future<StoredTokens?> lire() async => _jetons;

  @override
  Future<void> ecrire(StoredTokens jetons) async => _jetons = jetons;

  @override
  Future<void> effacer() async {
    _jetons = null;
    effacements++;
  }
}

StoredTokens jetons({required Duration validite, String acces = 'a1'}) =>
    StoredTokens(
      accessToken: acces,
      refreshToken: 'r1',
      expiresAt: DateTime.now().add(validite),
    );

void main() {
  test('un jeton encore valide est rendu sans appel réseau', () async {
    var appels = 0;
    final store = _StoreEnMemoire();
    await store.ecrire(jetons(validite: const Duration(minutes: 10)));

    final session = SessionManager(
      store: store,
      renouveler: (_) async {
        appels++;
        return jetons(validite: const Duration(minutes: 15), acces: 'a2');
      },
    );
    await session.restaurer();

    expect(await session.jetonPourRequete(), 'a1');
    expect(appels, 0);
  });

  test('un jeton proche de son échéance est renouvelé', () async {
    final store = _StoreEnMemoire();
    // Une minute de validité : sous la marge de renouvellement.
    await store.ecrire(jetons(validite: const Duration(minutes: 1)));

    final session = SessionManager(
      store: store,
      renouveler: (_) async =>
          jetons(validite: const Duration(minutes: 15), acces: 'a2'),
    );
    await session.restaurer();

    expect(await session.jetonPourRequete(), 'a2');
    expect((await store.lire())!.accessToken, 'a2');
  });

  test('deux requêtes simultanées ne déclenchent qu\'un seul renouvellement',
      () async {
    // Le point du test : le jeton de rafraîchissement tourne à chaque usage. Deux
    // renouvellements concurrents feraient échouer le second sur un jeton que le premier
    // vient d'invalider — déconnexion à l'ouverture de l'application.
    var appels = 0;
    final store = _StoreEnMemoire();
    await store.ecrire(jetons(validite: const Duration(seconds: 30)));

    final session = SessionManager(
      store: store,
      renouveler: (_) async {
        appels++;
        await Future<void>.delayed(const Duration(milliseconds: 20));
        return jetons(validite: const Duration(minutes: 15), acces: 'a2');
      },
    );
    await session.restaurer();

    final resultats = await Future.wait([
      session.jetonPourRequete(),
      session.jetonPourRequete(),
      session.jetonPourRequete(),
    ]);

    expect(appels, 1);
    expect(resultats, ['a2', 'a2', 'a2']);
  });

  test('un renouvellement refusé ferme la session', () async {
    final store = _StoreEnMemoire();
    await store.ecrire(jetons(validite: const Duration(seconds: 5)));

    final session = SessionManager(
      store: store,
      renouveler: (_) async => throw Exception('jeton révoqué'),
    );
    await session.restaurer();

    expect(await session.jetonPourRequete(), isNull);
    expect(session.connecte, isFalse);
    expect(store.effacements, 1);
  });

  test('sans session, aucune tentative de renouvellement', () async {
    var appels = 0;
    final session = SessionManager(
      store: _StoreEnMemoire(),
      renouveler: (_) async {
        appels++;
        return jetons(validite: const Duration(minutes: 15));
      },
    );
    await session.restaurer();

    expect(await session.jetonPourRequete(), isNull);
    expect(appels, 0);
  });
}
