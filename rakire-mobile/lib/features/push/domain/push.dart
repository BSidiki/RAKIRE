/// Une notification push reçue.
///
/// Le serveur n'y met que des identifiants (`type`, `targetType`, `targetId`), jamais de
/// contenu : de quoi ouvrir le bon écran, qui recharge ensuite ce qu'il montre.
class PushRecu {
  const PushRecu({this.titre, this.corps, this.type, this.typeDeCible, this.cibleId});

  final String? titre;
  final String? corps;

  /// `NotificationType` du serveur : `LIKE`, `MESSAGE`, `DUEL_INVITE`…
  final String? type;

  /// `DUEL`, `VIDEO`, `USER`…
  final String? typeDeCible;
  final String? cibleId;

  factory PushRecu.depuis(Map<String, dynamic> donnees, {String? titre, String? corps}) =>
      PushRecu(
        titre: titre,
        corps: corps,
        type: donnees['type'] as String?,
        typeDeCible: donnees['targetType'] as String?,
        cibleId: donnees['targetId'] as String?,
      );

  /// Un duel s'ouvre directement ; tout le reste mène aux alertes, où la notification
  /// porte son auteur et sa cible complète.
  String? get duelId => typeDeCible == 'DUEL' ? cibleId : null;
}
