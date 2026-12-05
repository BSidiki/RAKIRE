import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../feed/domain/video.dart';
import '../../../core/domain/page.dart';
import '../../upload/domain/upload_ticket.dart';
import '../domain/event.dart';

/// Les événements : liste d'une ville, fiche, mes événements, création et publication.
class EventsApi {
  EventsApi(this._client);

  final GraphQLClient _client;

  static final String _fragments = '${AppUser.fragment}\n${Evenement.fragment}';

  static final String _aVenir = '''
$_fragments
query Events(\$cityId: ID!, \$first: Int!, \$after: String) {
  events(cityId: \$cityId, first: \$first, after: \$after) {
    items { ...EventCard } nextCursor hasMore
  }
}
''';

  static final String _mesEvenements = '''
$_fragments
query MyEvents(\$first: Int!, \$after: String) {
  myEvents(first: \$first, after: \$after) { items { ...EventCard } nextCursor hasMore }
}
''';

  /// La fiche, avec les vidéos de promotion — seulement ici : la liste n'en a pas besoin.
  static final String _fiche = '''
$_fragments
${FeedVideo.fragment}
query Event(\$id: ID!) {
  event(id: \$id) { ...EventCard videos(first: 12) { items { ...VideoCard } } }
}
''';

  static final String _creer = '''
$_fragments
mutation CreateEvent(\$input: CreateEventInput!) { createEvent(input: \$input) { ...EventCard } }
''';

  static final String _publier = '''
$_fragments
mutation Publish(\$id: ID!) { publishEvent(id: \$id) { ...EventCard } }
''';

  static final String _annuler = '''
$_fragments
mutation Cancel(\$id: ID!) { cancelEvent(id: \$id) { ...EventCard } }
''';

  static const String _lienAffiche = r'''
mutation Cover($contentType: String!, $sizeBytes: Long) {
  requestEventCoverUpload(contentType: $contentType, sizeBytes: $sizeBytes) {
    uploadUrl objectKey expiresAt maxSizeBytes
  }
}
''';

  Future<Page<Evenement>> aVenir(String villeId, {String? apres, int taille = 20}) async {
    final d = await _lire(
        _aVenir, {'cityId': villeId, 'first': taille, if (apres != null) 'after': apres});
    return _page(d['events'] as Map<String, dynamic>);
  }

  Future<Page<Evenement>> mesEvenements({String? apres, int taille = 20}) async {
    final d = await _lire(_mesEvenements, {'first': taille, if (apres != null) 'after': apres});
    return _page(d['myEvents'] as Map<String, dynamic>);
  }

  /// `null` si l'événement n'existe pas — ou est le brouillon de quelqu'un d'autre.
  Future<Evenement?> fiche(String id) async {
    final d = await _lire(_fiche, {'id': id});
    final e = d['event'];
    return e == null ? null : Evenement.fromJson(e as Map<String, dynamic>);
  }

  Future<Evenement> creer({
    required String titre,
    String? description,
    required String lieu,
    required String villeId,
    required DateTime debut,
    DateTime? fin,
    String? cleAffiche,
    required List<TarifSaisi> tarifs,
  }) =>
      _ecrire(_creer, 'createEvent', {
        'input': {
          'title': titre.trim(),
          if (description != null && description.trim().isNotEmpty)
            'description': description.trim(),
          'venue': lieu.trim(),
          'cityId': villeId,
          'startsAt': debut.toUtc().toIso8601String(),
          if (fin != null) 'endsAt': fin.toUtc().toIso8601String(),
          if (cleAffiche != null) 'coverKey': cleAffiche,
          'ticketTypes': [for (final t in tarifs) t.toJson()],
        },
      });

  Future<Evenement> publier(String id) => _ecrire(_publier, 'publishEvent', {'id': id});

  Future<Evenement> annuler(String id) => _ecrire(_annuler, 'cancelEvent', {'id': id});

  Future<UploadTicket> lienAffiche({required String contentType, required int taille}) async {
    final r = await _client.mutate(MutationOptions(
      document: gql(_lienAffiche),
      variables: {'contentType': contentType, 'sizeBytes': taille},
    ));
    _verifier(r);
    return UploadTicket.fromJson(r.data!['requestEventCoverUpload'] as Map<String, dynamic>);
  }

  Page<Evenement> _page(Map<String, dynamic> json) => Page(
        items: (json['items'] as List)
            .map((e) => Evenement.fromJson(e as Map<String, dynamic>))
            .toList(),
        nextCursor: json['nextCursor'] as String?,
        hasMore: json['hasMore'] as bool? ?? false,
      );

  Future<Map<String, dynamic>> _lire(String document, Map<String, dynamic> variables) async {
    final r = await _client.query(QueryOptions(
      document: gql(document),
      variables: variables,
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(r);
    return r.data!;
  }

  Future<Evenement> _ecrire(String document, String champ, Map<String, dynamic> variables) async {
    final r = await _client.mutate(
        MutationOptions(document: gql(document), variables: variables));
    _verifier(r);
    return Evenement.fromJson(r.data![champ] as Map<String, dynamic>);
  }

  void _verifier(QueryResult r) {
    if (r.hasException) throw ApiError.depuis(r.exception!);
  }
}
