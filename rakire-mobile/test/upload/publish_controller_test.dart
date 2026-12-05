import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/feed/domain/video.dart';
import 'package:rakire/features/upload/application/publish_controller.dart';
import 'package:rakire/features/upload/data/file_uploader.dart';
import 'package:rakire/features/upload/data/upload_api.dart';
import 'package:rakire/features/upload/data/video_shrinker.dart';
import 'package:rakire/features/upload/domain/upload_ticket.dart';

/// Une API qui compte les appels sans rien envoyer.
class _UploadApiFactice extends UploadApi {
  _UploadApiFactice()
      : super(GraphQLClient(
          link: HttpLink('http://localhost/graphql'),
          cache: GraphQLCache(),
        ));

  int liensDemandes = 0;
  int videosCreees = 0;
  int? tailleDemandee;
  String? typeDemande;
  List<String>? hashtagsRecus;

  @override
  Future<UploadTicket> demanderUnLien({
    required String contentType,
    required int sizeBytes,
  }) async {
    liensDemandes++;
    tailleDemandee = sizeBytes;
    typeDemande = contentType;
    return UploadTicket(
      uploadUrl: 'http://stockage/objet',
      objectKey: 'uploads/u1/video/abc',
      expiresAt: DateTime.now().add(const Duration(minutes: 15)),
      maxSizeBytes: sizeBytes,
    );
  }

  @override
  Future<PublishedVideo> creer({
    required String objectKey,
    String? caption,
    String visibility = 'PUBLIC',
    List<String> hashtags = const [],
  }) async {
    videosCreees++;
    hashtagsRecus = hashtags;
    return const PublishedVideo(
      video: FeedVideo(
        id: 'v1',
        author: AppUser(id: 'u1', username: 'awa', displayName: 'Awa'),
      ),
      status: 'PROCESSING',
    );
  }

  /// Les statuts que le serveur enverrait ; un flux vide par défaut.
  Stream<PublishedVideo> statuts = const Stream<PublishedVideo>.empty();

  @override
  Stream<PublishedVideo> suivreLeStatut(String videoId) => statuts;
}

/// Un téléverseur qui note ce qu'on lui confie, sans toucher au réseau.
class _UploaderFactice implements FileUploader {
  int envois = 0;
  File? dernierFichier;

  @override
  Future<void> envoyer({
    required File fichier,
    required String url,
    required String contentType,
    void Function(double)? progression,
  }) async {
    envois++;
    dernierFichier = fichier;
    progression?.call(1);
  }
}

/// Un réducteur qui imite le réencodage sans lancer ffmpeg.
class _ShrinkerFactice implements VideoShrinker {
  _ShrinkerFactice(this._remplacant);

  /// Le fichier rendu à la place de l'original, ou `null` pour rendre l'original.
  final File? _remplacant;

  int appels = 0;
  int nettoyages = 0;

  /// Durée rapportée pour tout fichier : 20 secondes, sous la limite.
  Duration? dureeRapportee = const Duration(seconds: 20);

  @override
  Future<Duration?> duree(File source) async => dureeRapportee;

  int annulations = 0;
  ApiError? aLever;

  @override
  Future<ShrinkResult> reduire(
    File source, {
    required int cibleOctets,
    void Function(double)? progression,
  }) async {
    appels++;
    progression?.call(1);
    if (aLever != null) throw aLever!;
    if (_remplacant == null) {
      return ShrinkResult(fichier: source, reencode: false);
    }
    return ShrinkResult(fichier: _remplacant, reencode: true);
  }

  @override
  Future<void> annuler() async => annulations++;

  @override
  Future<void> nettoyer() async => nettoyages++;
}

void main() {
  late Directory dossier;
  late _UploadApiFactice api;
  late _UploaderFactice televerseur;

  setUp(() {
    dossier = Directory.systemTemp.createTempSync('rakire_test');
    api = _UploadApiFactice();
    televerseur = _UploaderFactice();
  });

  tearDown(() {
    // Windows garde parfois une poignée sur un fichier qu'on vient d'écrire : le ménage
    // des fichiers d'essai ne doit pas faire échouer un test qui a réussi.
    try {
      dossier.deleteSync(recursive: true);
    } on FileSystemException {
      // Le système récupérera le dossier temporaire.
    }
  });

  /// Un fichier de la taille demandée, sans en écrire le contenu.
  ///
  /// On positionne le curseur à la fin plutôt que d'écrire vingt-cinq mégaoctets de
  /// zéros : seule la taille compte ici, et la suite de tests doit rester rapide.
  File fichierDe(int octets, {String nom = 'video.mp4'}) {
    final fichier = File('${dossier.path}${Platform.pathSeparator}$nom');
    final poignee = fichier.openSync(mode: FileMode.write);
    try {
      if (octets > 0) {
        poignee.setPositionSync(octets - 1);
        poignee.writeByteSync(0);
      }
    } finally {
      poignee.closeSync();
    }
    return fichier;
  }

  ProviderContainer conteneurAvec(VideoShrinker reducteur) => ProviderContainer(
        overrides: [
          uploadApiProvider.overrideWithValue(api),
          fileUploaderProvider.overrideWithValue(televerseur),
          videoShrinkerProvider.overrideWithValue(reducteur),
        ],
      );

  test('une video legere part telle quelle, sans reencodage', () async {
    // Reencoder ce qui tient deja degraderait l'image pour rien, en consommant du temps
    // et de la batterie sur un telephone modeste.
    final reducteur = _ShrinkerFactice(null);
    final conteneur = conteneurAvec(reducteur);
    addTearDown(conteneur.dispose);

    final controleur = conteneur.read(publishControllerProvider.notifier);
    await controleur.choisir(fichierDe(2048));

    expect(conteneur.read(publishControllerProvider).seraCompresse, isFalse);

    await controleur.publier();

    expect(reducteur.appels, 1, reason: 'le reducteur decide, pas l ecran');
    expect(reducteur.nettoyages, 0, reason: 'rien d intermediaire a effacer');
    expect(api.tailleDemandee, 2048);
    expect(televerseur.envois, 1);
  });

  test('une video trop lourde est reencodee, et c est la copie qui part',
      () async {
    // Le point du test : la taille annoncee au serveur est signee dans l'URL. Annoncer
    // celle de l'original puis envoyer la copie ferait rejeter l'envoi par le stockage.
    final copie = fichierDe(1000, nom: 'reduite.mp4');
    final reducteur = _ShrinkerFactice(copie);
    final conteneur = conteneurAvec(reducteur);
    addTearDown(conteneur.dispose);

    final controleur = conteneur.read(publishControllerProvider.notifier);
    await controleur.choisir(fichierDe(VideoUploadRules.maxSizeBytes + 5000));

    expect(conteneur.read(publishControllerProvider).seraCompresse, isTrue);

    await controleur.publier();

    expect(api.tailleDemandee, 1000, reason: 'la taille est celle de la copie');
    expect(televerseur.dernierFichier!.path, copie.path);
    expect(reducteur.nettoyages, 1, reason: 'la copie ne sert plus');
  });

  test('un format non accepte est refuse avant tout appel', () async {
    final reducteur = _ShrinkerFactice(null);
    final conteneur = conteneurAvec(reducteur);
    addTearDown(conteneur.dispose);

    final controleur = conteneur.read(publishControllerProvider.notifier);
    await controleur.choisir(fichierDe(1024, nom: 'clip.avi'));

    await controleur.publier();

    expect(reducteur.appels, 0);
    expect(api.liensDemandes, 0);
    expect(televerseur.envois, 0);
    expect(conteneur.read(publishControllerProvider).erreur,
        contains("n'est pas accepté"));
  });

  test('une video irreductible ne part pas sur le reseau', () async {
    // Meme au palier le plus bas, une video trop longue reste trop lourde. La faire
    // monter pour se la faire refuser depenserait le forfait de l'utilisateur.
    final reducteur = _ShrinkerFactice(null)..aLever = ApiError('UPLOAD_TOO_LARGE');
    final conteneur = conteneurAvec(reducteur);
    addTearDown(conteneur.dispose);

    final controleur = conteneur.read(publishControllerProvider.notifier);
    await controleur.choisir(fichierDe(VideoUploadRules.maxSizeBytes + 1));

    await controleur.publier();

    expect(api.liensDemandes, 0);
    expect(televerseur.envois, 0);
    expect(conteneur.read(publishControllerProvider).etape, PublishStep.prete);
    expect(conteneur.read(publishControllerProvider).erreur, isNotNull);
  });

  test('le parcours nominal enchaine lien, envoi puis creation', () async {
    final conteneur = conteneurAvec(_ShrinkerFactice(null));
    addTearDown(conteneur.dispose);

    final controleur = conteneur.read(publishControllerProvider.notifier);
    await controleur.choisir(fichierDe(2048));

    await controleur.publier(legende: 'Bonjour #ouaga', hashtags: ['ouaga']);

    expect(api.liensDemandes, 1);
    expect(televerseur.envois, 1);
    expect(api.videosCreees, 1);
    expect(api.hashtagsRecus, ['ouaga']);
    expect(api.typeDemande, 'video/mp4');

    // La vidéo existe mais reste en préparation : c'est l'abonnement qui dira quand elle
    // est publiée.
    expect(
        conteneur.read(publishControllerProvider).etape, PublishStep.traitement);
    expect(conteneur.read(publishControllerProvider).videoId, 'v1');
  });

  test('annuler remet tout a zero', () async {
    final conteneur = conteneurAvec(_ShrinkerFactice(null));
    addTearDown(conteneur.dispose);

    final controleur = conteneur.read(publishControllerProvider.notifier);
    await controleur.choisir(fichierDe(1024));
    expect(conteneur.read(publishControllerProvider).fichier, isNotNull);

    controleur.annuler();

    expect(conteneur.read(publishControllerProvider).etape, PublishStep.repos);
    expect(conteneur.read(publishControllerProvider).fichier, isNull);
  });

  group('refus et suivi du traitement', () {
    PublishedVideo statut(String status, {String? motif}) => PublishedVideo(
          video: const FeedVideo(
              id: 'v1', author: AppUser(id: 'u1', username: 'awa', displayName: 'Awa')),
          status: status,
          motifDeRefus: motif,
        );

    test('une vidéo trop longue est refusée au choix, sans un octet envoyé', () async {
      // Le cas réel : « Wajou », 4 min 01, partie entière (17 Mo) pour être refusée.
      final reducteur = _ShrinkerFactice(null)
        ..dureeRapportee = const Duration(minutes: 4, seconds: 1);
      final conteneur = conteneurAvec(reducteur);
      addTearDown(conteneur.dispose);
      final controleur = conteneur.read(publishControllerProvider.notifier);

      await controleur.choisir(fichierDe(2048));
      await controleur.publier();

      final etat = conteneur.read(publishControllerProvider);
      expect(etat.etape, PublishStep.repos);
      expect(etat.erreur, contains('4 min 01'));
      expect(etat.erreur, contains('3 min'));
      expect(api.liensDemandes, 0);
      expect(televerseur.envois, 0);
    });

    test('une durée illisible n’empêche pas l’envoi : le serveur vérifiera', () async {
      final reducteur = _ShrinkerFactice(null)..dureeRapportee = null;
      final conteneur = conteneurAvec(reducteur);
      addTearDown(conteneur.dispose);
      final controleur = conteneur.read(publishControllerProvider.notifier);

      await controleur.choisir(fichierDe(2048));
      await controleur.publier();

      expect(televerseur.envois, 1);
    });

    test('un refus du serveur arrive avec son motif', () async {
      api.statuts = Stream.fromIterable([
        statut('PROCESSING'),
        statut('REJECTED', motif: 'TOO_LONG'),
      ]);
      final conteneur = conteneurAvec(_ShrinkerFactice(null));
      addTearDown(conteneur.dispose);
      final controleur = conteneur.read(publishControllerProvider.notifier);

      await controleur.choisir(fichierDe(2048));
      await controleur.publier();
      await Future<void>.delayed(Duration.zero);

      final etat = conteneur.read(publishControllerProvider);
      expect(etat.etape, PublishStep.refusee);
      expect(etat.motifDeRefus, 'TOO_LONG');
    });

    test('un suivi interrompu ne vaut jamais publication', () async {
      // Le bogue : l'échec de l'abonnement affichait « Votre vidéo est en ligne » pour une
      // vidéo que le serveur avait refusée.
      api.statuts = Stream.error(Exception('socket fermée'));
      final conteneur = conteneurAvec(_ShrinkerFactice(null));
      addTearDown(conteneur.dispose);
      final controleur = conteneur.read(publishControllerProvider.notifier);

      await controleur.choisir(fichierDe(2048));
      await controleur.publier();
      await Future<void>.delayed(Duration.zero);

      expect(conteneur.read(publishControllerProvider).etape, PublishStep.enPreparation);
    });
  });
}
