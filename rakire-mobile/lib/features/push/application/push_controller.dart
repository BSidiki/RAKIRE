import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../auth/application/auth_controller.dart';
import '../data/devices_api.dart';
import '../data/messagerie.dart';

/// Le service de push de cette version : Firebase s'il a démarré, sinon aucun.
///
/// Remplacé dans `main` quand Firebase démarre, et dans les tests.
final messagerieProvider = Provider<Messagerie>((ref) => const AucuneMessagerie());

/// Tient le jeton de l'appareil rattaché au **compte connecté**, et à lui seul.
///
/// - Connexion : permission, puis jeton envoyé au serveur ; chaque renouvellement aussi.
/// - Déconnexion volontaire : `oublierCetAppareil`, appelé **avant** la fermeture de la
///   session, tant que le serveur accepte encore la demande.
/// - Session perdue autrement (expirée, révoquée) : le serveur n'est plus joignable au nom
///   du compte, alors le jeton est détruit sur le téléphone. Le fournisseur le refuse dès
///   lors, et le serveur l'oublie au premier envoi. Sans cela, sur un téléphone partagé,
///   le compte précédent continuerait de recevoir ses notifications chez quelqu'un d'autre.
///
/// L'état est le jeton enregistré, ou `null`.
class PushController extends Notifier<String?> {
  StreamSubscription<String>? _renouvellements;

  @override
  String? build() {
    ref.onDispose(() => _renouvellements?.cancel());
    ref.listen(
      authControllerProvider.select((s) => s.value?.user.id),
      (avant, apres) {
        if (apres != null && apres != avant) {
          unawaited(_brancher());
        } else if (apres == null && avant != null) {
          unawaited(_debrancher());
        }
      },
      fireImmediately: true,
    );
    return null;
  }

  Messagerie get _messagerie => ref.read(messagerieProvider);

  static String get plateforme =>
      defaultTargetPlatform == TargetPlatform.iOS ? 'IOS' : 'ANDROID';

  Future<void> _brancher() async {
    try {
      if (!await _messagerie.demanderPermission()) return;
      final jeton = await _messagerie.jeton();
      if (jeton != null) await _enregistrer(jeton);
      await _renouvellements?.cancel();
      _renouvellements = _messagerie.jetonsRenouveles.listen((j) => unawaited(_enregistrer(j)));
    } catch (e) {
      // Un push indisponible ne gêne rien d'autre ; il sera retenté à la connexion suivante.
      debugPrint('Push non branché : $e');
    }
  }

  Future<void> _enregistrer(String jeton) async {
    try {
      await ref.read(devicesApiProvider).enregistrer(jeton, plateforme);
      if (!ref.mounted) return;
      state = jeton;
      ref.read(jetonEnregistreProvider.notifier).retenir(jeton);
    } catch (e) {
      debugPrint('Jeton push non enregistré : $e');
    }
  }

  Future<void> _debrancher() async {
    await _renouvellements?.cancel();
    _renouvellements = null;
    try {
      await _messagerie.supprimerJeton();
    } catch (e) {
      debugPrint('Jeton push non supprimé : $e');
    }
    if (!ref.mounted) return;
    state = null;
    ref.read(jetonEnregistreProvider.notifier).retenir(null);
  }
}

final pushControllerProvider =
    NotifierProvider<PushController, String?>(PushController.new);
