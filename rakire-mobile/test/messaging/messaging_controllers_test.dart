import 'dart:async';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/auth/application/auth_controller.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/features/feed/domain/video.dart';
import 'package:rakire/features/upload/data/file_uploader.dart';
import 'package:rakire/features/upload/domain/upload_ticket.dart';
import 'package:rakire/features/messaging/application/messaging_controllers.dart';
import 'package:rakire/features/messaging/data/messaging_api.dart';
import 'package:rakire/features/messaging/domain/messaging.dart';

const _awa = AppUser(id: 'awa', username: 'awa', displayName: 'Awa');
const _kouka = AppUser(id: 'kouka', username: 'kouka', displayName: 'Kouka');

ChatMessage _msg(String id, String de, {String conv = 'c1', String texte = 'salut'}) =>
    ChatMessage(
      id: id,
      conversationId: conv,
      senderId: de,
      kind: 'TEXT',
      content: texte,
      createdAt: DateTime(2026, 9, 26, 12),
    );

class _ApiFactice extends MessagingApi {
  _ApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final flux = StreamController<ChatMessage>.broadcast();
  List<Conversation> conversationsServeur = [
    Conversation(id: 'c1', autre: _awa, nonLus: 0),
    Conversation(id: 'c2', autre: _kouka, nonLus: 2),
  ];
  int chargements = 0;
  final lues = <String>[];
  ApiError? echecDEnvoi;
  int envois = 0;

  @override
  Stream<ChatMessage> arrivees() => flux.stream;

  @override
  Future<Page<Conversation>> conversations({String? apres, int taille = 20}) async {
    chargements++;
    return Page(items: conversationsServeur);
  }

  @override
  Future<Page<ChatMessage>> messages(String conversationId,
          {String? apres, int taille = 30}) async =>
      Page(items: [_msg('m1', 'awa', conv: conversationId)]);

  @override
  Future<ChatMessage> envoyer(String destinataireId, String texte) async {
    envois++;
    if (echecDEnvoi != null) throw echecDEnvoi!;
    return _msg('serveur-$envois', 'moi', texte: texte);
  }

  @override
  Future<ChatMessage> partagerVideo(String destinataireId, String videoId) async {
    envois++;
    if (echecDEnvoi != null) throw echecDEnvoi!;
    return ChatMessage(
        id: 'serveur-$envois', conversationId: 'c1', senderId: 'moi',
        kind: 'VIDEO_SHARE', createdAt: DateTime(2026, 9, 26));
  }

  String? typeDemande;
  int? tailleDemandee;
  String? cleEnvoyee;

  @override
  Future<UploadTicket> lienPourPhoto({required String contentType, required int taille}) async {
    typeDemande = contentType;
    tailleDemandee = taille;
    return UploadTicket(
      uploadUrl: 'http://stockage/photo',
      objectKey: 'uploads/moi/message-media/abc',
      expiresAt: DateTime.now().add(const Duration(minutes: 15)),
      maxSizeBytes: taille,
    );
  }

  @override
  Future<ChatMessage> envoyerPhoto(String destinataireId, String mediaKey) async {
    envois++;
    cleEnvoyee = mediaKey;
    return ChatMessage(
        id: 'serveur-$envois', conversationId: 'c1', senderId: 'moi',
        kind: 'IMAGE', mediaUrl: 'http://signe/photo', createdAt: DateTime(2026, 9, 26));
  }

  @override
  Future<void> marquerLue(String conversationId) async => lues.add(conversationId);

  @override
  Future<void> sourdine(String conversationId, bool active) async {}
}

class _TeleverseurFactice implements FileUploader {
  final envois = <(String, String)>[];

  @override
  Future<void> envoyer({
    required File fichier,
    required String url,
    required String contentType,
    void Function(double)? progression,
  }) async =>
      envois.add((url, contentType));
}

class _AuthFactice extends AuthController {
  @override
  Future<Me?> build() async => const Me(
        user: AppUser(id: 'moi', username: 'sidiki', displayName: 'Sidiki'),
        phone: '+22670000000',
        language: 'fr',
        dataSaver: false,
        unreadNotificationCount: 0,
      );
}

void main() {
  late _ApiFactice api;
  late _TeleverseurFactice televerseur;
  late ProviderContainer c;

  setUp(() async {
    api = _ApiFactice();
    televerseur = _TeleverseurFactice();
    c = ProviderContainer(overrides: [
      messagingApiProvider.overrideWithValue(api),
      fileUploaderProvider.overrideWithValue(televerseur),
      authControllerProvider.overrideWith(_AuthFactice.new),
    ]);
    await c.read(authControllerProvider.future);
    c.listen(conversationsProvider, (_, _) {});
  });
  tearDown(() => c.dispose());

  ConversationsController liste() => c.read(conversationsProvider.notifier);
  ChatController fil(String autreId) {
    c.listen(chatProvider(autreId), (_, _) {});
    return c.read(chatProvider(autreId).notifier);
  }

  ChatState etatDe(String autreId) => c.read(chatProvider(autreId));

  group('envoi', () {
    test('le message s’affiche tout de suite, puis prend son identifiant serveur', () async {
      final f = fil('awa');
      final envoi = f.envoyer('  bonjour  ', _awa);
      expect(etatDe('awa').messages.single.etat, EtatDEnvoi.enCours);
      expect(etatDe('awa').messages.single.content, 'bonjour');

      await envoi;
      expect(etatDe('awa').messages.single.id, 'serveur-1');
      expect(etatDe('awa').conversationId, 'c1', reason: 'la conversation naît au premier');
    });

    test('un échec se voit sur le message, et « Réessayer » le renvoie', () async {
      final f = fil('awa');
      api.echecDEnvoi = ApiError.reseau;
      await f.envoyer('bonjour', _awa);
      final rate = etatDe('awa').messages.single;
      expect(rate.etat, EtatDEnvoi.echec);

      api.echecDEnvoi = null;
      await f.reessayer(rate.id, _awa);
      expect(etatDe('awa').messages.single.etat, EtatDEnvoi.envoye);
      expect(etatDe('awa').messages, hasLength(1), reason: 'pas de doublon');
    });

    test('refusé par le serveur : on ne peut plus écrire, sans motif affiché', () async {
      final f = fil('awa');
      api.echecDEnvoi = ApiError('MESSAGING_NOT_ALLOWED');
      await f.envoyer('bonjour', _awa);
      expect(etatDe('awa').ecritureImpossible, isTrue);
      expect(etatDe('awa').erreur, isNull);
    });

    test('un message vide ne part pas', () async {
      await fil('awa').envoyer('   ', _awa);
      expect(api.envois, 0);
    });
  });

  group('réception en temps réel', () {
    test('conversation fermée : elle remonte en tête avec un non-lu de plus', () async {
      await liste().ouvrir();
      liste().ecouter();
      api.flux.add(_msg('m9', 'awa'));
      await Future<void>.delayed(Duration.zero);

      final etat = c.read(conversationsProvider);
      expect(etat.items.first.id, 'c1');
      expect(etat.items.first.nonLus, 1);
      expect(etat.nonLus, 3);
    });

    test('conversation ouverte : le message s’ajoute au fil et est lu aussitôt', () async {
      await liste().ouvrir();
      liste().ecouter();
      final f = fil('awa');
      await f.ouvrir(conversationId: 'c1');
      api.lues.clear();

      api.flux.add(_msg('m9', 'awa', texte: 'tu es là ?'));
      await Future<void>.delayed(Duration.zero);

      expect(etatDe('awa').messages.first.content, 'tu es là ?');
      expect(api.lues, ['c1']);
      expect(c.read(conversationsProvider).items.first.nonLus, 0);
    });

    test('une conversation inconnue fait relire la liste', () async {
      await liste().ouvrir();
      liste().ecouter();
      api.flux.add(_msg('m9', 'inconnu', conv: 'c-nouvelle'));
      await Future<void>.delayed(Duration.zero);
      expect(api.chargements, 2);
    });
  });

  test('ouvrir depuis un profil retrouve la conversation existante', () async {
    await liste().ouvrir();
    await fil('kouka').ouvrir();
    expect(etatDe('kouka').conversationId, 'c2');
    expect(etatDe('kouka').messages, isNotEmpty);
  });

  test('les conversations en sourdine ne comptent pas dans la pastille', () async {
    api.conversationsServeur = [
      Conversation(id: 'c1', autre: _awa, nonLus: 3, sourdine: true),
      Conversation(id: 'c2', autre: _kouka, nonLus: 2),
    ];
    await liste().ouvrir();
    expect(c.read(conversationsProvider).nonLus, 2);
  });

  group('pièces jointes', () {
    test('une vidéo partagée s’affiche aussitôt, puis part', () async {
      const video = FeedVideo(id: 'v1', author: _kouka);
      final envoi = fil('awa').partagerVideo(video, _awa);
      expect(etatDe('awa').messages.single.videoPartagee?.id, 'v1');
      expect(etatDe('awa').messages.single.etat, EtatDEnvoi.enCours);
      await envoi;
      expect(etatDe('awa').messages.single.etat, EtatDEnvoi.envoye);
    });

    test('une photo passe par le stockage, puis sa clé part dans le message', () async {
      final dossier = await Directory.systemTemp.createTemp('photo_');
      addTearDown(() async {
        try {
          await dossier.delete(recursive: true);
        } on FileSystemException {
          // Windows retient parfois le fichier un instant : sans conséquence.
        }
      });
      final photo = File('${dossier.path}/image.jpg')..writeAsBytesSync(List.filled(42, 1));

      final envoi = fil('awa').envoyerPhoto(photo, _awa);
      expect(etatDe('awa').messages.single.fichierLocal, photo.path,
          reason: 'montrée depuis le téléphone pendant l’envoi');
      await envoi;

      expect(api.typeDemande, 'image/jpeg');
      expect(api.tailleDemandee, 42);
      expect(televerseur.envois.single, ('http://stockage/photo', 'image/jpeg'));
      expect(api.cleEnvoyee, 'uploads/moi/message-media/abc');
      expect(etatDe('awa').messages.single.mediaUrl, 'http://signe/photo');
    });

    test('un format refusé échoue sans rien envoyer', () async {
      final f = File('${Directory.systemTemp.path}/document.pdf');
      await fil('awa').envoyerPhoto(f, _awa);
      expect(etatDe('awa').messages.single.etat, EtatDEnvoi.echec);
      expect(televerseur.envois, isEmpty);
    });

    test('typeDePhoto', () {
      expect(typeDePhoto('/x/IMG.JPG'), 'image/jpeg');
      expect(typeDePhoto('a.png'), 'image/png');
      expect(typeDePhoto('a.webp'), 'image/webp');
      expect(typeDePhoto('a.gif'), isNull);
    });
  });
}
