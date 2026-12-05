import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../domain/app_notification.dart';

/// La boîte de notifications, et leur arrivée en temps réel.
class NotificationsApi {
  NotificationsApi(this._client);

  final GraphQLClient _client;

  static final String _page = '''
${AppUser.fragment}
${AppNotification.fragment}
query Notifications(\$first: Int!, \$after: String) {
  notifications(first: \$first, after: \$after) {
    items { ...NotificationCard }
    nextCursor
    hasMore
  }
}
''';

  static const String _toutLire = 'mutation { markAllNotificationsRead }';

  static final String _arrivee = '''
${AppUser.fragment}
${AppNotification.fragment}
subscription { notificationReceived { ...NotificationCard } }
''';

  Future<NotificationPage> page({String? apres, int taille = 20}) async {
    final resultat = await _client.query(QueryOptions(
      document: gql(_page),
      variables: {'first': taille, if (apres != null) 'after': apres},
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(resultat);
    return NotificationPage.fromJson(
        resultat.data!['notifications'] as Map<String, dynamic>);
  }

  /// @return le nombre de notifications marquées lues.
  Future<int> toutMarquerLu() async {
    final resultat =
        await _client.mutate(MutationOptions(document: gql(_toutLire)));
    _verifier(resultat);
    return (resultat.data!['markAllNotificationsRead'] as num).toInt();
  }

  /// Les notifications à mesure qu'elles arrivent, par WebSocket.
  ///
  /// Le jeton voyage dans `connection_init` et le serveur déduit le destinataire de ce jeton,
  /// jamais d'un argument : personne ne peut s'abonner aux notifications d'un autre.
  Stream<AppNotification> arrivees() {
    return _client
        .subscribe(SubscriptionOptions(document: gql(_arrivee)))
        .where((resultat) => resultat.data?['notificationReceived'] != null)
        .map((resultat) {
      _verifier(resultat);
      return AppNotification.fromJson(
          resultat.data!['notificationReceived'] as Map<String, dynamic>);
    });
  }

  void _verifier(QueryResult resultat) {
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
  }
}
