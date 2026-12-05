import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/page.dart';
import '../../../core/errors/api_error.dart';
import '../domain/wallet.dart';

/// Le portefeuille : soldes, historique, achat de pièces, retraits.
class WalletApi {
  WalletApi(this._client);

  final GraphQLClient _client;

  static const String _soldes = 'query Wallet { me { ${Portefeuille.fields} } }';

  static const String _lots = 'query Packages { coinPackages { id coins priceXof } }';

  static const String _mouvements = '''
query Transactions(\$first: Int!, \$after: String) {
  myTransactions(first: \$first, after: \$after) {
    items { ${Mouvement.fields} } nextCursor hasMore
  }
}''';

  static const String _acheter = '''
mutation BuyCoins(\$packageId: ID!, \$provider: MobileMoneyProvider!, \$payerPhone: String!) {
  buyCoins(packageId: \$packageId, provider: \$provider, payerPhone: \$payerPhone) {
    ${Paiement.fields}
  }
}''';

  static const String _paiement = 'query Payment(\$id: ID!) { payment(id: \$id) { ${Paiement.fields} } }';

  static const String _suivi = '''
subscription PaymentStatus(\$id: ID!) { paymentStatusChanged(paymentId: \$id) { ${Paiement.fields} } }''';

  static const String _retraits = 'query Payouts { myPayouts { ${Retrait.fields} } }';

  static const String _retirer = '''
mutation RequestPayout(\$amount: Long!, \$provider: MobileMoneyProvider!, \$phone: String!) {
  requestPayout(amountXof: \$amount, provider: \$provider, phone: \$phone) { ${Retrait.fields} }
}''';

  Future<Portefeuille> soldes() async {
    final r = await _lire(_soldes, const {});
    return Portefeuille.fromJson(
        (r['me'] as Map<String, dynamic>)['wallet'] as Map<String, dynamic>);
  }

  Future<List<LotDePieces>> lots() async {
    final r = await _lire(_lots, const {});
    return (r['coinPackages'] as List)
        .map((e) => LotDePieces.fromJson(e as Map<String, dynamic>))
        .toList()
      ..sort((a, b) => a.prixXof.compareTo(b.prixXof));
  }

  Future<Page<Mouvement>> mouvements({String? apres, int taille = 20}) async {
    final r = await _lire(_mouvements, {'first': taille, if (apres != null) 'after': apres});
    final page = r['myTransactions'] as Map<String, dynamic>;
    return Page(
      items: (page['items'] as List)
          .map((e) => Mouvement.fromJson(e as Map<String, dynamic>))
          .toList(),
      nextCursor: page['nextCursor'] as String?,
      hasMore: page['hasMore'] as bool? ?? false,
    );
  }

  /// Lance l'achat : l'opérateur sollicite le payeur, rien n'est encore crédité.
  Future<Paiement> acheter(String lotId, Operateur operateur, String telephone) async {
    final r = await _client.mutate(MutationOptions(
      document: gql(_acheter),
      variables: {'packageId': lotId, 'provider': operateur.code, 'payerPhone': telephone},
    ));
    _verifier(r);
    return Paiement.fromJson(r.data!['buyCoins'] as Map<String, dynamic>);
  }

  Future<Paiement?> paiement(String id) async {
    final r = await _lire(_paiement, {'id': id});
    final p = r['payment'];
    return p == null ? null : Paiement.fromJson(p as Map<String, dynamic>);
  }

  /// Les changements d'état d'un paiement, en temps réel.
  Stream<Paiement> suivre(String id) => _client
      .subscribe(SubscriptionOptions(document: gql(_suivi), variables: {'id': id}))
      .where((r) => r.data?['paymentStatusChanged'] != null)
      .map((r) => Paiement.fromJson(r.data!['paymentStatusChanged'] as Map<String, dynamic>));

  Future<List<Retrait>> retraits() async {
    final r = await _lire(_retraits, const {});
    return (r['myPayouts'] as List)
        .map((e) => Retrait.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  /// Demande un retrait : les gains sont débités dès maintenant, et rendus si le
  /// versement échoue.
  Future<Retrait> retirer(int montantXof, Operateur operateur, String telephone) async {
    final r = await _client.mutate(MutationOptions(
      document: gql(_retirer),
      variables: {'amount': montantXof, 'provider': operateur.code, 'phone': telephone},
    ));
    _verifier(r);
    return Retrait.fromJson(r.data!['requestPayout'] as Map<String, dynamic>);
  }

  Future<Map<String, dynamic>> _lire(String document, Map<String, dynamic> variables) async {
    final r = await _client.query(QueryOptions(
      document: gql(document),
      variables: variables,
      fetchPolicy: FetchPolicy.networkOnly,
    ));
    _verifier(r);
    return r.data!;
  }

  void _verifier(QueryResult r) {
    if (r.hasException) throw ApiError.depuis(r.exception!);
  }
}
