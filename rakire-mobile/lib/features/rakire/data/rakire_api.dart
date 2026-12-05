import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../feed/domain/video.dart';
import '../domain/duel.dart';

/// Les duels rakiré : alliances, invitations, vote, scores en direct.
class RakireApi {
  RakireApi(this._client);

  final GraphQLClient _client;

  static final String _fragments =
      '${AppUser.fragment}\n${FeedVideo.fragment}\n${Alliance.fragment}\n${Duel.fragment}';

  static final String _alliances = '''
${Alliance.fragment}
query Alliances { rakireAlliances { ...AllianceCard } }
''';

  static final String _invitations = '''
$_fragments
query Invitations { myDuelInvitations { ...DuelCard } }
''';

  static final String _enCours = '''
$_fragments
query ActiveDuels(\$first: Int!, \$after: String) {
  activeDuels(first: \$first, after: \$after) { items { ...DuelCard } nextCursor hasMore }
}
''';

  static final String _duel = '''
$_fragments
query Duel(\$id: ID!) { rakireDuel(id: \$id) { ...DuelCard } }
''';

  static final String _defier = '''
$_fragments
mutation Challenge(\$opponentId: ID!, \$allianceId: ID!, \$videoId: ID!) {
  challengeRakire(opponentId: \$opponentId, allianceId: \$allianceId, challengeVideoId: \$videoId) {
    ...DuelCard
  }
}
''';

  static final String _accepter = '''
$_fragments
mutation Accept(\$duelId: ID!, \$videoId: ID!) {
  acceptRakire(duelId: \$duelId, responseVideoId: \$videoId) { ...DuelCard }
}
''';

  static final String _refuser = '''
$_fragments
mutation Decline(\$duelId: ID!) { declineRakire(duelId: \$duelId) { ...DuelCard } }
''';

  static final String _voter = '''
$_fragments
mutation Vote(\$duelId: ID!, \$forUserId: ID!) {
  voteRakire(duelId: \$duelId, forUserId: \$forUserId) { ...DuelCard }
}
''';

  /// Seulement les scores : la diffusion est commune à tous les spectateurs, et ne
  /// transporte donc rien qui dépende de qui regarde.
  static const String _scores = '''
subscription Scores(\$duelId: ID!) {
  duelScoreUpdated(duelId: \$duelId) {
    id status votingEndsAt challengerVotes opponentVotes winner { id }
  }
}
''';

  static final String _mesVideos = '''
${AppUser.fragment}
${FeedVideo.fragment}
query MesVideos(\$username: String!, \$first: Int!) {
  user(username: \$username) {
    id
    videos(first: \$first) { items { ...VideoCard visibility status } }
  }
}
''';

  Future<List<Alliance>> alliances() async {
    final r = await _lire(_alliances, const {});
    return (r['rakireAlliances'] as List)
        .map((e) => Alliance.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<List<Duel>> invitations() async {
    final r = await _lire(_invitations, const {});
    return (r['myDuelInvitations'] as List)
        .map((e) => Duel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<DuelPage> enCours({String? apres, int taille = 20}) async {
    final r = await _lire(
        _enCours, {'first': taille, if (apres != null) 'after': apres});
    return DuelPage.fromJson(r['activeDuels'] as Map<String, dynamic>);
  }

  /// `null` si le duel n'existe pas, ou plus pour moi.
  Future<Duel?> duel(String id) async {
    final r = await _lire(_duel, {'id': id});
    final d = r['rakireDuel'];
    return d == null ? null : Duel.fromJson(d as Map<String, dynamic>);
  }

  Future<Duel> defier({
    required String adversaireId,
    required String allianceId,
    required String videoId,
  }) =>
      _ecrire(_defier, 'challengeRakire',
          {'opponentId': adversaireId, 'allianceId': allianceId, 'videoId': videoId});

  Future<Duel> accepter(String duelId, String videoId) =>
      _ecrire(_accepter, 'acceptRakire', {'duelId': duelId, 'videoId': videoId});

  Future<Duel> refuser(String duelId) =>
      _ecrire(_refuser, 'declineRakire', {'duelId': duelId});

  Future<Duel> voter(String duelId, String pourQui) =>
      _ecrire(_voter, 'voteRakire', {'duelId': duelId, 'forUserId': pourQui});

  /// Les scores d'un duel à mesure que les votes arrivent.
  Stream<Map<String, dynamic>> scores(String duelId) {
    return _client
        .subscribe(SubscriptionOptions(
            document: gql(_scores), variables: {'duelId': duelId}))
        .where((r) => r.data?['duelScoreUpdated'] != null)
        .map((r) {
      _verifier(r);
      return r.data!['duelScoreUpdated'] as Map<String, dynamic>;
    });
  }

  /// Mes vidéos récentes, avec leur visibilité : seules les publiques entrent en duel.
  Future<List<MaVideo>> mesVideos(String username, {int taille = 30}) async {
    final r = await _lire(_mesVideos, {'username': username, 'first': taille});
    final user = r['user'] as Map<String, dynamic>?;
    if (user == null) return const [];
    return ((user['videos'] as Map<String, dynamic>)['items'] as List)
        .map((e) => MaVideo.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<Map<String, dynamic>> _lire(String document, Map<String, dynamic> variables) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(document),
      variables: variables,
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    return resultat.data!;
  }

  Future<Duel> _ecrire(String document, String champ, Map<String, dynamic> variables) async {
    final resultat = await _client.mutate(
        MutationOptions(document: gql(document), variables: variables));
    _verifier(resultat);
    return Duel.fromJson(resultat.data![champ] as Map<String, dynamic>);
  }

  void _verifier(QueryResult resultat) {
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
  }
}
