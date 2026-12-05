import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/application/liste_paginee.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../data/live_api.dart';
import '../domain/live.dart';

final liveApiProvider = Provider<LiveApi>((ref) => LiveApi(ref.watch(graphQlClientProvider)));

/// Les directs en cours dont l'image circule.
final directsProvider =
    NotifierProvider.autoDispose<ListeController<Direct>, ListeState<Direct>>(
  () => ListeController<Direct>((ref, apres) => ref.read(liveApiProvider).enDirect(apres: apres)),
);

class DirectState {
  const DirectState({
    this.direct,
    this.chargement = true,
    this.messages = const [],
    this.spectateurs = 0,
    this.termine = false,
    this.erreur,
  });

  final Direct? direct;
  final bool chargement;
  final List<MessageDuChat> messages;
  final int spectateurs;
  final bool termine;
  final String? erreur;

  DirectState copyWith({
    Direct? direct,
    bool? chargement,
    List<MessageDuChat>? messages,
    int? spectateurs,
    bool? termine,
    String? erreur,
  }) =>
      DirectState(
        direct: direct ?? this.direct,
        chargement: chargement ?? this.chargement,
        messages: messages ?? this.messages,
        spectateurs: spectateurs ?? this.spectateurs,
        termine: termine ?? this.termine,
        erreur: erreur,
      );
}

/// Un direct ouvert à l'écran, qu'on le regarde ou qu'on le diffuse.
///
/// L'abonnement à l'activité **est** la présence : le serveur compte les spectateurs par
/// leurs abonnements. Il vit donc exactement le temps de l'écran — `autoDispose` le ferme,
/// et le compteur baisse, dès qu'on s'en va.
///
/// Les cadeaux ne sont pas gardés dans l'état : ils passent par [cadeaux], que l'écran
/// écoute pour jouer l'animation une fois, au moment où ils arrivent.
class DirectController extends Notifier<DirectState> {
  DirectController(this.liveId);

  final String liveId;
  StreamSubscription<ActiviteDeDirect>? _abonnement;
  final _cadeaux = StreamController<CadeauDuDirect>.broadcast();

  Stream<CadeauDuDirect> get cadeaux => _cadeaux.stream;

  @override
  DirectState build() {
    ref.onDispose(() {
      _abonnement?.cancel();
      _cadeaux.close();
    });
    Future.microtask(_demarrer);
    return const DirectState();
  }

  LiveApi get _api => ref.read(liveApiProvider);

  Future<void> _demarrer() async {
    _abonnement = _api.activite(liveId).listen(_recevoir, onError: (_) {});
    try {
      final direct = await _api.fiche(liveId);
      if (!ref.mounted) return;
      state = state.copyWith(
        direct: direct,
        chargement: false,
        spectateurs: direct?.spectateurs ?? 0,
        termine: direct == null || !direct.enDirect && direct.statut != 'SCHEDULED',
      );
    } on ApiError catch (e) {
      if (ref.mounted) state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Relit la fiche : l'adresse de lecture n'existe qu'une fois l'image de l'hôte arrivée.
  Future<void> relire() async {
    try {
      final direct = await _api.fiche(liveId);
      if (ref.mounted && direct != null) state = state.copyWith(direct: direct);
    } catch (_) {}
  }

  void _recevoir(ActiviteDeDirect a) {
    switch (a) {
      case MessageDuChat():
        final liste = [...state.messages, a];
        state = state.copyWith(
          messages: liste.length > ChatRules.gardes
              ? liste.sublist(liste.length - ChatRules.gardes)
              : liste,
        );
      case CadeauDuDirect():
        if (!_cadeaux.isClosed) _cadeaux.add(a);
      case Spectateurs(:final nombre):
        state = state.copyWith(spectateurs: nombre);
        // L'image vient peut-être d'arriver : sans adresse, rien à lire.
        if (state.direct?.adresseDeLecture == null) unawaited(relire());
      case FinDuDirect():
        state = state.copyWith(termine: true);
    }
  }

  /// @return un message d'erreur, ou `null` si le message est parti.
  Future<String?> ecrire(String texte) async {
    final contenu = texte.trim();
    if (contenu.isEmpty) return null;
    try {
      await _api.ecrire(liveId, contenu);
      return null;
    } on ApiError catch (e) {
      return e.message;
    }
  }

  Future<String?> bannir(String userId) async {
    try {
      await _api.bannir(liveId, userId);
      state = state.copyWith(
          messages: state.messages.where((m) => m.auteur.id != userId).toList());
      return null;
    } on ApiError catch (e) {
      return e.message;
    }
  }
}

final directProvider = NotifierProvider.autoDispose
    .family<DirectController, DirectState, String>(DirectController.new);
