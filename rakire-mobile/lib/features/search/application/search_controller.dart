import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../sounds/data/sounds_api.dart';
import '../../sounds/domain/sound.dart';
import '../data/search_api.dart';

/// Nombre minimal de caractères avant d'interroger le serveur, qui refuse lui aussi en
/// deçà : deux lettres ramèneraient une part énorme des comptes, pour rien.
const int longueurMinimale = 2;

/// Le temps de frappe laissé avant d'interroger le serveur. Chercher à chaque lettre
/// enverrait « a », « aw », « awa »… trois requêtes payées pour n'en lire qu'une.
final delaiDeRechercheProvider =
    Provider<Duration>((ref) => const Duration(milliseconds: 400));

class SearchState {
  const SearchState({
    this.requete = '',
    this.comptes = const [],
    this.sons = const [],
    this.cursor,
    this.hasMore = false,
    this.chargement = false,
    this.cherche = false,
    this.erreur,
  });

  /// Ce qui est tapé, tel quel.
  final String requete;
  final List<AppUser> comptes;

  /// La première page des sons trouvés : on cherche un titre, rarement au-delà.
  final List<Sound> sons;
  final String? cursor;
  final bool hasMore;
  final bool chargement;

  /// Vrai une fois une réponse reçue pour [requete] : avant, « aucun résultat » mentirait.
  final bool cherche;
  final String? erreur;

  bool get tropCourte => requete.trim().length < longueurMinimale;

  /// « #ouaga » désigne un mot-dièse, pas un compte : inutile d'interroger les comptes.
  bool get estMotDiese => requete.trim().startsWith('#');
}

/// La recherche de comptes, avec attente de frappe.
class RechercheController extends Notifier<SearchState> {
  Timer? _attente;

  @override
  SearchState build() {
    ref.onDispose(() => _attente?.cancel());
    return const SearchState();
  }

  SearchApi get _api => ref.read(searchApiProvider);
  SoundsApi get _sons => ref.read(soundsApiProvider);

  /// Le texte a changé. La recherche ne part qu'après une pause de frappe.
  void saisir(String texte) {
    _attente?.cancel();
    state = SearchState(requete: texte);
    if (state.tropCourte || state.estMotDiese) return;
    _attente = Timer(ref.read(delaiDeRechercheProvider), () => _chercher(texte));
  }

  Future<void> _chercher(String texte) async {
    state = SearchState(requete: texte, chargement: true);
    try {
      // Les deux en parallèle : ce sont de petites réponses, et changer d'onglet devient
      // instantané au lieu de relancer une attente.
      final resultats = await Future.wait<Object>(
          [_api.comptes(texte.trim()), _sons.rechercher(texte.trim())]);
      final page = resultats[0] as UserPage;
      final sons = resultats[1] as SoundPage;
      // Une réponse arrivée après une nouvelle frappe ne concerne plus l'écran : sur un
      // réseau lent, « aw » peut revenir après « awa » et l'écraser.
      if (!ref.mounted || state.requete != texte) return;
      state = SearchState(
        requete: texte,
        comptes: page.items,
        sons: sons.items,
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        cherche: true,
      );
    } on ApiError catch (e) {
      if (!ref.mounted || state.requete != texte) return;
      state = SearchState(requete: texte, erreur: e.message);
    }
  }

  Future<void> reessayer() => _chercher(state.requete);

  Future<void> chargerLaSuite() async {
    final s = state;
    if (s.chargement || !s.hasMore || s.cursor == null) return;
    state = SearchState(
        requete: s.requete, comptes: s.comptes, sons: s.sons, cursor: s.cursor,
        hasMore: s.hasMore, chargement: true, cherche: true);
    try {
      final page = await _api.comptes(s.requete.trim(), apres: s.cursor);
      if (!ref.mounted || state.requete != s.requete) return;
      state = SearchState(
        requete: s.requete,
        comptes: [...s.comptes, ...page.items],
        sons: s.sons,
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        cherche: true,
      );
    } on ApiError catch (e) {
      if (!ref.mounted || state.requete != s.requete) return;
      state = SearchState(
          requete: s.requete, comptes: s.comptes, sons: s.sons, cursor: s.cursor,
          hasMore: s.hasMore, cherche: true, erreur: e.message);
    }
  }
}

final rechercheProvider =
    NotifierProvider.autoDispose<RechercheController, SearchState>(RechercheController.new);

/// Les sons tendance, montrés tant que rien n'est tapé.
final tendancesSonsProvider = FutureProvider.autoDispose<List<Sound>>(
    (ref) async => (await ref.watch(soundsApiProvider).tendances()).items);
