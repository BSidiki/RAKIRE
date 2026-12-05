import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../feed/domain/video.dart';
import '../domain/upload_ticket.dart';

/// Les opérations de publication d'une vidéo.
class UploadApi {
  UploadApi(this._client);

  final GraphQLClient _client;

  static const String _demanderUnLien = '''
mutation RequestVideoUpload(\$contentType: String!, \$sizeBytes: Long!) {
  requestVideoUpload(contentType: \$contentType, sizeBytes: \$sizeBytes) {
    uploadUrl
    objectKey
    expiresAt
    maxSizeBytes
  }
}
''';

  static final String _creer = '''
${AppUser.fragment}
${FeedVideo.fragment}
mutation CreateVideo(\$input: CreateVideoInput!) {
  createVideo(input: \$input) { ...VideoCard status }
}
''';

  static final String _suivreLeStatut = '''
${AppUser.fragment}
${FeedVideo.fragment}
subscription VideoStatus(\$videoId: ID!) {
  videoStatusChanged(videoId: \$videoId) { ...VideoCard status rejectionReason }
}
''';

  /// Demande une URL signée pour un fichier de ce type et de cette taille exacte.
  Future<UploadTicket> demanderUnLien({
    required String contentType,
    required int sizeBytes,
  }) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_demanderUnLien),
      variables: {'contentType': contentType, 'sizeBytes': sizeBytes},
    ));
    _verifier(resultat);
    return UploadTicket.fromJson(
        resultat.data!['requestVideoUpload'] as Map<String, dynamic>);
  }

  /// Crée la vidéo une fois le fichier déposé.
  ///
  /// Elle naît en `PROCESSING` : le transcodage et la modération viennent après, et c'est
  /// l'abonnement qui dira quand elle est publiée.
  Future<PublishedVideo> creer({
    required String objectKey,
    String? caption,
    String visibility = 'PUBLIC',
    List<String> hashtags = const [],
  }) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_creer),
      variables: {
        'input': {
          'objectKey': objectKey,
          if (caption != null && caption.isNotEmpty) 'caption': caption,
          'visibility': visibility,
          if (hashtags.isNotEmpty) 'hashtags': hashtags,
        }
      },
    ));
    _verifier(resultat);
    return PublishedVideo.fromJson(
        resultat.data!['createVideo'] as Map<String, dynamic>);
  }

  /// Suit le traitement d'une vidéo jusqu'à sa publication.
  ///
  /// Premier usage réel du WebSocket : le jeton y voyage dans `connection_init`, le
  /// transport HTTP ne servant qu'aux requêtes et aux mutations.
  Stream<PublishedVideo> suivreLeStatut(String videoId) {
    return _client
        .subscribe(SubscriptionOptions(
          document: gql(_suivreLeStatut),
          variables: {'videoId': videoId},
        ))
        .map((resultat) {
      _verifier(resultat);
      return PublishedVideo.fromJson(
          resultat.data!['videoStatusChanged'] as Map<String, dynamic>);
    });
  }

  void _verifier(QueryResult resultat) {
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
  }
}

/// Une vidéo et l'étape où en est son traitement.
class PublishedVideo {
  const PublishedVideo({required this.video, required this.status, this.motifDeRefus});

  final FeedVideo video;

  /// `UPLOADING`, `PROCESSING`, `PUBLISHED`, `REJECTED` ou `REMOVED`.
  final String status;

  /// Code `VideoRejectionReason`, pour une vidéo refusée par le traitement.
  final String? motifDeRefus;

  bool get estPubliee => status == 'PUBLISHED';
  bool get estRefusee => status == 'REJECTED' || status == 'REMOVED';
  bool get estEnCours => status == 'PROCESSING' || status == 'UPLOADING';

  factory PublishedVideo.fromJson(Map<String, dynamic> json) => PublishedVideo(
        video: FeedVideo.fromJson(json),
        status: json['status'] as String? ?? 'PROCESSING',
        motifDeRefus: json['rejectionReason'] as String?,
      );
}
