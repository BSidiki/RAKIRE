import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:graphql_flutter/graphql_flutter.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/providers.dart';
import 'package:rakire/features/search/application/search_controller.dart';
import 'package:rakire/features/search/data/search_api.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/features/sounds/data/sounds_api.dart';
import 'package:rakire/features/sounds/domain/sound.dart';
import 'package:rakire/features/upload/domain/hashtags.dart';

/// Répond à la main : chaque requête attend qu'on la libère, pour simuler un réseau lent.
class _ApiFactice extends SearchApi {
  _ApiFactice()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  final requetes = <String>[];
  final attentes = <String, Completer<UserPage>>{};

  @override
  Future<UserPage> comptes(String requete, {String? apres, int taille = 20}) {
    requetes.add(requete);
    return (attentes[requete] = Completer<UserPage>()).future;
  }

  void repondre(String requete, List<String> pseudos) => attentes[requete]!.complete(
        UserPage(items: [
          for (final p in pseudos) AppUser(id: p, username: p, displayName: p),
        ]),
      );
}

class _SonsFactices extends SoundsApi {
  _SonsFactices()
      : super(GraphQLClient(
            link: HttpLink('http://localhost/graphql'), cache: GraphQLCache()));

  ApiError? echec;

  @override
  Future<SoundPage> rechercher(String requete, {String? apres, int taille = 20}) async {
    if (echec != null) throw echec!;
    return SoundPage(items: [
      Sound(id: 's-$requete', title: 'Son de $requete', audioUrl: 'http://x/son.m4a'),
    ]);
  }
}

void main() {
  late _ApiFactice api;
  late _SonsFactices sons;
  late ProviderContainer conteneur;

  setUp(() {
    api = _ApiFactice();
    sons = _SonsFactices();
    conteneur = ProviderContainer(overrides: [
      searchApiProvider.overrideWithValue(api),
      soundsApiProvider.overrideWithValue(sons),
      delaiDeRechercheProvider.overrideWithValue(const Duration(milliseconds: 20)),
    ]);
    conteneur.listen(rechercheProvider, (_, _) {});
  });
  tearDown(() => conteneur.dispose());

  RechercheController controleur() => conteneur.read(rechercheProvider.notifier);
  SearchState etat() => conteneur.read(rechercheProvider);
  Future<void> attendre() => Future<void>.delayed(const Duration(milliseconds: 40));

  test('une frappe rapide ne part qu’une fois, avec le dernier texte', () async {
    controleur()
      ..saisir('aw')
      ..saisir('awa');
    await attendre();
    expect(api.requetes, ['awa']);
  });

  test('moins de deux lettres, ou un mot-dièse : aucune requête', () async {
    controleur().saisir('a');
    await attendre();
    controleur().saisir('#ouaga');
    await attendre();
    expect(api.requetes, isEmpty);
    expect(etat().estMotDiese, isTrue);
  });

  test('une réponse arrivée après une nouvelle frappe est ignorée', () async {
    controleur().saisir('aw');
    await attendre();
    controleur().saisir('awa');
    await attendre();

    api.repondre('awa', ['awa.s']);
    await Future<void>.delayed(Duration.zero);
    api.repondre('aw', ['awoudou']); // en retard : ne doit rien écraser
    await Future<void>.delayed(Duration.zero);

    expect(etat().comptes.map((u) => u.username), ['awa.s']);
    expect(etat().cherche, isTrue);
  });

  test('avant la réponse, la liste vide n’est pas « aucun résultat »', () async {
    controleur().saisir('kouka');
    await attendre();
    expect(etat().cherche, isFalse);
    api.repondre('kouka', []);
    await Future<void>.delayed(Duration.zero);
    expect(etat().cherche, isTrue);
    expect(etat().comptes, isEmpty);
  });

  test('comptes et sons arrivent ensemble', () async {
    controleur().saisir('awa');
    await attendre();
    api.repondre('awa', ['awa.s']);
    await Future<void>.delayed(Duration.zero);
    expect(etat().comptes.single.username, 'awa.s');
    expect(etat().sons.single.id, 's-awa');
  });

  test('si les sons échouent, l’écran le dit au lieu de rester en attente', () async {
    sons.echec = ApiError('SERVICE_UNAVAILABLE');
    controleur().saisir('awa');
    await attendre();
    api.repondre('awa', ['awa.s']);
    await Future<void>.delayed(const Duration(milliseconds: 10));
    expect(etat().erreur, isNotNull);
  });

  group('Hashtags.depuisSaisie', () {
    test('retire le croisillon et met en minuscules', () {
      expect(Hashtags.depuisSaisie('#Ouaga'), 'ouaga');
      expect(Hashtags.depuisSaisie('  danse '), 'danse');
      expect(Hashtags.depuisSaisie('##côtedivoire'), 'côtedivoire');
    });
    test('refuse ce qui n’est pas un mot-dièse', () {
      expect(Hashtags.depuisSaisie('#a'), isNull);
      expect(Hashtags.depuisSaisie('deux mots'), isNull);
      expect(Hashtags.depuisSaisie('#'), isNull);
    });
  });
}
