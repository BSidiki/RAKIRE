import '../../../l10n/l10n.dart';

/// Les deux soldes d'un compte, tenus par le serveur.
///
/// Deux monnaies qui ne se mélangent jamais : les **pièces**, achetées et dépensées en
/// cadeaux, et les **gains**, en francs CFA, reçus des cadeaux et seuls retirables.
class Portefeuille {
  const Portefeuille({required this.pieces, required this.gainsXof});

  final int pieces;
  final int gainsXof;

  static const String fields = 'wallet { coinBalance earningsXof }';

  factory Portefeuille.fromJson(Map<String, dynamic> json) => Portefeuille(
        pieces: (json['coinBalance'] as num).toInt(),
        gainsXof: (json['earningsXof'] as num).toInt(),
      );
}

/// Un lot de pièces à acheter. 1 pièce = 1 F CFA ; les gros lots en donnent davantage.
class LotDePieces {
  const LotDePieces({required this.id, required this.pieces, required this.prixXof});

  final String id;
  final int pieces;
  final int prixXof;

  /// Les pièces offertes en plus du prix, 0 pour un lot au prix exact.
  int get bonus => pieces > prixXof ? pieces - prixXof : 0;

  factory LotDePieces.fromJson(Map<String, dynamic> json) => LotDePieces(
        id: json['id'] as String,
        pieces: (json['coins'] as num).toInt(),
        prixXof: (json['priceXof'] as num).toInt(),
      );
}

/// Les opérateurs Mobile Money du Burkina.
enum Operateur {
  orangeMoney('ORANGE_MONEY', 'Orange Money'),
  moovMoney('MOOV_MONEY', 'Moov Money');

  const Operateur(this.code, this.nom);

  final String code;

  /// Nom de marque, identique dans toutes les langues.
  final String nom;
}

/// Un mouvement du grand livre, tel que le serveur le consigne — jamais recalculé ici.
class Mouvement {
  const Mouvement({
    required this.id,
    required this.type,
    required this.piecesDelta,
    required this.xofDelta,
    required this.date,
  });

  final String id;

  /// `LedgerKind` du serveur.
  final String type;
  final int piecesDelta;
  final int xofDelta;
  final DateTime date;

  String get libelle => switch (type) {
        'COIN_PURCHASE' => textes.walletKindCoinPurchase,
        'GIFT_SENT' => textes.walletKindGiftSent,
        'GIFT_RECEIVED' => textes.walletKindGiftReceived,
        'TICKET_PURCHASE' => textes.walletKindTicketPurchase,
        'TICKET_SALE' => textes.walletKindTicketSale,
        'PAYOUT' => textes.walletKindPayout,
        'REFUND' => textes.walletKindRefund,
        _ => textes.walletKindAdjustment,
      };

  static const String fields = 'id kind coinsDelta xofDelta createdAt';

  factory Mouvement.fromJson(Map<String, dynamic> json) => Mouvement(
        id: json['id'] as String,
        type: json['kind'] as String,
        piecesDelta: (json['coinsDelta'] as num).toInt(),
        xofDelta: (json['xofDelta'] as num).toInt(),
        date: DateTime.parse(json['createdAt'] as String),
      );
}

/// Un paiement Mobile Money lancé : rien n'est crédité avant la confirmation de
/// l'opérateur, qui arrive plus tard.
class Paiement {
  const Paiement({required this.id, required this.statut, this.instructions});

  final String id;

  /// `PENDING`, `SUCCESS`, `FAILED` ou `CANCELLED`.
  final String statut;

  /// La consigne de l'opérateur, par exemple « Validez sur votre téléphone ».
  final String? instructions;

  bool get enAttente => statut == 'PENDING';
  bool get reussi => statut == 'SUCCESS';

  static const String fields = 'id status instructions';

  factory Paiement.fromJson(Map<String, dynamic> json) => Paiement(
        id: json['id'] as String,
        statut: json['status'] as String,
        instructions: json['instructions'] as String?,
      );
}

/// Une demande de retrait des gains.
class Retrait {
  const Retrait({
    required this.id,
    required this.montantXof,
    required this.operateur,
    required this.statut,
    required this.date,
  });

  final String id;
  final int montantXof;
  final String operateur;

  /// `REQUESTED`, `PROCESSING`, `PAID`, `FAILED` ou `REJECTED`.
  final String statut;
  final DateTime date;

  /// Un retrait échoué ou refusé a été **rendu** aux gains par le serveur.
  bool get rendu => statut == 'FAILED' || statut == 'REJECTED';

  String get libelleStatut => switch (statut) {
        'REQUESTED' => textes.walletPayoutRequested,
        'PROCESSING' => textes.walletPayoutProcessing,
        'PAID' => textes.walletPayoutPaid,
        _ => textes.walletPayoutReturned,
      };

  static const String fields = 'id amountXof provider status createdAt';

  factory Retrait.fromJson(Map<String, dynamic> json) => Retrait(
        id: json['id'] as String,
        montantXof: (json['amountXof'] as num).toInt(),
        operateur: json['provider'] as String,
        statut: json['status'] as String,
        date: DateTime.parse(json['createdAt'] as String),
      );
}

/// Règles de retrait, identiques à celles du serveur (`app.payout.*`) pour répondre sans
/// aller-retour. Le serveur revérifie tout.
class RetraitRules {
  const RetraitRules._();

  static const int montantMinimumXof = 5000;
}
