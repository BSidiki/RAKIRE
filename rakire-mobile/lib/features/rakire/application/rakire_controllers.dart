import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../data/rakire_api.dart';
import '../domain/duel.dart';

// ------------------------------------------------------------------- onglet Rakiré

class RakireHubState {
  const RakireHubState({
    this.invitations = const [],
    this.enCours = const [],
    this.cursor,
    this.hasMore = false,
    this.chargement = false,
    this.charge = false,
    this.erreur,
  });

  /// Les défis reçus qui attendent ma réponse.
  final List<Duel> invitations;

  /// Les duels ouverts au vote, pour tout le monde.
  final List<Duel> enCours;
  final String? cursor;
  final bool hasMore;
  final bool chargement;

  /// Vrai une fois la première lecture faite : avant, les listes vides ne disent rien.
  final bool charge;
  final String? erreur;

  RakireHubState copyWith({
    List<Duel>? invitations,
    List<Duel>? enCours,
    String? cursor,
    bool? hasMore,
    bool? chargement,
    bool? charge,
    String? erreur,
    bool effacerErreur = false,
  }) =>
      RakireHubState(
        invitations: invitations ?? this.invitations,
        enCours: enCours ?? this.enCours,
        cursor: cursor ?? this.cursor,
        hasMore: hasMore ?? this.hasMore,
        chargement: chargement ?? this.chargement,
        charge: charge ?? this.charge,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
      );
}

/// L'onglet « Rakiré » : mes invitations, puis les duels en cours.
class RakireHubController extends Notifier<RakireHubState> {
  @override
  RakireHubState build() => const RakireHubState();

  RakireApi get _api => ref.read(rakireApiProvider);

  Future<void> rafraichir() async {
    if (state.chargement) return;
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final resultats = await Future.wait([_api.invitations(), _api.enCours()]);
      if (!ref.mounted) return;
      final page = resultats[1] as DuelPage;
      state = RakireHubState(
        invitations: resultats[0] as List<Duel>,
        enCours: page.items,
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        charge: true,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  Future<void> chargerLaSuite() async {
    if (state.chargement || !state.hasMore || state.cursor == null) return;
    state = state.copyWith(chargement: true);
    try {
      final page = await _api.enCours(apres: state.cursor);
      if (!ref.mounted) return;
      state = state.copyWith(
        enCours: [...state.enCours, ...page.items],
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        chargement: false,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Un duel a changé ailleurs (vote depuis son écran) : la liste suit.
  void remplacer(Duel duel) {
    if (!state.enCours.any((d) => d.id == duel.id)) return;
    state = state.copyWith(
        enCours: [for (final d in state.enCours) d.id == duel.id ? duel : d]);
  }
}

final rakireHubProvider =
    NotifierProvider.autoDispose<RakireHubController, RakireHubState>(
        RakireHubController.new);

// ------------------------------------------------------------------ écran d'un duel

class DuelState {
  const DuelState({
    this.duel,
    this.chargement = true,
    this.introuvable = false,
    this.erreur,
    this.enVote = false,
  });

  final Duel? duel;
  final bool chargement;

  /// Le duel n'existe pas, ou n'est plus visible (alliance suspendue, par exemple).
  final bool introuvable;
  final String? erreur;
  final bool enVote;

  DuelState copyWith({
    Duel? duel,
    bool? chargement,
    bool? introuvable,
    String? erreur,
    bool effacerErreur = false,
    bool? enVote,
  }) =>
      DuelState(
        duel: duel ?? this.duel,
        chargement: chargement ?? this.chargement,
        introuvable: introuvable ?? this.introuvable,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
        enVote: enVote ?? this.enVote,
      );
}

/// Un duel ouvert à l'écran, et ses scores en direct tant qu'il y reste.
class DuelController extends Notifier<DuelState> {
  DuelController(this.duelId);

  final String duelId;
  StreamSubscription<Map<String, dynamic>>? _scores;

  @override
  DuelState build() {
    ref.onDispose(() => _scores?.cancel());
    return const DuelState();
  }

  RakireApi get _api => ref.read(rakireApiProvider);

  /// Affiche tout de suite le duel déjà connu (depuis une liste), puis le relit.
  Future<void> ouvrir({Duel? connu}) async {
    if (connu != null && state.duel == null) {
      state = state.copyWith(duel: connu);
    }
    _ecouter();
    await rafraichir();
  }

  Future<void> rafraichir() async {
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final duel = await _api.duel(duelId);
      if (!ref.mounted) return;
      state = duel == null
          ? const DuelState(chargement: false, introuvable: true)
          : state.copyWith(duel: duel, chargement: false);
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Une coupure de la socket n'est pas une erreur à montrer : les scores se relisent au
  /// prochain affichage.
  void _ecouter() {
    if (_scores != null) return;
    _scores = _api.scores(duelId).listen(
          _recevoir,
          onError: (_) => _scores = null,
          onDone: () => _scores = null,
        );
  }

  void _recevoir(Map<String, dynamic> scores) {
    final actuel = state.duel;
    if (!ref.mounted || actuel == null || scores['id'] != duelId) return;
    state = state.copyWith(duel: actuel.avecScores(scores));
  }

  /// Vote pour l'un des deux participants.
  ///
  /// @return le message à montrer si le serveur a refusé, `null` si le vote est pris.
  Future<String?> voter(String pourQui) async {
    if (state.enVote) return null;
    state = state.copyWith(enVote: true);
    try {
      final duel = await _api.voter(duelId, pourQui);
      if (!ref.mounted) return null;
      state = state.copyWith(duel: duel, enVote: false);
      if (ref.exists(rakireHubProvider)) {
        ref.read(rakireHubProvider.notifier).remplacer(duel);
      }
      return null;
    } on ApiError catch (e) {
      if (ref.mounted) state = state.copyWith(enVote: false);
      // Déjà voté ailleurs, ou vote clos entre-temps : on relit pour montrer le vrai état.
      if (e.code == 'ALREADY_VOTED' || e.code == 'DUEL_VOTING_CLOSED') {
        unawaited(rafraichir());
      }
      return e.message;
    }
  }
}

final duelControllerProvider =
    NotifierProvider.autoDispose.family<DuelController, DuelState, String>(
        DuelController.new);
