import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../feed/domain/video.dart';
import '../../upload/domain/upload_ticket.dart';
import '../domain/messaging.dart';

/// La messagerie : conversations, messages, envoi, lecture, sourdine, temps réel.
class MessagingApi {
  MessagingApi(this._client);

  final GraphQLClient _client;

  static final String _conversations = '''
${AppUser.fragment}
${FeedVideo.fragment}
${ChatMessage.fragment}
${Conversation.fragment}
query Conversations(\$first: Int!, \$after: String) {
  conversations(first: \$first, after: \$after) {
    items { ...ConversationCard } nextCursor hasMore
  }
}
''';

  static final String _messages = '''
${AppUser.fragment}
${FeedVideo.fragment}
${ChatMessage.fragment}
query Messages(\$id: ID!, \$first: Int!, \$after: String) {
  messages(conversationId: \$id, first: \$first, after: \$after) {
    items { ...ChatMessageCard } nextCursor hasMore
  }
}
''';

  static final String _envoyer = '''
${AppUser.fragment}
${FeedVideo.fragment}
${ChatMessage.fragment}
mutation Send(\$input: SendMessageInput!) { sendMessage(input: \$input) { ...ChatMessageCard } }
''';

  static const String _lienPhoto = r'''
mutation MediaUpload($contentType: String!, $sizeBytes: Long) {
  requestMessageMediaUpload(contentType: $contentType, sizeBytes: $sizeBytes) {
    uploadUrl objectKey expiresAt maxSizeBytes
  }
}
''';

  static const String _lire =
      r'mutation Read($id: ID!) { markConversationRead(conversationId: $id) }';

  static const String _sourdine = r'''
mutation Mute($id: ID!, $muted: Boolean!) { muteConversation(conversationId: $id, muted: $muted) }
''';

  static final String _arrivees = '''
${AppUser.fragment}
${FeedVideo.fragment}
${ChatMessage.fragment}
subscription { messageReceived { ...ChatMessageCard } }
''';

  Future<Page<Conversation>> conversations({String? apres, int taille = 20}) async {
    final d = await _requete(_conversations, {'first': taille, if (apres != null) 'after': apres});
    final page = d['conversations'] as Map<String, dynamic>;
    return Page(
      items: (page['items'] as List)
          .map((e) => Conversation.fromJson(e as Map<String, dynamic>))
          .toList(),
      nextCursor: page['nextCursor'] as String?,
      hasMore: page['hasMore'] as bool? ?? false,
    );
  }

  /// Les messages d'une conversation, **du plus récent au plus ancien**.
  Future<Page<ChatMessage>> messages(String conversationId,
      {String? apres, int taille = 30}) async {
    final d = await _requete(
        _messages, {'id': conversationId, 'first': taille, if (apres != null) 'after': apres});
    final page = d['messages'] as Map<String, dynamic>;
    return Page(
      items: (page['items'] as List)
          .map((e) => ChatMessage.fromJson(e as Map<String, dynamic>))
          .toList(),
      nextCursor: page['nextCursor'] as String?,
      hasMore: page['hasMore'] as bool? ?? false,
    );
  }

  /// Envoie un texte ; la conversation naît au premier message.
  Future<ChatMessage> envoyer(String destinataireId, String texte) =>
      _envoyerMessage({'recipientId': destinataireId, 'kind': 'TEXT', 'content': texte});

  /// Partage une vidéo publique ; le serveur refuse les autres.
  Future<ChatMessage> partagerVideo(String destinataireId, String videoId) => _envoyerMessage(
      {'recipientId': destinataireId, 'kind': 'VIDEO_SHARE', 'sharedVideoId': videoId});

  /// Envoie une photo déjà déposée sur le stockage, par sa clé.
  Future<ChatMessage> envoyerPhoto(String destinataireId, String mediaKey) =>
      _envoyerMessage({'recipientId': destinataireId, 'kind': 'IMAGE', 'mediaKey': mediaKey});

  /// Un lien signé pour déposer une photo, à la taille exacte du fichier.
  Future<UploadTicket> lienPourPhoto({required String contentType, required int taille}) async {
    final r = await _client.mutate(MutationOptions(
      document: gql(_lienPhoto),
      variables: {'contentType': contentType, 'sizeBytes': taille},
    ));
    _verifier(r);
    return UploadTicket.fromJson(
        r.data!['requestMessageMediaUpload'] as Map<String, dynamic>);
  }

  Future<ChatMessage> _envoyerMessage(Map<String, dynamic> input) async {
    final r = await _client.mutate(
        MutationOptions(document: gql(_envoyer), variables: {'input': input}));
    _verifier(r);
    return ChatMessage.fromJson(r.data!['sendMessage'] as Map<String, dynamic>);
  }

  Future<void> marquerLue(String conversationId) async {
    final r = await _client.mutate(
        MutationOptions(document: gql(_lire), variables: {'id': conversationId}));
    _verifier(r);
  }

  Future<void> sourdine(String conversationId, bool active) async {
    final r = await _client.mutate(MutationOptions(
        document: gql(_sourdine), variables: {'id': conversationId, 'muted': active}));
    _verifier(r);
  }

  /// Les messages reçus, par WebSocket. Le destinataire est déduit du jeton par le
  /// serveur, jamais d'un argument : personne ne peut écouter les messages d'un autre.
  Stream<ChatMessage> arrivees() {
    return _client
        .subscribe(SubscriptionOptions(document: gql(_arrivees)))
        .where((r) => r.data?['messageReceived'] != null)
        .map((r) {
      _verifier(r);
      return ChatMessage.fromJson(r.data!['messageReceived'] as Map<String, dynamic>);
    });
  }

  Future<Map<String, dynamic>> _requete(String document, Map<String, dynamic> variables) async {
    final r = await _client.query(QueryOptions(
      document: gql(document),
      variables: variables,
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(r);
    return r.data!;
  }

  void _verifier(QueryResult r) {
    if (r.hasException) throw ApiError.depuis(r.exception!);
  }
}
