import '../../../core/domain/user.dart';
import '../../feed/domain/video.dart';
import '../../../l10n/l10n.dart';

export '../../../core/domain/page.dart';

/// Où en est un message que j'ai écrit.
enum EtatDEnvoi { envoye, enCours, echec }

/// Un message d'une conversation.
class ChatMessage {
  const ChatMessage({
    required this.id,
    required this.conversationId,
    required this.senderId,
    required this.kind,
    required this.createdAt,
    this.content,
    this.mediaUrl,
    this.videoPartagee,
    this.fichierLocal,
    this.etat = EtatDEnvoi.envoye,
  });

  /// Identifiant du serveur, ou identifiant local tant que l'envoi n'a pas abouti.
  final String id;
  final String? conversationId;
  final String senderId;

  /// `TEXT`, `VIDEO_SHARE`, `IMAGE`, `VOICE`.
  final String kind;
  final String? content;
  final String? mediaUrl;

  /// La vidéo d'un message `VIDEO_SHARE`.
  final FeedVideo? videoPartagee;

  /// Chemin de la photo sur le téléphone, le temps de son envoi : on la montre aussitôt,
  /// sans attendre qu'elle ait fait l'aller-retour par le serveur.
  final String? fichierLocal;
  final DateTime createdAt;
  final EtatDEnvoi etat;

  bool deMoi(String? moiId) => senderId == moiId;

  /// Ce qu'on affiche en aperçu dans la liste des conversations.
  String get apercu => switch (kind) {
        'VIDEO_SHARE' => textes.messagingPreviewVideo,
        'IMAGE' => textes.messagingPreviewPhoto,
        'VOICE' => textes.messagingPreviewVoice,
        _ => content ?? '',
      };

  ChatMessage copyWith({EtatDEnvoi? etat}) => ChatMessage(
        id: id,
        conversationId: conversationId,
        senderId: senderId,
        kind: kind,
        createdAt: createdAt,
        content: content,
        mediaUrl: mediaUrl,
        videoPartagee: videoPartagee,
        fichierLocal: fichierLocal,
        etat: etat ?? this.etat,
      );

  factory ChatMessage.fromJson(Map<String, dynamic> json) => ChatMessage(
        id: json['id'] as String,
        conversationId: json['conversationId'] as String?,
        senderId: (json['sender'] as Map<String, dynamic>)['id'] as String,
        kind: json['kind'] as String? ?? 'TEXT',
        content: json['content'] as String?,
        mediaUrl: json['mediaUrl'] as String?,
        videoPartagee: json['sharedVideo'] == null
            ? null
            : FeedVideo.fromJson(json['sharedVideo'] as Map<String, dynamic>),
        createdAt: DateTime.parse(json['createdAt'] as String),
      );

  /// L'expéditeur n'est demandé que par son identifiant : dans une conversation à deux,
  /// l'autre personne est déjà connue, et son profil ne voyage pas avec chaque message.
  ///
  /// Exige [AppUser.fragment] et [FeedVideo.fragment], pour la vidéo partagée.
  static const String fragment = '''
fragment ChatMessageCard on Message {
  id
  conversationId
  sender { id }
  kind
  content
  mediaUrl
  sharedVideo { ...VideoCard }
  createdAt
}
''';
}

/// Une conversation à deux.
class Conversation {
  const Conversation({
    required this.id,
    required this.autre,
    this.dernier,
    this.nonLus = 0,
    this.sourdine = false,
    this.dernierMessageLe,
  });

  final String id;
  final AppUser autre;
  final ChatMessage? dernier;
  final int nonLus;
  final bool sourdine;
  final DateTime? dernierMessageLe;

  Conversation copyWith({
    ChatMessage? dernier,
    int? nonLus,
    bool? sourdine,
    DateTime? dernierMessageLe,
  }) =>
      Conversation(
        id: id,
        autre: autre,
        dernier: dernier ?? this.dernier,
        nonLus: nonLus ?? this.nonLus,
        sourdine: sourdine ?? this.sourdine,
        dernierMessageLe: dernierMessageLe ?? this.dernierMessageLe,
      );

  factory Conversation.fromJson(Map<String, dynamic> json) {
    final quand = json['lastMessageAt'] as String?;
    return Conversation(
      id: json['id'] as String,
      autre: AppUser.fromJson(json['otherUser'] as Map<String, dynamic>),
      dernier: json['lastMessage'] == null
          ? null
          : ChatMessage.fromJson(json['lastMessage'] as Map<String, dynamic>),
      nonLus: (json['unreadCount'] as num?)?.toInt() ?? 0,
      sourdine: json['muted'] as bool? ?? false,
      dernierMessageLe: quand == null ? null : DateTime.parse(quand),
    );
  }

  /// Exige [AppUser.fragment] et [ChatMessage.fragment].
  static const String fragment = '''
fragment ConversationCard on Conversation {
  id
  otherUser { ...UserBase }
  lastMessage { ...ChatMessageCard }
  unreadCount
  muted
  lastMessageAt
}
''';
}

/// Longueur maximale d'un message, comme côté serveur.
const int messageMax = 2000;
