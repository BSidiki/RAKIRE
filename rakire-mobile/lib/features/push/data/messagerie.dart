import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';

import '../domain/push.dart';

/// Configuration Firebase, fixée à la compilation.
///
/// Pas de `google-services.json` ni de plugin Gradle : les quatre valeurs publiques du
/// projet Firebase passent par `--dart-define`, comme l'adresse du serveur. Sans elles,
/// l'application se construit et fonctionne, simplement sans push.
///
/// ```
/// flutter run --dart-define=FCM_API_KEY=… --dart-define=FCM_APP_ID=… \
///             --dart-define=FCM_SENDER_ID=… --dart-define=FCM_PROJECT_ID=…
/// ```
class PushConfig {
  const PushConfig._();

  static const String _apiKey = String.fromEnvironment('FCM_API_KEY');
  static const String _appId = String.fromEnvironment('FCM_APP_ID');
  static const String _senderId = String.fromEnvironment('FCM_SENDER_ID');
  static const String _projectId = String.fromEnvironment('FCM_PROJECT_ID');

  /// Les options Firebase, ou `null` si le push n'est pas configuré pour cette version.
  static FirebaseOptions? get options {
    if ([_apiKey, _appId, _senderId, _projectId].any((v) => v.isEmpty)) return null;
    return const FirebaseOptions(
      apiKey: _apiKey,
      appId: _appId,
      messagingSenderId: _senderId,
      projectId: _projectId,
    );
  }

  /// Démarre Firebase si l'application est configurée pour.
  ///
  /// Ne lève jamais : un push indisponible ne doit pas empêcher l'application de s'ouvrir.
  static Future<bool> demarrer() async {
    final options = PushConfig.options;
    if (options == null) return false;
    try {
      await Firebase.initializeApp(options: options);
      return true;
    } catch (e) {
      debugPrint('Push indisponible : $e');
      return false;
    }
  }
}

/// Ce dont l'application a besoin du service de push, sans dépendre de Firebase : les
/// tests et une version sans configuration passent par [AucuneMessagerie].
abstract class Messagerie {
  /// Demande l'autorisation d'afficher des notifications (Android 13 et plus, iOS).
  Future<bool> demanderPermission();

  /// Le jeton de cet appareil, ou `null` s'il n'est pas disponible.
  Future<String?> jeton();

  /// Les nouveaux jetons, quand le fournisseur renouvelle celui de l'appareil.
  Stream<String> get jetonsRenouveles;

  /// Les notifications reçues pendant que l'application est à l'écran : le système ne les
  /// affiche pas, c'est à l'application de le faire.
  Stream<PushRecu> get auPremierPlan;

  /// Les notifications touchées par l'utilisateur, application en arrière-plan.
  Stream<PushRecu> get ouvertes;

  /// La notification qui a lancé l'application, si c'est une notification qui l'a lancée.
  Future<PushRecu?> ouvertureInitiale();

  /// Invalide le jeton de l'appareil : le fournisseur le refusera désormais, et le serveur
  /// l'oubliera au premier envoi.
  Future<void> supprimerJeton();
}

/// Aucun service de push : tout répond « rien ».
class AucuneMessagerie implements Messagerie {
  const AucuneMessagerie();

  @override
  Future<bool> demanderPermission() async => false;

  @override
  Future<String?> jeton() async => null;

  @override
  Stream<String> get jetonsRenouveles => const Stream.empty();

  @override
  Stream<PushRecu> get auPremierPlan => const Stream.empty();

  @override
  Stream<PushRecu> get ouvertes => const Stream.empty();

  @override
  Future<PushRecu?> ouvertureInitiale() async => null;

  @override
  Future<void> supprimerJeton() async {}
}

class FirebaseMessagerie implements Messagerie {
  FirebaseMessaging get _fcm => FirebaseMessaging.instance;

  @override
  Future<bool> demanderPermission() async {
    final reglages = await _fcm.requestPermission();
    return reglages.authorizationStatus == AuthorizationStatus.authorized ||
        reglages.authorizationStatus == AuthorizationStatus.provisional;
  }

  @override
  Future<String?> jeton() => _fcm.getToken();

  @override
  Stream<String> get jetonsRenouveles => _fcm.onTokenRefresh;

  @override
  Stream<PushRecu> get auPremierPlan => FirebaseMessaging.onMessage.map(_lire);

  @override
  Stream<PushRecu> get ouvertes => FirebaseMessaging.onMessageOpenedApp.map(_lire);

  @override
  Future<PushRecu?> ouvertureInitiale() async {
    final message = await _fcm.getInitialMessage();
    return message == null ? null : _lire(message);
  }

  @override
  Future<void> supprimerJeton() => _fcm.deleteToken();

  static PushRecu _lire(RemoteMessage m) => PushRecu.depuis(
        m.data,
        titre: m.notification?.title,
        corps: m.notification?.body,
      );
}
