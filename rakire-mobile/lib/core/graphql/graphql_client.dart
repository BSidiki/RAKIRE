import 'package:graphql_flutter/graphql_flutter.dart';

import '../config/app_config.dart';
import 'session_manager.dart';

/// Construit les clients GraphQL de l'application.
///
/// Il y en a **deux**, et la distinction n'est pas cosmétique :
///
/// - [publicClient] ne pose aucun en-tête. Il sert les opérations d'authentification, dont
///   le renouvellement des jetons. L'y faire passer évite une récursion : renouveler le
///   jeton ne doit pas demander un jeton valide.
/// - [authenticatedClient] ajoute l'en-tête `Authorization` et ouvre le WebSocket.
class GraphQlFactory {
  const GraphQlFactory._();

  /// Client sans authentification, pour les mutations publiques.
  static GraphQLClient publicClient() {
    return GraphQLClient(
      link: HttpLink(AppConfig.graphqlUrl),
      cache: GraphQLCache(),
      defaultPolicies: _politiques,
    );
  }

  /// Client authentifié : requêtes en HTTP, abonnements en WebSocket.
  ///
  /// Rend aussi de quoi **fermer la socket**. Elle s'identifie une seule fois, à son
  /// ouverture (`connection_init`) : si elle survivait à une déconnexion, la personne
  /// suivante sur le même téléphone recevrait les notifications de la précédente. Le
  /// client est donc recréé à chaque changement d'identité, et l'ancienne socket fermée.
  static ({GraphQLClient client, Future<void> Function() fermer}) authenticatedClient(
      SessionManager session) {
    Future<String?> entete() async {
      final jeton = await session.jetonPourRequete();
      return jeton == null ? null : 'Bearer $jeton';
    }

    final http = AuthLink(getToken: entete).concat(HttpLink(AppConfig.graphqlUrl));

    // Un WebSocket ne porte pas d'en-tête : le jeton voyage dans `connection_init`, sous
    // la forme exacte attendue par le serveur. Le protocole est imposé — la valeur par
    // défaut de la bibliothèque est l'ancien `graphql-ws`, que Spring for GraphQL ne parle
    // pas, et les abonnements resteraient muets sans rien signaler.
    final websocket = WebSocketLink(
      AppConfig.graphqlWsUrl,
      subProtocol: GraphQLProtocol.graphqlTransportWs,
      config: SocketClientConfig(
        autoReconnect: true,
        delayBetweenReconnectionAttempts: const Duration(seconds: 5),
        initialPayload: () async {
          final jeton = await entete();
          return jeton == null ? <String, dynamic>{} : {'Authorization': jeton};
        },
      ),
    );

    final client = GraphQLClient(
      link: Link.split((requete) => requete.isSubscription, websocket, http),
      cache: GraphQLCache(),
      defaultPolicies: _politiques,
    );
    return (client: client, fermer: websocket.dispose);
  }

  /// Le réseau d'abord, le cache en secours.
  ///
  /// Choix dicté par le terrain : sur une connexion lente ou coupée, mieux vaut afficher
  /// la dernière version connue que la roue qui tourne. Les données affichées peuvent donc
  /// être un peu anciennes, ce qui est le bon compromis pour un fil de vidéos.
  static final DefaultPolicies _politiques = DefaultPolicies(
    query: Policies(fetch: FetchPolicy.cacheAndNetwork),
    watchQuery: Policies(fetch: FetchPolicy.cacheAndNetwork),
    mutate: Policies(fetch: FetchPolicy.networkOnly),
  );
}
