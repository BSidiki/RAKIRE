import 'dart:async';

import '../data/feed_api.dart';

/// Accumule les visionnages et les envoie par paquets.
///
/// Un fil de vidéos courtes produit un visionnage toutes les quelques secondes. Les envoyer
/// un par un multiplierait les requêtes sur une connexion déjà lente, pour une donnée qui
/// n'a aucune urgence : le serveur écrit ces événements par lots de son côté également.
///
/// Ce qui est perdu ici ne vaut pas un mécanisme de reprise : un visionnage non remonté
/// fausse un compteur d'une unité. C'est pourquoi un échec d'envoi est simplement abandonné
/// plutôt que rejoué indéfiniment.
class ViewReporter {
  ViewReporter(this._api, {Duration intervalle = const Duration(seconds: 20)})
      : _intervalle = intervalle;

  final FeedApi _api;
  final Duration _intervalle;

  final List<Map<String, dynamic>> _enAttente = [];
  Timer? _minuterie;

  /// Nombre de visionnages au-delà duquel on n'attend plus l'échéance.
  static const int _seuil = 10;

  void signaler({
    required String videoId,
    required int dureeVueMs,
    required bool termine,
    bool horsLigne = false,
  }) {
    _enAttente.add({
      'videoId': videoId,
      'watchMs': dureeVueMs,
      'completed': termine,
      'offline': horsLigne,
      'watchedAt': DateTime.now().toUtc().toIso8601String(),
    });

    if (_enAttente.length >= _seuil) {
      unawaited(vider());
      return;
    }
    _minuterie ??= Timer(_intervalle, () => unawaited(vider()));
  }

  /// Envoie ce qui attend. Appelé aussi quand l'application passe en arrière-plan.
  Future<void> vider() async {
    _minuterie?.cancel();
    _minuterie = null;
    if (_enAttente.isEmpty) {
      return;
    }
    final lot = List<Map<String, dynamic>>.from(_enAttente);
    _enAttente.clear();
    try {
      await _api.enregistrerLesVues(lot);
    } catch (_) {
      // Compteur faussé d'une unité : sans commune mesure avec le coût d'une file
      // persistante et de ses rejeux sur un réseau instable.
    }
  }

  void dispose() {
    _minuterie?.cancel();
    _minuterie = null;
  }
}
