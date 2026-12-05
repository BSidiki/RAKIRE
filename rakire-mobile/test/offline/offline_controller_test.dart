import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/format/nombres.dart';
import 'package:rakire/features/auth/application/auth_controller.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/features/offline/application/offline_controller.dart';
import 'package:rakire/features/offline/data/hls.dart';
import 'package:rakire/features/offline/data/offline_api.dart';
import 'package:rakire/features/offline/data/offline_store.dart';

const _base = 'http://cdn.test/rakire-media/videos';

/// Une vidéo du lot : trois morceaux de 10 octets en 240p, une miniature.
Map<String, dynamic> _video(String id) => {
      'id': id,
      'author': {'id': 'a', 'username': 'awa', 'displayName': 'Awa'},
      'thumbnailUrl': '$_base/$id/miniature.jpg',
      'renditions': [
        {'quality': 'Q480', 'url': '$_base/$id/q480.m3u8', 'bitrateKbps': 900},
        {'quality': 'Q240', 'url': '$_base/$id/q240.m3u8', 'bitrateKbps': 300},
      ],
    };

class _ApiFactice extends OfflineApi {
  _ApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  List<String> ids = ['v1', 'v2'];
  int appels = 0;

  @override
  Future<List<Map<String, dynamic>>> lot(int budgetOctets) async {
    appels++;
    return [for (final id in ids) _video(id)];
  }
}

class _ReseauFactice implements Telechargeur {
  final demandes = <Uri>[];

  /// Appelé après chaque morceau : permet de couper le Wi-Fi en plein téléchargement.
  void Function(int morceauxServis)? apresMorceau;
  int _morceaux = 0;

  @override
  Future<String> texte(Uri adresse) async {
    demandes.add(adresse);
    return '#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\nq240_0.ts\n#EXTINF:4,\nq240_1.ts\n'
        '#EXTINF:4,\nq240_2.ts\n#EXT-X-ENDLIST\n';
  }

  @override
  Future<List<int>> octets(Uri adresse) async {
    demandes.add(adresse);
    if (adresse.path.endsWith('.ts')) {
      _morceaux++;
      apresMorceau?.call(_morceaux);
      final numero = int.parse(adresse.pathSegments.last.split('_').last.split('.').first);
      return List.filled(10, numero);
    }
    return List.filled(5, 9); // miniature
  }

  int get morceauxDemandes => demandes.where((u) => u.path.endsWith('.ts')).length;
}

class _AuthFactice extends AuthController {
  @override
  Future<Me?> build() async => const Me(
        user: AppUser(id: 'u1', username: 'sidiki', displayName: 'Sidiki'),
        phone: '+22670000000',
        language: 'fr',
        dataSaver: false,
        unreadNotificationCount: 0,
      );
}

/// Supprime le dossier du test, en tolérant Windows.
///
/// Un fichier qu'un antivirus ou l'indexation tient ouvert un instant reste « en attente
/// de suppression » : le dossier, pourtant vide, refuse alors d'être supprimé. Ce n'est pas
/// l'application — le dossier est vide quand l'erreur survient —, et un dossier temporaire
/// oublié ne doit pas faire échouer un test.
Future<void> _supprimer(Directory dossier) async {
  for (var essai = 0; essai < 5; essai++) {
    if (!await dossier.exists()) return;
    try {
      await dossier.delete(recursive: true);
      return;
    } on FileSystemException {
      await Future<void>.delayed(const Duration(milliseconds: 100));
    }
  }
}

void main() {
  late Directory dossier;
  late _ApiFactice api;
  late _ReseauFactice reseau;
  late ProviderContainer conteneur;
  var wifi = true;

  setUp(() async {
    dossier = await Directory.systemTemp.createTemp('hors_ligne_');
    api = _ApiFactice();
    reseau = _ReseauFactice();
    wifi = true;
    conteneur = ProviderContainer(overrides: [
      offlineStoreProvider.overrideWith((ref) async => OfflineStore(dossier)),
      offlineApiProvider.overrideWithValue(api),
      telechargeurProvider.overrideWithValue(reseau),
      wifiMaintenantProvider.overrideWithValue(() => wifi),
      authControllerProvider.overrideWith(_AuthFactice.new),
    ]);
    await conteneur.read(authControllerProvider.future);
  });
  tearDown(() async {
    conteneur.dispose();
    await _supprimer(dossier);
  });

  OfflineController controleur() => conteneur.read(offlineControllerProvider.notifier);
  OfflineState etat() => conteneur.read(offlineControllerProvider);
  List<String> fichiers() =>
      dossier.listSync().map((f) => f.uri.pathSegments.last).toList()..sort();

  test('désactivé par défaut : rien n’est demandé, rien n’est écrit', () async {
    await controleur().renouveler(force: true);
    expect(api.appels, 0);
    expect(reseau.demandes, isEmpty);
    expect(etat().reglages.actif, isFalse);
  });

  test('sans Wi-Fi, même activé, aucun octet ne passe', () async {
    wifi = false;
    await controleur().choisirBudget(budgetsProposes[1]);
    expect(api.appels, 0);
    expect(reseau.demandes, isEmpty);
  });

  test('télécharge la piste la plus légère, morceaux bout à bout, sans .part', () async {
    await controleur().choisirBudget(budgetsProposes[1]);

    expect(etat().videos.map((v) => v.id), ['v1', 'v2']);
    expect(reseau.demandes.any((u) => u.path.contains('q480')), isFalse,
        reason: 'la 480p ne doit pas être téléchargée');
    final contenu = await File('${dossier.path}/v1.ts').readAsBytes();
    expect(contenu, [...List.filled(10, 0), ...List.filled(10, 1), ...List.filled(10, 2)]);
    expect(etat().videos.first.tailleOctets, 30);
    expect(fichiers(), ['index.json', 'reglages.json', 'v1.jpg', 'v1.ts', 'v2.jpg', 'v2.ts']);
  });

  test('le Wi-Fi coupé en plein morceau arrête tout, sans fichier partiel', () async {
    reseau.apresMorceau = (n) {
      if (n == 2) wifi = false; // au milieu de la première vidéo
    };
    await controleur().choisirBudget(budgetsProposes[1]);

    expect(reseau.morceauxDemandes, 2, reason: 'plus un octet après la coupure');
    expect(etat().videos, isEmpty);
    expect(fichiers().where((f) => f.endsWith('.part')), isEmpty);
    expect(etat().enCours, isFalse);
  });

  test('l’ancien lot n’est supprimé qu’une fois le nouveau complet', () async {
    await controleur().choisirBudget(budgetsProposes[1]); // v1, v2
    api.ids = ['v3', 'v4'];
    reseau.apresMorceau = (n) {
      // Le compteur suit depuis le premier lot (6 morceaux) : v3 = 7 à 9, v4 commence à 10.
      if (n == 10) wifi = false; // v3 complète, v4 interrompue
    };
    await controleur().renouveler(force: true);

    // Interrompu : v3 est là, et v1, v2 aussi — on n'est pas resté sans vidéos.
    expect(etat().videos.map((v) => v.id), ['v3', 'v1', 'v2']);

    wifi = true;
    reseau.apresMorceau = null;
    await controleur().renouveler(force: true);
    // Complet : le nouveau lot remplace l'ancien, fichiers compris.
    expect(etat().videos.map((v) => v.id), ['v3', 'v4']);
    expect(fichiers().where((f) => f.endsWith('.ts')), ['v3.ts', 'v4.ts']);
  });

  test('après une interruption, l’espace occupé reste dans le budget', () async {
    await controleur().choisirBudget(budgetsProposes[1]);
    // Budget ramené à 60 octets (deux vidéos de 30) par les réglages sur disque.
    final store = OfflineStore(dossier);
    await store.ecrireReglages((await store.lireReglages()).copyWith(budgetOctets: 60));
    conteneur.invalidate(offlineControllerProvider);

    api.ids = ['v3', 'v4'];
    reseau.apresMorceau = (n) {
      if (n == 11) wifi = false; // v3 complète, v4 interrompue
    };
    await controleur().renouveler(force: true);

    expect(etat().tailleOctets, lessThanOrEqualTo(60));
    expect(etat().videos.first.id, 'v3', reason: 'le plus récent passe en premier');
  });

  test('pas plus d’un renouvellement toutes les six heures, sauf demande', () async {
    await controleur().choisirBudget(budgetsProposes[1]);
    await controleur().renouveler();
    expect(api.appels, 1);
    await controleur().renouveler(force: true);
    expect(api.appels, 2);
  });

  test('une vidéo déjà présente n’est pas retéléchargée', () async {
    await controleur().choisirBudget(budgetsProposes[1]);
    final avant = reseau.morceauxDemandes;
    await controleur().renouveler(force: true);
    expect(reseau.morceauxDemandes, avant);
  });

  test('se déconnecter efface les vidéos : elles étaient choisies pour ce compte', () async {
    await controleur().choisirBudget(budgetsProposes[1]);
    expect(etat().videos, isNotEmpty);

    conteneur.read(authControllerProvider.notifier).state = const AsyncData(null);
    await Future<void>.delayed(const Duration(milliseconds: 50));

    expect(etat().videos, isEmpty);
    expect(fichiers().where((f) => f.endsWith('.ts')), isEmpty);
    expect(etat().reglages.actif, isTrue, reason: 'le réglage du téléphone reste');
  });

  group('Hls.morceaux', () {
    final adresse = Uri.parse('$_base/v1/q240.m3u8');
    test('adresses relatives et absolues', () {
      final m = Hls.morceaux('#EXTM3U\n#EXTINF:4,\na.ts\n#EXTINF:4,\nhttp://autre/b.ts\n', adresse);
      expect(m.map((u) => u.toString()),
          ['$_base/v1/a.ts', 'http://autre/b.ts']);
    });
    test('refuse une playlist maîtresse, vide ou qui n’en est pas une', () {
      expect(() => Hls.morceaux('#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nq.m3u8\n', adresse),
          throwsFormatException);
      expect(() => Hls.morceaux('#EXTM3U\n', adresse), throwsFormatException);
      expect(() => Hls.morceaux('<html>', adresse), throwsFormatException);
    });
  });

  test('tailleLisible', () {
    expect(tailleLisible(850 * 1000), '850 Ko');
    expect(tailleLisible(43 * 1000 * 1000), '43 Mo');
    expect(tailleLisible(1200 * 1000 * 1000), '1,2 Go');
  });
}
