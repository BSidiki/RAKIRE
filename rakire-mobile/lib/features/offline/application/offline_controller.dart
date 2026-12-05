import 'dart:async';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:path_provider/path_provider.dart';

import '../../../core/network/connection_watcher.dart';
import '../../../core/providers.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/domain/video.dart';
import '../data/hls.dart';
import '../data/offline_api.dart';
import '../data/offline_store.dart';
import '../domain/offline_video.dart';

/// Les budgets proposés, en octets. 0 : désactivé.
const List<int> budgetsProposes = [0, 50 * _mo, 100 * _mo, 200 * _mo];
const int _mo = 1000 * 1000;

/// Le serveur refuse les visionnages plus anciens : inutile de les garder au-delà.
const Duration anterioriteMaximaleDesVues = Duration(days: 30);

/// Taille maximale d'un envoi de visionnages, comme côté serveur.
const int _lotDeVues = 200;

/// Au-delà, les plus anciens visionnages en attente sont abandonnés : un téléphone resté
/// des semaines hors-ligne ne doit pas accumuler sans fin.
const int _vuesEnAttenteMax = 1000;

/// Délai minimal entre deux renouvellements automatiques du lot.
const Duration intervalleDeRenouvellement = Duration(hours: 6);

final offlineApiProvider =
    Provider<OfflineApi>((ref) => OfflineApi(ref.watch(graphQlClientProvider)));

final telechargeurProvider = Provider<Telechargeur>((ref) => HttpTelechargeur());

final offlineStoreProvider = FutureProvider<OfflineStore>((ref) async {
  final base = await getApplicationSupportDirectory();
  return OfflineStore(Directory('${base.path}/hors_ligne'));
});

/// Vrai si la connexion **en ce moment même** est gratuite (Wi-Fi).
///
/// Une fonction, et non une valeur : elle est rappelée avant chaque morceau téléchargé. Le
/// téléphone peut quitter le Wi-Fi au milieu d'un lot, et chaque octet de plus serait alors
/// payé par l'utilisateur sans qu'il l'ait demandé.
final wifiMaintenantProvider = Provider<bool Function()>((ref) =>
    () => ref.read(connectionProvider).value == ConnectionKind.gratuite);

class OfflineState {
  const OfflineState({
    this.reglages = const OfflineReglages(),
    this.videos = const [],
    this.charge = false,
    this.enCours = false,
    this.faites = 0,
    this.total = 0,
  });

  final OfflineReglages reglages;
  final List<OfflineVideo> videos;

  /// Vrai une fois l'index relu depuis le disque.
  final bool charge;
  final bool enCours;

  /// Progression du renouvellement en cours.
  final int faites;
  final int total;

  int get tailleOctets => videos.fold(0, (s, v) => s + v.tailleOctets);

  OfflineState copyWith({
    OfflineReglages? reglages,
    List<OfflineVideo>? videos,
    bool? charge,
    bool? enCours,
    int? faites,
    int? total,
  }) =>
      OfflineState(
        reglages: reglages ?? this.reglages,
        videos: videos ?? this.videos,
        charge: charge ?? this.charge,
        enCours: enCours ?? this.enCours,
        faites: faites ?? this.faites,
        total: total ?? this.total,
      );
}

class _WifiPerdu implements Exception {}

/// Le préchargement hors-ligne : **en Wi-Fi seulement**, dans un budget choisi.
///
/// Règles :
/// - désactivé tant que l'utilisateur ne l'a pas choisi ;
/// - le Wi-Fi est revérifié avant **chaque** morceau : s'il disparaît, tout s'arrête ;
/// - un fichier n'entre dans l'index qu'une fois complet ;
/// - l'ancien lot n'est supprimé qu'une fois le nouveau téléchargé : on n'est jamais sans
///   vidéos parce qu'un renouvellement a échoué ;
/// - l'espace occupé reste dans le budget, même après une interruption.
class OfflineController extends Notifier<OfflineState> {
  StreamSubscription<ConnectionKind>? _reseau;

  @override
  OfflineState build() {
    ref.onDispose(() => _reseau?.cancel());
    // Les vidéos du lot sont choisies pour un compte (« Pour toi ») : elles partent avec
    // lui. Sur un téléphone partagé, la personne suivante ne doit pas hériter de ce fil.
    ref.listen(authControllerProvider, (avant, apres) {
      if (avant?.value != null && apres.value == null) unawaited(viderLesVideos());
    });
    return const OfflineState();
  }

  Future<OfflineStore> get _store => ref.read(offlineStoreProvider.future);
  bool _wifi() => ref.read(wifiMaintenantProvider)();

  /// Relit le disque, puis renouvelle le lot si c'est le moment. Appelé à l'ouverture.
  Future<void> demarrer() async {
    await _charger();
    _reseau ??= ref.read(connectionWatcherProvider).changements.listen((type) {
      if (type != ConnectionKind.aucune) unawaited(envoyerLesVues());
      if (type == ConnectionKind.gratuite) unawaited(renouveler());
    });
    await envoyerLesVues();
    await renouveler();
  }

  Future<void> _charger() async {
    if (state.charge) return;
    final store = await _store;
    final reglages = await store.lireReglages();
    final videos = <OfflineVideo>[];
    for (final v in await store.lireIndex()) {
      // Un fichier disparu (nettoyage du système, stockage plein) sort de l'index.
      if (await store.fichier(v.fichier).exists()) videos.add(v);
    }
    if (!ref.mounted) return;
    state = state.copyWith(reglages: reglages, videos: videos, charge: true);
  }

  Future<void> choisirBudget(int octets) async {
    await _charger();
    final reglages = state.reglages.copyWith(budgetOctets: octets, invitationVue: true);
    await (await _store).ecrireReglages(reglages);
    state = state.copyWith(reglages: reglages);
    if (octets == 0) {
      await viderLesVideos();
    } else {
      await renouveler(force: true);
    }
  }

  Future<void> marquerInvitationVue() async {
    await _charger();
    final reglages = state.reglages.copyWith(invitationVue: true);
    await (await _store).ecrireReglages(reglages);
    state = state.copyWith(reglages: reglages);
  }

  /// Supprime toutes les vidéos téléchargées. Le budget choisi est conservé.
  Future<void> viderLesVideos() async {
    final store = await _store;
    await store.ecrireIndex(const []);
    await store.nettoyer(const []);
    if (ref.mounted) state = state.copyWith(videos: const []);
  }

  /// Télécharge le lot du moment, si les conditions sont réunies.
  ///
  /// [force] passe outre l'intervalle de six heures (changement de budget, bouton
  /// « Mettre à jour »), jamais l'exigence du Wi-Fi.
  Future<void> renouveler({bool force = false}) async {
    await _charger();
    final r = state.reglages;
    if (state.enCours || !r.actif || !_wifi()) return;
    final dernier = r.dernierRenouvellement;
    if (!force &&
        dernier != null &&
        DateTime.now().difference(dernier) < intervalleDeRenouvellement) {
      return;
    }

    state = state.copyWith(enCours: true, faites: 0, total: 0);
    final store = await _store;
    final anciens = {for (final v in state.videos) v.id: v};
    final nouveaux = <OfflineVideo>[];
    var complet = false;
    try {
      final lot = await ref.read(offlineApiProvider).lot(r.budgetOctets);
      if (ref.mounted) state = state.copyWith(total: lot.length);

      for (final donnees in lot) {
        final id = donnees['id'] as String;
        final deja = anciens[id];
        if (deja != null && await store.fichier(deja.fichier).exists()) {
          // Déjà sur le téléphone : on ne retélécharge rien, on rafraîchit les compteurs.
          nouveaux.add(OfflineVideo(
            id: id,
            donnees: donnees,
            fichier: deja.fichier,
            miniature: deja.miniature,
            tailleOctets: deja.tailleOctets,
            telechargeeLe: deja.telechargeeLe,
          ));
        } else {
          final telechargee = await _telecharger(store, donnees);
          if (telechargee != null) nouveaux.add(telechargee);
        }
        if (!ref.mounted) return;
        state = state.copyWith(faites: state.faites + 1);
      }
      complet = true;
    } on _WifiPerdu {
      // Arrêt net : pas un octet de plus sur les données mobiles.
    } on Object {
      // Serveur injoignable, réponse illisible : on garde ce qu'on a, on réessaiera.
    }

    // Lot complet : il remplace l'ancien. Lot interrompu : on garde le nouveau puis
    // l'ancien, dans la limite du budget.
    final conserves = _dansLeBudget(
      complet
          ? nouveaux
          : [
              ...nouveaux,
              ...anciens.values.where((a) => !nouveaux.any((n) => n.id == a.id)),
            ],
      r.budgetOctets,
    );
    await store.ecrireIndex(conserves);
    await store.nettoyer(conserves);
    final reglages =
        complet ? r.copyWith(dernierRenouvellement: DateTime.now()) : state.reglages;
    if (complet) await store.ecrireReglages(reglages);
    if (!ref.mounted) return;
    state = state.copyWith(videos: conserves, reglages: reglages, enCours: false);
  }

  /// Un visionnage fait sans réseau : gardé sur le téléphone jusqu'au retour du réseau.
  ///
  /// Dans le fil, un visionnage perdu fausse un compteur d'une unité et ne vaut pas une
  /// file persistante. Hors-ligne, c'est l'inverse : **tous** seraient perdus, et le
  /// créateur regardé dans un bus sans réseau ne serait jamais compté.
  Future<void> signalerVue({
    required String videoId,
    required int dureeVueMs,
    required bool termine,
  }) async {
    if (dureeVueMs <= 0) return;
    final store = await _store;
    await _avecLaFile(() async {
      final vues = await store.lireVues()
        ..add({
          'videoId': videoId,
          'watchMs': dureeVueMs,
          'completed': termine,
          'offline': true,
          'watchedAt': DateTime.now().toUtc().toIso8601String(),
        });
      await store.ecrireVues(vues.length > _vuesEnAttenteMax
          ? vues.sublist(vues.length - _vuesEnAttenteMax)
          : vues);
    });
  }

  /// La file des visionnages est lue puis réécrite : deux accès simultanés — un
  /// visionnage signalé pendant un envoi — perdraient l'un des deux. On les enchaîne.
  Future<void> _file = Future.value();
  Future<T> _avecLaFile<T>(Future<T> Function() action) {
    final resultat = _file.then((_) => action());
    _file = resultat.then((_) {}, onError: (_) {});
    return resultat;
  }

  bool _envoiEnCours = false;

  /// Envoie les visionnages en attente, par lots. Ce qui n'a pas pu partir reste.
  Future<void> envoyerLesVues() async {
    if (_envoiEnCours) return;
    _envoiEnCours = true;
    try {
      final store = await _store;
      final limite = DateTime.now().toUtc().subtract(anterioriteMaximaleDesVues);
      bool recent(Map<String, dynamic> v) =>
          DateTime.parse(v['watchedAt'] as String).isAfter(limite);

      while (true) {
        // Le serveur refuse au-delà de trente jours : ceux-là partent sans être envoyés.
        final lot = await _avecLaFile(() async {
          final vues = await store.lireVues();
          final valides = vues.where(recent).toList();
          if (valides.length != vues.length) await store.ecrireVues(valides);
          return valides.take(_lotDeVues).toList();
        });
        if (lot.isEmpty) return;

        await ref.read(feedApiProvider).enregistrerLesVues(lot);

        // Retire exactement ce qui est parti, relu depuis le disque : ce qui a été ajouté
        // pendant l'envoi reste.
        final partis = {for (final v in lot) '${v['videoId']}|${v['watchedAt']}'};
        await _avecLaFile(() async {
          final restantes = (await store.lireVues())
              .where((v) => !partis.contains('${v['videoId']}|${v['watchedAt']}'))
              .toList();
          await store.ecrireVues(restantes);
        });
      }
    } on Object {
      // Toujours pas de réseau : on réessaiera au prochain changement de connexion.
    } finally {
      _envoiEnCours = false;
    }
  }

  static List<OfflineVideo> _dansLeBudget(List<OfflineVideo> videos, int budget) {
    final gardees = <OfflineVideo>[];
    var cumul = 0;
    for (final v in videos) {
      if (cumul + v.tailleOctets > budget) continue;
      gardees.add(v);
      cumul += v.tailleOctets;
    }
    return gardees;
  }

  /// Télécharge une vidéo dans sa qualité la plus légère. `null` si elle n'en a pas, ou si
  /// son téléchargement échoue — les autres vidéos du lot continuent.
  ///
  /// Lève [_WifiPerdu] si le Wi-Fi disparaît : là, tout le lot s'arrête.
  Future<OfflineVideo?> _telecharger(OfflineStore store, Map<String, dynamic> donnees) async {
    final video = FeedVideo.fromJson(donnees);
    if (video.renditions.isEmpty) return null;
    final piste = ([...video.renditions]
          ..sort((a, b) => a.bitrateKbps.compareTo(b.bitrateKbps)))
        .first;
    final adresse = Uri.parse(piste.url);
    final hls = adresse.path.endsWith('.m3u8');
    final nom = '${video.id}.${hls ? 'ts' : 'mp4'}';
    final tele = ref.read(telechargeurProvider);
    final partiel = store.partiel(nom);
    await partiel.parent.create(recursive: true);

    try {
      if (!_wifi()) throw _WifiPerdu();
      final morceaux =
          hls ? Hls.morceaux(await tele.texte(adresse), adresse) : [adresse];
      final sortie = partiel.openWrite();
      try {
        for (final morceau in morceaux) {
          if (!_wifi()) throw _WifiPerdu();
          sortie.add(await tele.octets(morceau));
        }
      } finally {
        await sortie.close();
      }
      final complet = await partiel.rename(store.fichier(nom).path);

      String? miniature;
      final vignette = video.thumbnailUrl;
      if (vignette != null && _wifi()) {
        try {
          final nomVignette = '${video.id}.jpg';
          await store.fichier(nomVignette).writeAsBytes(await tele.octets(Uri.parse(vignette)));
          miniature = nomVignette;
        } on Object {
          // Sans miniature, la vidéo reste lisible.
        }
      }

      return OfflineVideo(
        id: video.id,
        donnees: donnees,
        fichier: nom,
        miniature: miniature,
        tailleOctets: await complet.length(),
        telechargeeLe: DateTime.now(),
      );
    } on _WifiPerdu {
      if (await partiel.exists()) await partiel.delete();
      rethrow;
    } on Object {
      if (await partiel.exists()) await partiel.delete();
      return null;
    }
  }
}

/// Vit toute la session de l'application : le préchargement ne dépend d'aucun écran.
final offlineControllerProvider =
    NotifierProvider<OfflineController, OfflineState>(OfflineController.new);
