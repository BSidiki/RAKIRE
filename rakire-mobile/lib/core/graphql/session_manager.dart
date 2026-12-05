import 'dart:async';

import 'package:flutter/foundation.dart';

import '../config/app_config.dart';
import 'token_store.dart';

/// Renouvelle une paire de jetons auprès du serveur.
///
/// Passé de l'extérieur pour que cette classe ne sache rien de GraphQL : le module
/// d'authentification fournit l'appel, la session se contente de décider quand le faire.
typedef Renouvellement = Future<StoredTokens> Function(String refreshToken);

/// La session de l'utilisateur : des jetons, et le soin de les garder valides.
///
/// Le jeton d'accès ne vaut que quinze minutes, celui de rafraîchissement trente jours et
/// **tourne à chaque usage** : le serveur en rend un nouveau et invalide l'ancien. Un
/// renouvellement perdu en route déconnecte donc l'utilisateur pour de bon, d'où le soin
/// mis ici à n'en lancer qu'un seul à la fois.
class SessionManager extends ChangeNotifier {
  SessionManager({required TokenStore store, required Renouvellement renouveler})
      : _store = store,
        _renouveler = renouveler;

  final TokenStore _store;
  final Renouvellement _renouveler;

  StoredTokens? _jetons;

  /// Le renouvellement en cours, s'il y en a un.
  ///
  /// Le fil et le profil se chargent en même temps au démarrage : sans ce garde, deux
  /// requêtes simultanées lanceraient deux renouvellements, et le second échouerait sur un
  /// jeton que le premier vient d'invalider — déconnexion à l'ouverture de l'application.
  Future<String?>? _enCours;

  bool get connecte => _jetons != null;

  /// Recharge la session au lancement, sans appel réseau.
  Future<void> restaurer() async {
    _jetons = await _store.lire();
    notifyListeners();
  }

  Future<void> ouvrir(StoredTokens jetons) async {
    _jetons = jetons;
    await _store.ecrire(jetons);
    notifyListeners();
  }

  Future<void> fermer() async {
    _jetons = null;
    await _store.effacer();
    notifyListeners();
  }

  /// Le jeton à mettre dans l'en-tête, renouvelé si besoin.
  ///
  /// Rend `null` quand la session est absente ou définitivement perdue : la requête part
  /// alors sans en-tête, et le serveur répondra ce qu'il doit à une requête anonyme —
  /// beaucoup d'opérations sont publiques.
  Future<String?> jetonPourRequete() {
    final jetons = _jetons;
    if (jetons == null) {
      return Future.value(null);
    }
    if (!jetons.expireAvant(DateTime.now().add(AppConfig.refreshMargin))) {
      return Future.value(jetons.accessToken);
    }
    return _enCours ??= _renouvelerUneFois(jetons.refreshToken)
        .whenComplete(() => _enCours = null);
  }

  Future<String?> _renouvelerUneFois(String refreshToken) async {
    try {
      final neufs = await _renouveler(refreshToken);
      await ouvrir(neufs);
      return neufs.accessToken;
    } catch (_) {
      // Jeton refusé, ou réseau coupé au mauvais moment : dans les deux cas l'utilisateur
      // devra se reconnecter. On ferme la session plutôt que de boucler sur des requêtes
      // qui échoueront toutes.
      await fermer();
      return null;
    }
  }
}
