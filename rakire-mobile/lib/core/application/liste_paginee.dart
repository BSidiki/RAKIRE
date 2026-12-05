import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../domain/page.dart';
import '../errors/api_error.dart';

class ListeState<T> {
  const ListeState({
    this.items = const [],
    this.cursor,
    this.hasMore = false,
    this.chargement = false,
    this.charge = false,
    this.erreur,
  });

  final List<T> items;
  final String? cursor;
  final bool hasMore;
  final bool chargement;

  /// Vrai une fois la première page lue : avant, la liste vide ne veut rien dire.
  final bool charge;
  final String? erreur;
}

/// Ce qui fournit une page, à partir d'un curseur.
typedef ChargeurDePage<T> = Future<Page<T>> Function(Ref ref, String? apres);

/// Une liste paginée par curseur, lue page par page.
///
/// Le premier chargement appartient à l'écran (`demarrer`), jamais à `build` : modifier un
/// provider pendant la construction du widget qui le lit échoue (voir `FeedController`).
class ListeController<T> extends Notifier<ListeState<T>> {
  ListeController(this._charger);

  final ChargeurDePage<T> _charger;
  bool _demarre = false;

  @override
  ListeState<T> build() => ListeState<T>(chargement: true);

  Future<void> demarrer() async {
    if (_demarre) return;
    _demarre = true;
    await rafraichir();
  }

  Future<void> rafraichir() => _page(apres: null);

  Future<void> chargerLaSuite() async {
    final s = state;
    if (s.chargement || !s.hasMore || s.cursor == null) return;
    await _page(apres: s.cursor);
  }

  /// Remplace un élément modifié ailleurs (un événement publié depuis sa fiche).
  void remplacer(bool Function(T) cible, T par) {
    state = ListeState<T>(
      items: [for (final e in state.items) cible(e) ? par : e],
      cursor: state.cursor,
      hasMore: state.hasMore,
      charge: state.charge,
    );
  }

  /// Retire les éléments traités ailleurs (des signalements tranchés, par exemple).
  void retirer(bool Function(T) cible) {
    state = ListeState<T>(
      items: state.items.where((e) => !cible(e)).toList(),
      cursor: state.cursor,
      hasMore: state.hasMore,
      charge: state.charge,
    );
  }

  Future<void> _page({required String? apres}) async {
    final avant = state;
    state = ListeState<T>(
      items: avant.items,
      cursor: avant.cursor,
      hasMore: avant.hasMore,
      chargement: true,
      charge: avant.charge,
    );
    try {
      final page = await _charger(ref, apres);
      if (!ref.mounted) return;
      state = ListeState<T>(
        items: apres == null ? page.items : [...avant.items, ...page.items],
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        charge: true,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = ListeState<T>(
        items: avant.items,
        cursor: avant.cursor,
        hasMore: avant.hasMore,
        charge: avant.charge,
        erreur: e.message,
      );
    }
  }
}
