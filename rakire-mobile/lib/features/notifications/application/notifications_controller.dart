import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../auth/application/auth_controller.dart';
import '../data/notifications_api.dart';
import '../domain/app_notification.dart';

class NotificationsState {
  const NotificationsState({
    this.items = const [],
    this.cursor,
    this.hasMore = true,
    this.chargement = false,
    this.charge = false,
    this.erreur,
    this.nonLues = 0,
  });

  final List<AppNotification> items;
  final String? cursor;
  final bool hasMore;
  final bool chargement;

  /// Vrai une fois la première page lue : avant, la liste vide ne veut rien dire.
  final bool charge;
  final String? erreur;

  /// Pastille de l'onglet « Alertes ».
  final int nonLues;

  NotificationsState copyWith({
    List<AppNotification>? items,
    String? cursor,
    bool? hasMore,
    bool? chargement,
    bool? charge,
    String? erreur,
    bool effacerErreur = false,
    int? nonLues,
  }) =>
      NotificationsState(
        items: items ?? this.items,
        cursor: cursor ?? this.cursor,
        hasMore: hasMore ?? this.hasMore,
        chargement: chargement ?? this.chargement,
        charge: charge ?? this.charge,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
        nonLues: nonLues ?? this.nonLues,
      );
}

/// La boîte « Alertes » et le compteur de la barre du bas.
///
/// Vit le temps de la session : la barre du bas l'observe, et il disparaît avec elle à la
/// déconnexion — l'abonnement temps réel s'arrête alors, au lieu de continuer à écouter pour
/// quelqu'un qui n'est plus là.
class NotificationsController extends Notifier<NotificationsState> {
  StreamSubscription<AppNotification>? _abonnement;

  @override
  NotificationsState build() {
    ref.onDispose(() => _abonnement?.cancel());
    // Le compte connecté connaît déjà son nombre de non-lues : la pastille s'affiche dès
    // l'ouverture, sans attendre de charger la boîte.
    final nonLues =
        ref.read(authControllerProvider).value?.unreadNotificationCount ?? 0;
    return NotificationsState(nonLues: nonLues);
  }

  NotificationsApi get _api => ref.read(notificationsApiProvider);

  /// Commence à recevoir les notifications en temps réel.
  ///
  /// Un échec de la socket n'est pas une erreur à montrer : la boîte reste lisible, et les
  /// notifications manquées apparaîtront au prochain chargement. On pourra réessayer.
  void ecouter() {
    if (_abonnement != null) return;
    _abonnement = _api.arrivees().listen(
      _recevoir,
      onError: (_) => _abonnement = null,
      onDone: () => _abonnement = null,
    );
  }

  void _recevoir(AppNotification notification) {
    if (!ref.mounted) return;
    // Une notification déjà présente (rejeu, reconnexion) n'est comptée qu'une fois.
    if (state.items.any((n) => n.id == notification.id)) return;
    state = state.copyWith(
      items: state.charge ? [notification, ...state.items] : state.items,
      nonLues: state.nonLues + (notification.read ? 0 : 1),
    );
  }

  /// L'onglet « Alertes » vient de s'ouvrir.
  ///
  /// Le serveur ne sait marquer lues que toutes les notifications à la fois : les ouvrir,
  /// c'est les lire. La pastille disparaît ; la liste garde leur surlignage le temps de
  /// cette consultation, pour qu'on voie ce qui était nouveau.
  Future<void> ouvrir() async {
    if (!state.charge) await _chargerPage(apres: null);
    if (!ref.mounted || state.nonLues == 0) return;
    try {
      await _api.toutMarquerLu();
      if (!ref.mounted) return;
      state = state.copyWith(nonLues: 0);
    } on ApiError {
      // La pastille restera : on réessaiera à la prochaine ouverture.
    }
  }

  Future<void> rafraichir() => _chargerPage(apres: null);

  Future<void> chargerLaSuite() async {
    if (state.chargement || !state.hasMore || state.cursor == null) return;
    await _chargerPage(apres: state.cursor);
  }

  Future<void> _chargerPage({required String? apres}) async {
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final page = await _api.page(apres: apres);
      if (!ref.mounted) return;
      state = state.copyWith(
        items: apres == null ? page.items : [...state.items, ...page.items],
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        chargement: false,
        charge: true,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }
}

/// Libéré à la déconnexion, avec l'abonnement temps réel.
final notificationsControllerProvider =
    NotifierProvider.autoDispose<NotificationsController, NotificationsState>(
        NotificationsController.new);
