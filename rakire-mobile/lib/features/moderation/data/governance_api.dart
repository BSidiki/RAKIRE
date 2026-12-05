import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/config/app_config.dart';
import '../../../core/errors/api_error.dart';

/// Une alliance vue par le comité : active ou non, avec ses sources.
class AllianceDuCatalogue {
  const AllianceDuCatalogue({
    required this.id,
    required this.groupeA,
    required this.groupeB,
    required this.typeA,
    required this.typeB,
    required this.active,
    this.description,
    this.sources,
    this.sujetsInterdits,
    this.valideeLe,
  });

  final String id;
  final String groupeA;
  final String groupeB;

  /// `ETHNIE`, `PATRONYME`, `LOCALITE` : la parenté à plaisanterie ne lie pas que des
  /// ethnies.
  final String typeA;
  final String typeB;
  final bool active;
  final String? description;
  final String? sources;
  final String? sujetsInterdits;
  final DateTime? valideeLe;

  String get titre => '$groupeA – $groupeB';

  factory AllianceDuCatalogue.fromJson(Map<String, dynamic> json) {
    final a = json['groupA'] as Map<String, dynamic>;
    final b = json['groupB'] as Map<String, dynamic>;
    final v = json['validatedAt'] as String?;
    return AllianceDuCatalogue(
      id: json['id'] as String,
      groupeA: a['name'] as String,
      groupeB: b['name'] as String,
      typeA: a['type'] as String? ?? 'ETHNIE',
      typeB: b['type'] as String? ?? 'ETHNIE',
      active: json['active'] as bool? ?? false,
      description: json['description'] as String?,
      sources: json['sources'] as String?,
      sujetsInterdits: json['forbiddenTopics'] as String?,
      valideeLe: v == null ? null : DateTime.parse(v),
    );
  }

  static const String fragment = '''
fragment CatalogueAlliance on RakireAlliance {
  id
  groupA { name type }
  groupB { name type }
  active
  description
  sources
  forbiddenTopics
  validatedAt
}
''';
}

/// Une décision du journal d'une alliance.
class DecisionDAlliance {
  const DecisionDAlliance(
      {required this.action, required this.quand, this.moderateur, this.motif});

  /// `CREATED`, `ACTIVATED`, `SUSPENDED`, `UPDATED`.
  final String action;
  final DateTime quand;
  final String? moderateur;
  final String? motif;

  factory DecisionDAlliance.fromJson(Map<String, dynamic> json) => DecisionDAlliance(
        action: json['action'] as String,
        quand: DateTime.parse(json['createdAt'] as String),
        moderateur: (json['moderator'] as Map<String, dynamic>?)?['username'] as String?,
        motif: json['reason'] as String?,
      );
}

/// Une proposition de la communauté, qui attend l'examen du comité.
class Proposition {
  const Proposition({
    required this.id,
    required this.groupeA,
    required this.groupeB,
    required this.creee,
    this.description,
    this.sources,
  });

  final String id;
  final String groupeA;
  final String groupeB;
  final String? description;
  final String? sources;
  final DateTime creee;

  factory Proposition.fromJson(Map<String, dynamic> json) => Proposition(
        id: json['id'] as String,
        groupeA: json['groupAName'] as String,
        groupeB: json['groupBName'] as String,
        description: json['description'] as String?,
        sources: json['sources'] as String?,
        creee: DateTime.parse(json['createdAt'] as String),
      );
}

/// La gouvernance du catalogue des alliances. Tout y est réservé aux modérateurs.
///
/// Le catalogue est une donnée culturelle, tenue par le comité : **aucune liste n'est
/// écrite dans le code** (R31). Cette API ne fait que transmettre ce que le comité saisit.
class GovernanceApi {
  GovernanceApi(this._client);

  final GraphQLClient _client;

  static final String _catalogue = '''
${AllianceDuCatalogue.fragment}
query Catalogue { allianceCatalog { ...CatalogueAlliance } }
''';

  static const String _journal = r'''
query History($id: ID!) {
  allianceHistory(allianceId: $id) { action reason createdAt moderator { username } }
}
''';

  static const String _propositions = r'''
query Suggestions {
  allianceSuggestions(first: 50) { id groupAName groupBName description sources createdAt }
}
''';

  static final String _creer = '''
${AllianceDuCatalogue.fragment}
mutation Create(\$a: String!, \$ta: RakireGroupType!, \$b: String!, \$tb: RakireGroupType!,
                \$pays: String, \$description: String, \$sources: String!,
                \$interdits: String) {
  createRakireAlliance(groupAName: \$a, groupAType: \$ta, groupBName: \$b, groupBType: \$tb,
                       countryCode: \$pays, description: \$description, sources: \$sources,
                       forbiddenTopics: \$interdits) { ...CatalogueAlliance }
}
''';

  static final String _activer = '''
${AllianceDuCatalogue.fragment}
mutation Activate(\$id: ID!, \$note: String) {
  activateRakireAlliance(id: \$id, note: \$note) { ...CatalogueAlliance }
}
''';

  static final String _suspendre = '''
${AllianceDuCatalogue.fragment}
mutation Suspend(\$id: ID!, \$reason: String!) {
  suspendRakireAlliance(id: \$id, reason: \$reason) { ...CatalogueAlliance }
}
''';

  static const String _statuer = r'''
mutation Review($id: ID!, $accept: Boolean!, $note: String) {
  reviewAllianceSuggestion(id: $id, accept: $accept, note: $note) { id status }
}
''';

  Future<List<AllianceDuCatalogue>> catalogue() async {
    final d = await _lire(_catalogue, const {});
    return (d['allianceCatalog'] as List)
        .map((e) => AllianceDuCatalogue.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<List<DecisionDAlliance>> journal(String allianceId) async {
    final d = await _lire(_journal, {'id': allianceId});
    return (d['allianceHistory'] as List)
        .map((e) => DecisionDAlliance.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<List<Proposition>> propositions() async {
    final d = await _lire(_propositions, const {});
    return (d['allianceSuggestions'] as List)
        .map((e) => Proposition.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  /// Crée une alliance — **toujours inactive** : elle attend la validation du comité.
  Future<AllianceDuCatalogue> creer({
    required String groupeA,
    required String typeA,
    required String groupeB,
    required String typeB,
    required String sources,
    String? description,
    String? sujetsInterdits,
  }) =>
      _ecrire(_creer, 'createRakireAlliance', {
        'a': groupeA.trim(),
        'ta': typeA,
        'b': groupeB.trim(),
        'tb': typeB,
        'sources': sources.trim(),
        'pays': AppConfig.paysParDefaut,
        if (description?.trim().isNotEmpty == true) 'description': description!.trim(),
        if (sujetsInterdits?.trim().isNotEmpty == true) 'interdits': sujetsInterdits!.trim(),
      });

  Future<AllianceDuCatalogue> activer(String id, {String? note}) => _ecrire(
      _activer, 'activateRakireAlliance',
      {'id': id, if (note?.trim().isNotEmpty == true) 'note': note!.trim()});

  /// Effet immédiat : duels en attente annulés, duels en cours masqués et vote fermé.
  Future<AllianceDuCatalogue> suspendre(String id, String motif) =>
      _ecrire(_suspendre, 'suspendRakireAlliance', {'id': id, 'reason': motif.trim()});

  /// Retenir une proposition ne crée rien : le comité saisit ensuite l'alliance, sources
  /// vérifiées.
  Future<void> statuer(String id, {required bool retenue, String? note}) async {
    final r = await _client.mutate(MutationOptions(
      document: gql(_statuer),
      variables: {
        'id': id,
        'accept': retenue,
        if (note?.trim().isNotEmpty == true) 'note': note!.trim(),
      },
    ));
    if (r.hasException) throw ApiError.depuis(r.exception!);
  }

  Future<Map<String, dynamic>> _lire(String doc, Map<String, dynamic> variables) async {
    final r = await _client.query(QueryOptions(
        document: gql(doc), variables: variables, fetchPolicy: FetchPolicy.networkOnly));
    if (r.hasException) throw ApiError.depuis(r.exception!);
    return r.data!;
  }

  Future<AllianceDuCatalogue> _ecrire(
      String doc, String champ, Map<String, dynamic> variables) async {
    final r = await _client
        .mutate(MutationOptions(document: gql(doc), variables: variables));
    if (r.hasException) throw ApiError.depuis(r.exception!);
    return AllianceDuCatalogue.fromJson(r.data![champ] as Map<String, dynamic>);
  }
}
