import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/page.dart';
import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../gifts/domain/gift.dart';
import '../domain/live.dart';

/// Les directs : liste, fiche, ouverture, chat, activité en temps réel.
class LiveApi {
  LiveApi(this._client);

  final GraphQLClient _client;

  static final String _fragments = '${AppUser.fragment}\n${Direct.fragment}';

  static final String _enDirect = '''
$_fragments
query LiveNow(\$first: Int!, \$after: String) {
  liveNow(first: \$first, after: \$after) { items { ...LiveCard } nextCursor hasMore }
}''';

  static final String _fiche = '''
$_fragments
query Live(\$id: ID!) { live(id: \$id) { ...LiveCard } }''';

  static final String _ouvrir = '''
$_fragments
mutation CreateLive(\$title: String) {
  createLive(title: \$title) { live { ...LiveCard } ingestUrl streamKey }
}''';

  static final String _terminer = '''
$_fragments
mutation EndLive(\$id: ID!) { endLive(id: \$id) { ...LiveCard } }''';

  static const String _ecrire = r'''
mutation Chat($liveId: ID!, $content: String!) { sendLiveMessage(liveId: $liveId, content: $content) { id } }''';

  static const String _bannir = r'''
mutation Ban($liveId: ID!, $userId: ID!) { banFromLive(liveId: $liveId, userId: $userId) }''';

  static final String _activite = '''
${AppUser.fragment}
subscription Activity(\$liveId: ID!) {
  liveActivity(liveId: \$liveId) {
    type viewerCount
    message { id content author { ...UserBase } }
    gift { id quantity sender { ...UserBase } gift { ${Cadeau.fields} } }
  }
}''';

  Future<Page<Direct>> enDirect({String? apres, int taille = 20}) async {
    final r = await _lire(_enDirect, {'first': taille, if (apres != null) 'after': apres});
    final page = r['liveNow'] as Map<String, dynamic>;
    return Page(
      items: (page['items'] as List).map((e) => Direct.fromJson(e as Map<String, dynamic>)).toList(),
      nextCursor: page['nextCursor'] as String?,
      hasMore: page['hasMore'] as bool? ?? false,
    );
  }

  Future<Direct?> fiche(String id) async {
    final r = await _lire(_fiche, {'id': id});
    final d = r['live'];
    return d == null ? null : Direct.fromJson(d as Map<String, dynamic>);
  }

  Future<OuvertureDeDirect> ouvrir(String? titre) async {
    final r = await _ecrireMutation(_ouvrir, {if (titre != null && titre.isNotEmpty) 'title': titre});
    final p = r['createLive'] as Map<String, dynamic>;
    return OuvertureDeDirect(
      direct: Direct.fromJson(p['live'] as Map<String, dynamic>),
      adresse: p['ingestUrl'] as String,
      cle: p['streamKey'] as String,
    );
  }

  Future<void> terminer(String id) => _ecrireMutation(_terminer, {'id': id});

  Future<void> ecrire(String liveId, String contenu) =>
      _ecrireMutation(_ecrire, {'liveId': liveId, 'content': contenu});

  Future<void> bannir(String liveId, String userId) =>
      _ecrireMutation(_bannir, {'liveId': liveId, 'userId': userId});

  /// Chat, cadeaux, spectateurs et fin du direct, à mesure qu'ils arrivent.
  Stream<ActiviteDeDirect> activite(String liveId) => _client
      .subscribe(SubscriptionOptions(document: gql(_activite), variables: {'liveId': liveId}))
      .where((r) => r.data?['liveActivity'] != null)
      .map((r) => lireActivite(r.data!['liveActivity'] as Map<String, dynamic>))
      .where((a) => a != null)
      .cast<ActiviteDeDirect>();

  /// Un événement, ou `null` pour un type que cette version ne connaît pas.
  static ActiviteDeDirect? lireActivite(Map<String, dynamic> json) {
    switch (json['type']) {
      case 'CHAT':
        final m = json['message'] as Map<String, dynamic>?;
        if (m == null) return null;
        return MessageDuChat(
          id: m['id'] as String,
          auteur: AppUser.fromJson(m['author'] as Map<String, dynamic>),
          contenu: m['content'] as String,
        );
      case 'GIFT':
        final g = json['gift'] as Map<String, dynamic>?;
        if (g == null) return null;
        return CadeauDuDirect(
          id: g['id'] as String,
          expediteur: AppUser.fromJson(g['sender'] as Map<String, dynamic>),
          cadeau: Cadeau.fromJson(g['gift'] as Map<String, dynamic>),
          quantite: (g['quantity'] as num?)?.toInt() ?? 1,
        );
      case 'VIEWERS':
        return Spectateurs((json['viewerCount'] as num?)?.toInt() ?? 0);
      case 'ENDED':
        return const FinDuDirect();
    }
    return null;
  }

  Future<Map<String, dynamic>> _lire(String document, Map<String, dynamic> variables) async {
    final r = await _client.query(QueryOptions(
      document: gql(document),
      variables: variables,
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    if (r.hasException) throw ApiError.depuis(r.exception!);
    return r.data!;
  }

  Future<Map<String, dynamic>> _ecrireMutation(String document, Map<String, dynamic> variables) async {
    final r = await _client.mutate(MutationOptions(document: gql(document), variables: variables));
    if (r.hasException) throw ApiError.depuis(r.exception!);
    return r.data!;
  }
}
