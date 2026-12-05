import 'dart:async';

import 'package:connectivity_plus/connectivity_plus.dart';

/// Comment le téléphone est connecté, du point de vue du coût pour l'utilisateur.
///
/// La distinction qui compte n'est pas « en ligne ou hors ligne » mais **qui paie**. Sur le
/// marché visé, les données mobiles sont achetées par petits forfaits : lancer une vidéo en
/// 720p sans le demander revient à dépenser l'argent de quelqu'un à sa place.
enum ConnectionKind {
  /// Rien ne passe.
  aucune,

  /// Wi-Fi ou filaire : le débit est confortable et l'utilisateur ne paie pas au volume.
  gratuite,

  /// Données mobiles : chaque octet est payé.
  payante,
}

extension ConnectionKindX on ConnectionKind {
  bool get permetLeTelechargementLourd => this == ConnectionKind.gratuite;
  bool get enLigne => this != ConnectionKind.aucune;
}

/// Suit le type de connexion et le tient à jour.
class ConnectionWatcher {
  ConnectionWatcher([Connectivity? connectivity])
      : _connectivity = connectivity ?? Connectivity();

  final Connectivity _connectivity;

  /// L'état courant, remis à jour à chaque changement.
  Stream<ConnectionKind> get changements =>
      _connectivity.onConnectivityChanged.map(_interpreter);

  Future<ConnectionKind> actuelle() async =>
      _interpreter(await _connectivity.checkConnectivity());

  /// Le plugin rend plusieurs interfaces à la fois (un téléphone peut être en Wi-Fi et en
  /// 4G). On retient la moins chère : c'est elle qui servira.
  static ConnectionKind _interpreter(List<ConnectivityResult> resultats) {
    if (resultats.contains(ConnectivityResult.wifi) ||
        resultats.contains(ConnectivityResult.ethernet)) {
      return ConnectionKind.gratuite;
    }
    if (resultats.contains(ConnectivityResult.mobile) ||
        resultats.contains(ConnectivityResult.vpn) ||
        resultats.contains(ConnectivityResult.other)) {
      return ConnectionKind.payante;
    }
    return ConnectionKind.aucune;
  }
}
