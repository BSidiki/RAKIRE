import 'dart:convert';
import 'dart:io';

import '../domain/offline_video.dart';

/// Le dossier des vidéos hors-ligne : fichiers, index et réglages.
///
/// Tout passe par ici, et rien d'autre ne touche au disque : c'est ce qui permet de
/// garantir qu'aucun fichier n'est laissé derrière — ni morceau à moitié écrit, ni vidéo
/// sortie de l'index.
class OfflineStore {
  OfflineStore(this.dossier);

  final Directory dossier;

  File get _index => File('${dossier.path}/index.json');
  File get _reglages => File('${dossier.path}/reglages.json');
  File get _vues => File('${dossier.path}/vues.json');

  File fichier(String nom) => File('${dossier.path}/$nom');

  /// Un fichier en cours d'écriture : renommé seulement une fois complet, pour qu'une
  /// coupure ne laisse jamais une vidéo tronquée passer pour une vidéo entière.
  File partiel(String nom) => File('${dossier.path}/$nom.part');

  Future<void> _preparer() => dossier.create(recursive: true);

  Future<List<OfflineVideo>> lireIndex() async {
    try {
      final liste = jsonDecode(await _index.readAsString()) as List;
      return liste
          .map((e) => OfflineVideo.fromJson((e as Map).cast<String, dynamic>()))
          .toList();
    } on Object {
      // Pas encore d'index, ou un index illisible : on repart de rien plutôt que de bloquer.
      return [];
    }
  }

  Future<void> ecrireIndex(List<OfflineVideo> videos) async {
    await _preparer();
    // Écrit à côté puis renommé : une coupure pendant l'écriture ne corrompt pas l'index.
    final tmp = File('${_index.path}.tmp');
    await tmp.writeAsString(jsonEncode([for (final v in videos) v.toJson()]));
    await tmp.rename(_index.path);
  }

  Future<OfflineReglages> lireReglages() async {
    try {
      return OfflineReglages.fromJson(
          (jsonDecode(await _reglages.readAsString()) as Map).cast<String, dynamic>());
    } on Object {
      return const OfflineReglages();
    }
  }

  Future<void> ecrireReglages(OfflineReglages reglages) async {
    await _preparer();
    await _reglages.writeAsString(jsonEncode(reglages.toJson()));
  }

  /// Les visionnages faits sans réseau, en attente d'envoi.
  Future<List<Map<String, dynamic>>> lireVues() async {
    try {
      return (jsonDecode(await _vues.readAsString()) as List)
          .map((e) => (e as Map).cast<String, dynamic>())
          .toList();
    } on Object {
      return [];
    }
  }

  Future<void> ecrireVues(List<Map<String, dynamic>> vues) async {
    await _preparer();
    final tmp = File('${_vues.path}.tmp');
    await tmp.writeAsString(jsonEncode(vues));
    await tmp.rename(_vues.path);
  }

  /// Supprime tout ce qui n'appartient pas à [conserves] : fichiers d'anciennes vidéos,
  /// morceaux interrompus, miniatures orphelines. Les réglages et l'index restent.
  Future<void> nettoyer(List<OfflineVideo> conserves) async {
    if (!await dossier.exists()) return;
    final gardes = <String>{
      'index.json',
      'reglages.json',
      'vues.json',
      for (final v in conserves) v.fichier,
      for (final v in conserves)
        if (v.miniature != null) v.miniature!,
    };
    await for (final entree in dossier.list()) {
      if (entree is! File) continue;
      final nom = entree.uri.pathSegments.last;
      if (!gardes.contains(nom)) {
        try {
          await entree.delete();
        } on FileSystemException {
          // Fichier encore ouvert par le lecteur : il partira au prochain nettoyage.
        }
      }
    }
  }
}
