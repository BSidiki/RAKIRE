import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../push/data/devices_api.dart';
import '../data/auth_api.dart';
import '../domain/me.dart';

/// L'état d'authentification de l'application.
///
/// La valeur est le compte connecté, ou `null` quand personne ne l'est. L'enveloppe
/// [AsyncValue] porte le temps du démarrage, pendant lequel les jetons sont relus et
/// vérifiés : sans lui, l'application montrerait l'écran de connexion une fraction de
/// seconde à chaque lancement, à quelqu'un qui est déjà connecté.
class AuthController extends AsyncNotifier<Me?> {
  @override
  Future<Me?> build() async {
    final session = ref.watch(sessionManagerProvider);
    await session.restaurer();
    if (!session.connecte) {
      return null;
    }
    try {
      return await ref.read(meApiProvider).moi();
    } on ApiError catch (e) {
      // Session refusée (jeton révoqué, compte suspendu) : on repart déconnecté. Une
      // simple panne de réseau, elle, ne doit pas effacer les jetons — l'utilisateur
      // retrouvera sa session au retour du réseau.
      if (e.estAuthentification) {
        await session.fermer();
        return null;
      }
      rethrow;
    }
  }

  /// Demande l'envoi d'un code par SMS.
  Future<OtpRequest> demanderCode(String telephone) {
    return ref.read(authApiProvider).demanderCode(telephone);
  }

  /// Vérifie le code et ouvre la session.
  ///
  /// Lève une [ApiError] de code `REGISTRATION_REQUIRED` lorsque le numéro est inconnu :
  /// l'écran enchaîne alors sur le formulaire de profil, puis rappelle cette méthode avec
  /// [inscription].
  Future<void> verifier(
    String telephone,
    String code, {
    Map<String, dynamic>? inscription,
  }) async {
    final resultat = await ref
        .read(authApiProvider)
        .verifier(telephone, code, inscription: inscription);

    await ref.read(sessionManagerProvider).ouvrir(resultat.tokens);
    _nouvelleIdentite();
    state = AsyncData(resultat.me);
  }

  /// Remplace le compte en mémoire après une modification de profil.
  ///
  /// Sans cela, le fil continuerait d'appliquer l'ancien mode économie et le profil
  /// afficherait l'ancien avatar jusqu'au prochain lancement.
  void remplacer(Me me) {
    state = AsyncData(me);
  }

  /// Ferme la session.
  ///
  /// Les jetons de l'appareil sont effacés même si le serveur est injoignable : quelqu'un
  /// qui demande à se déconnecter, souvent parce qu'il prête son téléphone, ne doit pas
  /// rester connecté parce que le réseau est coupé.
  Future<void> deconnecter() async {
    // D'abord, tant que la session est ouverte : cet appareil ne doit plus recevoir les
    // notifications de ce compte.
    await oublierCetAppareil(ref);
    try {
      await ref.read(meApiProvider).deconnecter();
    } catch (_) {
      // Le jeton de rafraîchissement restera valide côté serveur jusqu'à son échéance.
    }
    await ref.read(sessionManagerProvider).fermer();
    _nouvelleIdentite();
    state = const AsyncData(null);
  }

  /// Recrée le client GraphQL, et ferme la socket de l'identité précédente.
  ///
  /// La socket temps réel s'identifie une seule fois, à son ouverture. Sans ce geste, sur
  /// un téléphone partagé, la personne qui se connecte après une autre recevrait les
  /// notifications de celle-ci.
  void _nouvelleIdentite() => ref.invalidate(graphQlClientProvider);
}

final authControllerProvider =
    AsyncNotifierProvider<AuthController, Me?>(AuthController.new);
