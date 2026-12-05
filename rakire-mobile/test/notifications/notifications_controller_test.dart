import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/auth/application/auth_controller.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/features/notifications/application/notifications_controller.dart';
import 'package:rakire/features/notifications/data/notifications_api.dart';
import 'package:rakire/features/notifications/domain/app_notification.dart';

AppNotification _notif(String id, {bool lue = false}) => AppNotification(
      id: id,
      type: 'NEW_FOLLOWER',
      text: 'Awa s’est abonnée à vous',
      read: lue,
      createdAt: DateTime(2026, 9, 25),
    );

class _ApiFactice extends NotificationsApi {
  _ApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final flux = StreamController<AppNotification>();
  int pagesLues = 0;
  int marquages = 0;
  ApiError? echecDuMarquage;

  @override
  Stream<AppNotification> arrivees() => flux.stream;

  @override
  Future<NotificationPage> page({String? apres, int taille = 20}) async {
    pagesLues++;
    return NotificationPage(items: [_notif('ancienne')], nextCursor: null, hasMore: false);
  }

  @override
  Future<int> toutMarquerLu() async {
    marquages++;
    if (echecDuMarquage != null) throw echecDuMarquage!;
    return 3;
  }
}

/// Un compte connecté avec trois notifications non lues.
class _AuthFactice extends AuthController {
  @override
  Future<Me?> build() async => const Me(
        user: AppUser(id: 'u1', username: 'sidiki', displayName: 'Sidiki'),
        phone: '+22670000000',
        language: 'fr',
        dataSaver: false,
        unreadNotificationCount: 3,
      );
}

void main() {
  late _ApiFactice api;
  late ProviderContainer conteneur;

  setUp(() async {
    api = _ApiFactice();
    conteneur = ProviderContainer(overrides: [
      notificationsApiProvider.overrideWithValue(api),
      authControllerProvider.overrideWith(_AuthFactice.new),
    ]);
    await conteneur.read(authControllerProvider.future);
  });
  tearDown(() => conteneur.dispose());

  NotificationsController controleur() {
    // autoDispose : on garde un abonnement, comme le fait la barre du bas.
    conteneur.listen(notificationsControllerProvider, (_, __) {});
    return conteneur.read(notificationsControllerProvider.notifier);
  }

  NotificationsState etat() => conteneur.read(notificationsControllerProvider);

  test('la pastille part du compteur du compte, sans charger la boite', () {
    controleur();
    expect(etat().nonLues, 3);
    expect(api.pagesLues, 0, reason: 'pas un octet tant que l’onglet n’est pas ouvert');
  });

  test('une notification en temps reel incremente la pastille', () async {
    controleur().ecouter();

    api.flux.add(_notif('n1'));
    await pumpEventQueue();

    expect(etat().nonLues, 4);
  });

  test('une meme notification recue deux fois ne compte qu une fois', () async {
    // Rejeu apres une reconnexion de la socket, par exemple.
    final c = controleur();
    await c.ouvrir();
    c.ecouter();

    api.flux.add(_notif('n1'));
    api.flux.add(_notif('n1'));
    await pumpEventQueue();

    expect(etat().items.where((n) => n.id == 'n1'), hasLength(1));
    expect(etat().nonLues, 1, reason: 'la pastille etait a zero apres l’ouverture');
  });

  test('ouvrir l onglet charge la boite et marque tout lu', () async {
    await controleur().ouvrir();

    expect(api.pagesLues, 1);
    expect(api.marquages, 1);
    expect(etat().nonLues, 0);
    expect(etat().items.single.read, isFalse,
        reason: 'le surlignage reste le temps de la consultation');
  });

  test('si le marquage echoue, la pastille reste', () async {
    api.echecDuMarquage = ApiError('SERVICE_UNAVAILABLE');

    await controleur().ouvrir();

    expect(etat().nonLues, 3);
  });

  test('une notification arrivant avant l ouverture est ajoutee au chargement', () async {
    final c = controleur();
    c.ecouter();
    api.flux.add(_notif('tot'));
    await pumpEventQueue();

    expect(etat().items, isEmpty, reason: 'la liste n’est pas encore chargee');
    expect(etat().nonLues, 4);
  });
}
