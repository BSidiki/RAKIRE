import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/application/liste_paginee.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../data/wallet_api.dart';
import '../domain/wallet.dart';

final walletApiProvider =
    Provider<WalletApi>((ref) => WalletApi(ref.watch(graphQlClientProvider)));

/// Les soldes, relus à chaque ouverture : ils changent sans nous (un cadeau reçu).
final portefeuilleProvider =
    FutureProvider.autoDispose<Portefeuille>((ref) => ref.watch(walletApiProvider).soldes());

final lotsDePiecesProvider = FutureProvider.autoDispose<List<LotDePieces>>(
    (ref) => ref.watch(walletApiProvider).lots());

final mouvementsProvider =
    NotifierProvider.autoDispose<ListeController<Mouvement>, ListeState<Mouvement>>(
  () => ListeController<Mouvement>(
      (ref, apres) => ref.read(walletApiProvider).mouvements(apres: apres)),
);

final retraitsProvider =
    FutureProvider.autoDispose<List<Retrait>>((ref) => ref.watch(walletApiProvider).retraits());

enum EtapeAchat { choix, envoi, attente, reussi, echoue }

class AchatState {
  const AchatState({this.etape = EtapeAchat.choix, this.paiement, this.erreur});

  final EtapeAchat etape;
  final Paiement? paiement;
  final String? erreur;
}

/// Un achat de pièces, du choix du lot à la confirmation de l'opérateur.
///
/// La confirmation arrive **plus tard**, quand le payeur a validé sur son téléphone. On la
/// guette de deux façons : l'abonnement temps réel, et une relecture régulière, parce
/// qu'une socket tombe vite sur un réseau mobile et qu'un achat payé ne doit jamais rester
/// affiché « en attente » par la faute d'une connexion.
class AchatController extends Notifier<AchatState> {
  StreamSubscription<Paiement>? _suivi;
  Timer? _relecture;

  /// Intervalle de relecture, et durée au-delà de laquelle on cesse de guetter : le
  /// paiement continue côté serveur, l'historique le montrera.
  static const Duration intervalle = Duration(seconds: 4);
  static const Duration patience = Duration(minutes: 3);

  @override
  AchatState build() {
    ref.onDispose(_arreter);
    return const AchatState();
  }

  Future<void> acheter(LotDePieces lot, Operateur operateur, String telephone) async {
    if (state.etape == EtapeAchat.envoi || state.etape == EtapeAchat.attente) return;
    state = const AchatState(etape: EtapeAchat.envoi);
    try {
      final paiement = await ref.read(walletApiProvider).acheter(lot.id, operateur, telephone);
      if (!ref.mounted) return;
      _appliquer(paiement);
      if (paiement.enAttente) _guetter(paiement.id);
    } on ApiError catch (e) {
      if (ref.mounted) state = AchatState(erreur: e.message);
    }
  }

  void recommencer() {
    _arreter();
    state = const AchatState();
  }

  void _guetter(String id) {
    final api = ref.read(walletApiProvider);
    _suivi = api.suivre(id).listen(_appliquer, onError: (_) {});
    final debut = DateTime.now();
    // Une première relecture tout de suite : la confirmation a pu arriver avant que
    // l'abonnement ne soit ouvert.
    unawaited(_relire(id));
    _relecture = Timer.periodic(intervalle, (t) {
      if (DateTime.now().difference(debut) > patience) {
        t.cancel();
        return;
      }
      unawaited(_relire(id));
    });
  }

  Future<void> _relire(String id) async {
    try {
      final p = await ref.read(walletApiProvider).paiement(id);
      if (p != null && ref.mounted) _appliquer(p);
    } catch (_) {
      // Réseau coupé : la relecture suivante réessaiera.
    }
  }

  void _appliquer(Paiement p) {
    if (state.etape == EtapeAchat.reussi || state.etape == EtapeAchat.echoue) return;
    if (p.enAttente) {
      state = AchatState(etape: EtapeAchat.attente, paiement: p);
      return;
    }
    _arreter();
    state = AchatState(etape: p.reussi ? EtapeAchat.reussi : EtapeAchat.echoue, paiement: p);
    if (p.reussi) {
      ref.invalidate(portefeuilleProvider);
      ref.invalidate(mouvementsProvider);
    }
  }

  void _arreter() {
    _suivi?.cancel();
    _suivi = null;
    _relecture?.cancel();
    _relecture = null;
  }
}

final achatProvider =
    NotifierProvider.autoDispose<AchatController, AchatState>(AchatController.new);
