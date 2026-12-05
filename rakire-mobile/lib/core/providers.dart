import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:graphql_flutter/graphql_flutter.dart';

import '../features/auth/data/auth_api.dart';
import '../features/comments/data/comments_api.dart';
import '../features/auth/data/me_api.dart';
import '../features/feed/application/view_reporter.dart';
import '../features/events/data/events_api.dart';
import '../features/feed/data/feed_api.dart';
import '../features/notifications/data/notifications_api.dart';
import '../features/profile/data/profile_api.dart';
import '../features/messaging/data/messaging_api.dart';
import '../features/moderation/data/governance_api.dart';
import '../features/moderation/data/moderation_api.dart';
import '../features/moderation/data/report_api.dart';
import '../features/rakire/data/rakire_api.dart';
import '../features/rankings/data/rankings_api.dart';
import '../features/search/data/search_api.dart';
import '../features/sounds/data/sounds_api.dart';
import '../features/upload/data/file_uploader.dart';
import '../features/upload/data/upload_api.dart';
import '../features/upload/data/video_shrinker.dart';
import 'graphql/graphql_client.dart';
import 'graphql/session_manager.dart';
import 'graphql/token_store.dart';
import 'network/connection_watcher.dart';

/// Le câblage de l'application, en un seul endroit.
///
/// L'ordre des dépendances y est volontairement visible : le client authentifié a besoin de
/// la session, qui a besoin de `AuthApi`, qui utilise le client **public**. C'est ce qui
/// évite qu'un renouvellement de jeton réclame un jeton valide.

final tokenStoreProvider = Provider<TokenStore>((ref) => TokenStore());

/// Client sans en-tête, réservé aux opérations publiques d'authentification.
final publicClientProvider =
    Provider<GraphQLClient>((ref) => GraphQlFactory.publicClient());

final authApiProvider =
    Provider<AuthApi>((ref) => AuthApi(ref.watch(publicClientProvider)));

final sessionManagerProvider = Provider<SessionManager>((ref) {
  final api = ref.watch(authApiProvider);
  final session = SessionManager(
    store: ref.watch(tokenStoreProvider),
    renouveler: api.renouveler,
  );
  ref.onDispose(session.dispose);
  return session;
});

/// Client authentifié : requêtes HTTP avec en-tête, abonnements par WebSocket.
///
/// **Invalidé à chaque changement d'identité** (connexion, déconnexion) par
/// `AuthController` : la socket s'identifie une fois pour toutes à son ouverture, et doit
/// donc mourir avec la session qui l'a ouverte.
final graphQlClientProvider = Provider<GraphQLClient>((ref) {
  final construit =
      GraphQlFactory.authenticatedClient(ref.watch(sessionManagerProvider));
  ref.onDispose(construit.fermer);
  return construit.client;
});

final meApiProvider =
    Provider<MeApi>((ref) => MeApi(ref.watch(graphQlClientProvider)));

final feedApiProvider =
    Provider<FeedApi>((ref) => FeedApi(ref.watch(graphQlClientProvider)));

final commentsApiProvider =
    Provider<CommentsApi>((ref) => CommentsApi(ref.watch(graphQlClientProvider)));

final notificationsApiProvider = Provider<NotificationsApi>(
    (ref) => NotificationsApi(ref.watch(graphQlClientProvider)));

final profileApiProvider =
    Provider<ProfileApi>((ref) => ProfileApi(ref.watch(graphQlClientProvider)));

final rakireApiProvider =
    Provider<RakireApi>((ref) => RakireApi(ref.watch(graphQlClientProvider)));

final searchApiProvider =
    Provider<SearchApi>((ref) => SearchApi(ref.watch(graphQlClientProvider)));

final soundsApiProvider =
    Provider<SoundsApi>((ref) => SoundsApi(ref.watch(graphQlClientProvider)));

final rankingsApiProvider =
    Provider<RankingsApi>((ref) => RankingsApi(ref.watch(graphQlClientProvider)));

final eventsApiProvider =
    Provider<EventsApi>((ref) => EventsApi(ref.watch(graphQlClientProvider)));

final messagingApiProvider =
    Provider<MessagingApi>((ref) => MessagingApi(ref.watch(graphQlClientProvider)));

final moderationApiProvider =
    Provider<ModerationApi>((ref) => ModerationApi(ref.watch(graphQlClientProvider)));

final governanceApiProvider =
    Provider<GovernanceApi>((ref) => GovernanceApi(ref.watch(graphQlClientProvider)));

final reportApiProvider =
    Provider<ReportApi>((ref) => ReportApi(ref.watch(graphQlClientProvider)));

final uploadApiProvider =
    Provider<UploadApi>((ref) => UploadApi(ref.watch(graphQlClientProvider)));

/// Reencode une video trop lourde avant l'envoi.
final videoShrinkerProvider =
    Provider<VideoShrinker>((ref) => const PluginVideoShrinker());

/// Depose les fichiers sur le stockage, hors de l'API.
final fileUploaderProvider =
    Provider<FileUploader>((ref) => const FileUploader());

final viewReporterProvider = Provider<ViewReporter>((ref) {
  final reporter = ViewReporter(ref.watch(feedApiProvider));
  ref.onDispose(reporter.dispose);
  return reporter;
});

final connectionWatcherProvider =
    Provider<ConnectionWatcher>((ref) => ConnectionWatcher());

/// Type de connexion courant, suivi en continu.
///
/// Commence par l'état lu au démarrage, puis suit les changements : sans cette première
/// valeur, l'application ignorerait le réseau jusqu'au premier basculement Wi-Fi.
final connectionProvider = StreamProvider<ConnectionKind>((ref) async* {
  final watcher = ref.watch(connectionWatcherProvider);
  yield await watcher.actuelle();
  yield* watcher.changements;
});
