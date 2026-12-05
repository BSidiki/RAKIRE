/// Adresses du serveur, fixées au moment de la compilation.
///
/// Un téléphone ne voit pas le `localhost` du poste de développement : il faut lui donner
/// l'adresse de la machine sur le réseau Wi-Fi. D'où la valeur par défaut `10.0.2.2`, qui
/// est la façon dont l'émulateur Android désigne son hôte, et la possibilité de tout
/// remplacer sans toucher au code :
///
/// ```
/// flutter run --dart-define=RAKIRE_API=http://192.168.1.12:8080
/// ```
class AppConfig {
  const AppConfig._();

  /// Racine de l'API, sans barre oblique finale.
  static const String apiBase = String.fromEnvironment(
    'RAKIRE_API',
    defaultValue: 'http://10.0.2.2:8080',
  );

  static String get graphqlUrl => '$apiBase/graphql';

  /// Les abonnements passent par WebSocket : même hôte, schéma `ws` ou `wss`.
  static String get graphqlWsUrl {
    final ws = apiBase.replaceFirst(RegExp(r'^http'), 'ws');
    return '$ws/graphql-ws';
  }

  /// Marge de renouvellement du jeton d'accès.
  ///
  /// Le serveur le signe pour quinze minutes. On le renouvelle avant l'échéance plutôt
  /// qu'après un échec : sur un réseau lent, une requête rejouée coûte plusieurs secondes
  /// à l'utilisateur.
  static const Duration refreshMargin = Duration(minutes: 2);

  /// Taille des pages du fil. Petite à dessein : chaque élément est une vidéo.
  static const int feedPageSize = 10;

  /// Le pays de lancement. Sert de repli au classement national quand le compte n'a pas
  /// déclaré de ville : l'inscription l'enregistre d'ailleurs ainsi.
  static const String paysParDefaut = 'BF';
}
