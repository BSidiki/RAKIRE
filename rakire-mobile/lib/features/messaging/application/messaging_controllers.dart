import 'dart:async';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/domain/video.dart';
import '../data/messaging_api.dart';
import '../domain/messaging.dart';

// ------------------------------------------------------------ liste des conversations

class ConversationsState {
  const ConversationsState({
    this.items = const [],
    this.cursor,
    this.hasMore = false,
    this.chargement = false,
    this.charge = false,
    this.erreur,
  });

  final List<Conversation> items;
  final String? cursor;
  final bool hasMore;
  final bool chargement;

  /// Vrai une fois la première page lue : avant, la liste vide ne veut rien dire.
  final bool charge;
  final String? erreur;

  /// Pastille du volet « Messages » : les conversations en sourdine n'y comptent pas.
  int get nonLus => items.where((c) => !c.sourdine).fold(0, (s, c) => s + c.nonLus);

  ConversationsState copyWith({
    List<Conversation>? items,
    String? cursor,
    bool? hasMore,
    bool? chargement,
    bool? charge,
    String? erreur,
    bool effacerErreur = false,
  }) =>
      ConversationsState(
        items: items ?? this.items,
        cursor: cursor ?? this.cursor,
        hasMore: hasMore ?? this.hasMore,
        chargement: chargement ?? this.chargement,
        charge: charge ?? this.charge,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
      );
}

/// Les conversations, et l'arrivée des messages en temps réel.
///
/// Vit le temps de la session, comme les notifications : c'est lui qui tient l'abonnement
/// `messageReceived` et qui distribue chaque message à la conversation ouverte, s'il y en
/// a une. La liste elle-même n'est chargée qu'à l'ouverture du volet « Messages ».
class ConversationsController extends Notifier<ConversationsState> {
  StreamSubscription<ChatMessage>? _abonnement;

  @override
  ConversationsState build() {
    ref.onDispose(() => _abonnement?.cancel());
    return const ConversationsState();
  }

  MessagingApi get _api => ref.read(messagingApiProvider);

  /// Commence à recevoir les messages. Une coupure n'est pas une erreur à montrer : les
  /// messages manqués apparaîtront au prochain chargement.
  void ecouter() {
    if (_abonnement != null) return;
    _abonnement = _api.arrivees().listen(
      recevoir,
      onError: (_) => _abonnement = null,
      onDone: () => _abonnement = null,
    );
  }

  /// Un message reçu : la conversation remonte en tête, et compte un non-lu de plus —
  /// sauf si elle est ouverte à l'écran, où le fil le marque lu aussitôt.
  void recevoir(ChatMessage message) {
    if (!ref.mounted) return;
    final fil = chatProvider(message.senderId);
    final ouverte = ref.exists(fil) && ref.read(fil.notifier).visible;
    if (ref.exists(fil)) ref.read(fil.notifier).recevoir(message);

    final existante = state.items.where((c) => c.id == message.conversationId).firstOrNull;
    if (existante == null) {
      // Nouvelle conversation, ou hors de la page chargée : la relire donne l'autre
      // personne et le bon compte de non-lus.
      if (state.charge) unawaited(rafraichir());
      return;
    }
    final maj = existante.copyWith(
      dernier: message,
      dernierMessageLe: message.createdAt,
      nonLus: ouverte ? 0 : existante.nonLus + 1,
    );
    state = state.copyWith(
        items: [maj, ...state.items.where((c) => c.id != existante.id)]);
  }

  /// Après un envoi : la conversation remonte en tête avec ce dernier message.
  void envoye(ChatMessage message, AppUser autre) {
    final existante = state.items.where((c) => c.id == message.conversationId).firstOrNull;
    final maj = (existante ??
            Conversation(id: message.conversationId!, autre: autre))
        .copyWith(dernier: message, dernierMessageLe: message.createdAt);
    state = state.copyWith(items: [maj, ...state.items.where((c) => c.id != maj.id)]);
  }

  /// Une conversation vient d'être lue : sa pastille s'efface.
  void lue(String conversationId) {
    state = state.copyWith(items: [
      for (final c in state.items) c.id == conversationId ? c.copyWith(nonLus: 0) : c,
    ]);
  }

  void sourdineLocale(String conversationId, bool active) {
    state = state.copyWith(items: [
      for (final c in state.items) c.id == conversationId ? c.copyWith(sourdine: active) : c,
    ]);
  }

  /// La conversation déjà connue avec cette personne, s'il y en a une.
  Conversation? avec(String userId) =>
      state.items.where((c) => c.autre.id == userId).firstOrNull;

  Future<void> ouvrir() async {
    if (!state.charge) await rafraichir();
  }

  Future<void> rafraichir() => _charger(apres: null);

  Future<void> chargerLaSuite() async {
    if (state.chargement || !state.hasMore || state.cursor == null) return;
    await _charger(apres: state.cursor);
  }

  Future<void> _charger({required String? apres}) async {
    state = state.copyWith(chargement: true, effacerErreur: true);
    try {
      final page = await _api.conversations(apres: apres);
      if (!ref.mounted) return;
      state = ConversationsState(
        items: apres == null ? page.items : [...state.items, ...page.items],
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        charge: true,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }
}

/// Libéré à la déconnexion, avec l'abonnement temps réel.
final conversationsProvider =
    NotifierProvider.autoDispose<ConversationsController, ConversationsState>(
        ConversationsController.new);

// ------------------------------------------------------------ fil d'une conversation

class ChatState {
  const ChatState({
    this.conversationId,
    this.messages = const [],
    this.cursor,
    this.hasMore = false,
    this.chargement = false,
    this.erreur,
    this.ecritureImpossible = false,
  });

  /// `null` tant qu'aucun message n'a été échangé : la conversation naît au premier.
  final String? conversationId;

  /// Du plus récent au plus ancien — l'ordre du serveur, et celui d'une liste inversée.
  final List<ChatMessage> messages;
  final String? cursor;
  final bool hasMore;
  final bool chargement;
  final String? erreur;

  /// Le serveur refuse désormais mes messages (blocage, préférence, âge). Sans en dire la
  /// raison, à dessein : distinguer les motifs révélerait qu'on a été bloqué.
  final bool ecritureImpossible;

  ChatState copyWith({
    String? conversationId,
    List<ChatMessage>? messages,
    String? cursor,
    bool? hasMore,
    bool? chargement,
    String? erreur,
    bool effacerErreur = false,
    bool? ecritureImpossible,
  }) =>
      ChatState(
        conversationId: conversationId ?? this.conversationId,
        messages: messages ?? this.messages,
        cursor: cursor ?? this.cursor,
        hasMore: hasMore ?? this.hasMore,
        chargement: chargement ?? this.chargement,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
        ecritureImpossible: ecritureImpossible ?? this.ecritureImpossible,
      );
}

/// Une conversation avec une personne, désignée par **son** identifiant : la conversation
/// peut ne pas exister encore.
class ChatController extends Notifier<ChatState> {
  ChatController(this.autreId);

  final String autreId;

  /// Vrai tant que le fil est à l'écran : un message reçu y est lu aussitôt.
  bool visible = false;
  int _prochainIdLocal = 0;

  @override
  ChatState build() => const ChatState();

  MessagingApi get _api => ref.read(messagingApiProvider);
  String? get _moi => ref.read(authControllerProvider).value?.user.id;

  /// Ouvre le fil : les derniers messages, puis la conversation marquée lue.
  Future<void> ouvrir({String? conversationId}) async {
    visible = true;
    final id = conversationId ??
        state.conversationId ??
        ref.read(conversationsProvider.notifier).avec(autreId)?.id;
    if (id == null) return; // Pas encore de conversation : elle naîtra au premier message.
    state = state.copyWith(conversationId: id, chargement: true, effacerErreur: true);
    try {
      final page = await _api.messages(id);
      if (!ref.mounted) return;
      state = state.copyWith(
        messages: page.items,
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        chargement: false,
      );
      await _marquerLue();
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  void fermer() => visible = false;

  /// Les messages plus anciens, en remontant.
  Future<void> chargerPlusAnciens() async {
    final id = state.conversationId;
    if (id == null || state.chargement || !state.hasMore || state.cursor == null) return;
    state = state.copyWith(chargement: true);
    try {
      final page = await _api.messages(id, apres: state.cursor);
      if (!ref.mounted) return;
      state = state.copyWith(
        messages: [...state.messages, ...page.items],
        cursor: page.nextCursor,
        hasMore: page.hasMore,
        chargement: false,
      );
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      state = state.copyWith(chargement: false, erreur: e.message);
    }
  }

  /// Envoie un texte. Il s'affiche **tout de suite**, marqué « en cours » : sur une
  /// connexion lente, un message qui n'apparaît qu'après deux secondes donne l'impression
  /// d'une application cassée, et pousse à renvoyer.
  Future<void> envoyer(String texte, AppUser autre) async {
    final propre = texte.trim();
    final moi = _moi;
    if (propre.isEmpty || moi == null) return;
    final local = ChatMessage(
      id: 'local-${_prochainIdLocal++}',
      conversationId: state.conversationId,
      senderId: moi,
      kind: 'TEXT',
      content: propre,
      createdAt: DateTime.now(),
      etat: EtatDEnvoi.enCours,
    );
    state = state.copyWith(messages: [local, ...state.messages]);
    await _transmettre(local, autre);
  }

  /// Renvoie un message dont l'envoi a échoué.
  Future<void> reessayer(String idLocal, AppUser autre) async {
    final message = state.messages.where((m) => m.id == idLocal).firstOrNull;
    if (message == null || message.etat != EtatDEnvoi.echec) return;
    _remplacer(idLocal, message.copyWith(etat: EtatDEnvoi.enCours));
    await _transmettre(message, autre);
  }

  /// Envoie une photo : montrée aussitôt depuis le téléphone, déposée directement sur le
  /// stockage par un lien signé — elle ne transite jamais par l'API —, puis référencée
  /// par sa clé. Le serveur en vérifie le format réel avant de l'accepter.
  Future<void> envoyerPhoto(File photo, AppUser autre) async {
    final moi = _moi;
    if (moi == null) return;
    final local = ChatMessage(
      id: 'local-${_prochainIdLocal++}',
      conversationId: state.conversationId,
      senderId: moi,
      kind: 'IMAGE',
      fichierLocal: photo.path,
      createdAt: DateTime.now(),
      etat: EtatDEnvoi.enCours,
    );
    state = state.copyWith(messages: [local, ...state.messages]);
    await _transmettre(local, autre);
  }

  /// Partage une vidéo dans la conversation.
  Future<void> partagerVideo(FeedVideo video, AppUser autre) async {
    final moi = _moi;
    if (moi == null) return;
    final local = ChatMessage(
      id: 'local-${_prochainIdLocal++}',
      conversationId: state.conversationId,
      senderId: moi,
      kind: 'VIDEO_SHARE',
      videoPartagee: video,
      createdAt: DateTime.now(),
      etat: EtatDEnvoi.enCours,
    );
    state = state.copyWith(messages: [local, ...state.messages]);
    await _transmettre(local, autre);
  }

  Future<ChatMessage> _envoyerSelonLeType(ChatMessage local) async {
    switch (local.kind) {
      case 'VIDEO_SHARE':
        return _api.partagerVideo(autreId, local.videoPartagee!.id);
      case 'IMAGE':
        final photo = File(local.fichierLocal!);
        final type = typeDePhoto(photo.path);
        if (type == null) throw ApiError('UPLOAD_TYPE_NOT_ALLOWED');
        final ticket =
            await _api.lienPourPhoto(contentType: type, taille: await photo.length());
        await ref
            .read(fileUploaderProvider)
            .envoyer(fichier: photo, url: ticket.uploadUrl, contentType: type);
        return _api.envoyerPhoto(autreId, ticket.objectKey);
      default:
        return _api.envoyer(autreId, local.content!);
    }
  }

  Future<void> _transmettre(ChatMessage local, AppUser autre) async {
    try {
      final envoye = await _envoyerSelonLeType(local);
      if (!ref.mounted) return;
      _remplacer(local.id, envoye);
      state = state.copyWith(conversationId: envoye.conversationId);
      if (ref.exists(conversationsProvider)) {
        ref.read(conversationsProvider.notifier).envoye(envoye, autre);
      }
    } on ApiError catch (e) {
      if (!ref.mounted) return;
      _remplacer(local.id, local.copyWith(etat: EtatDEnvoi.echec));
      state = state.copyWith(
        erreur: e.code == 'MESSAGING_NOT_ALLOWED' ? null : e.message,
        ecritureImpossible: e.code == 'MESSAGING_NOT_ALLOWED' ? true : null,
      );
    }
  }

  /// Un message de l'autre personne, arrivé en temps réel.
  void recevoir(ChatMessage message) {
    if (state.messages.any((m) => m.id == message.id)) return;
    state = state.copyWith(
      conversationId: message.conversationId,
      messages: [message, ...state.messages],
    );
    if (visible) unawaited(_marquerLue());
  }

  Future<void> sourdine(bool active) async {
    final id = state.conversationId;
    if (id == null) return;
    try {
      await _api.sourdine(id, active);
      if (ref.exists(conversationsProvider)) {
        ref.read(conversationsProvider.notifier).sourdineLocale(id, active);
      }
    } on ApiError catch (e) {
      if (ref.mounted) state = state.copyWith(erreur: e.message);
    }
  }

  Future<void> _marquerLue() async {
    final id = state.conversationId;
    if (id == null) return;
    try {
      await _api.marquerLue(id);
      if (ref.exists(conversationsProvider)) {
        ref.read(conversationsProvider.notifier).lue(id);
      }
    } on ApiError {
      // La pastille restera jusqu'à la prochaine ouverture : rien de grave.
    }
  }

  void _remplacer(String id, ChatMessage par) {
    state = state.copyWith(messages: [
      for (final m in state.messages) m.id == id ? par : m,
    ]);
  }
}

/// Une conversation par personne, libérée en quittant l'écran.
final chatProvider = NotifierProvider.autoDispose.family<ChatController, ChatState, String>(
    ChatController.new);

/// Le type d'une photo d'après son extension ; `null` si elle n'est pas acceptée. Le
/// serveur revérifie le format réel : ceci ne sert qu'à demander le bon lien signé.
String? typeDePhoto(String chemin) {
  final c = chemin.toLowerCase();
  if (c.endsWith('.jpg') || c.endsWith('.jpeg')) return 'image/jpeg';
  if (c.endsWith('.png')) return 'image/png';
  if (c.endsWith('.webp')) return 'image/webp';
  return null;
}
