import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/application/liste_paginee.dart';
import '../../../core/providers.dart';
import '../domain/event.dart';

/// Les événements à venir d'une ville.
final evenementsDeLaVilleProvider = NotifierProvider.autoDispose
    .family<ListeController<Evenement>, ListeState<Evenement>, String>(
  (villeId) => ListeController<Evenement>(
      (ref, apres) => ref.read(eventsApiProvider).aVenir(villeId, apres: apres)),
);

/// Mes événements, brouillons compris.
final mesEvenementsProvider =
    NotifierProvider.autoDispose<ListeController<Evenement>, ListeState<Evenement>>(
  () => ListeController<Evenement>(
      (ref, apres) => ref.read(eventsApiProvider).mesEvenements(apres: apres)),
);

/// La fiche d'un événement, relue à chaque ouverture.
final ficheEvenementProvider = FutureProvider.autoDispose.family<Evenement?, String>(
    (ref, id) => ref.watch(eventsApiProvider).fiche(id));
