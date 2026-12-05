import 'package:graphql_flutter/graphql_flutter.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/graphql/token_store.dart';
import '../domain/me.dart';

/// Les opérations d'authentification, telles que les expose le serveur.
///
/// Elles sont toutes **publiques** et passent donc par un client sans en-tête : c'est ce
/// qui permet à `refreshToken` de fonctionner alors même que le jeton d'accès a expiré.
class AuthApi {
  AuthApi(this._client);

  final GraphQLClient _client;

  static final String _demanderCode = '''
mutation RequestOtp(\$phone: String!) {
  requestOtp(phone: \$phone) {
    expiresInSeconds
    retryAfterSeconds
  }
}
''';

  static final String _verifier = '''
${AppUser.fragment}
mutation VerifyOtp(\$phone: String!, \$code: String!, \$registration: RegistrationInput) {
  verifyOtp(phone: \$phone, code: \$code, registration: \$registration) {
    accessToken
    refreshToken
    expiresAt
    isNewUser
    ${Me.fields}
  }
}
''';

  static final String _renouveler = '''
${AppUser.fragment}
mutation Refresh(\$refreshToken: String!) {
  refreshToken(refreshToken: \$refreshToken) {
    accessToken
    refreshToken
    expiresAt
    isNewUser
    ${Me.fields}
  }
}
''';

  /// Demande l'envoi d'un code par SMS.
  ///
  /// @return le délai avant de pouvoir en redemander un, que l'écran affiche en compte à
  /// rebours — le serveur limite les demandes, autant le dire avant l'échec.
  Future<OtpRequest> demanderCode(String telephone) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_demanderCode),
      variables: {'phone': telephone},
    ));
    _verifierErreur(resultat);
    final donnees = resultat.data!['requestOtp'] as Map<String, dynamic>;
    return OtpRequest(
      expiresInSeconds: (donnees['expiresInSeconds'] as num).toInt(),
      retryAfterSeconds: (donnees['retryAfterSeconds'] as num).toInt(),
    );
  }

  /// Vérifie le code.
  ///
  /// [inscription] n'est fourni qu'à la première connexion d'un numéro ; sans lui, le
  /// serveur répond `REGISTRATION_REQUIRED`, que l'écran traduit en formulaire de profil.
  Future<AuthResult> verifier(String telephone, String code,
      {Map<String, dynamic>? inscription}) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_verifier),
      variables: {
        'phone': telephone,
        'code': code,
        if (inscription != null) 'registration': inscription,
      },
    ));
    _verifierErreur(resultat);
    return _lireAuthPayload(resultat.data!['verifyOtp'] as Map<String, dynamic>);
  }

  /// Échange le jeton de rafraîchissement contre une nouvelle paire.
  Future<StoredTokens> renouveler(String refreshToken) async {
    final resultat = await _client.mutate(MutationOptions(
      document: gql(_renouveler),
      variables: {'refreshToken': refreshToken},
    ));
    _verifierErreur(resultat);
    return _lireAuthPayload(
            resultat.data!['refreshToken'] as Map<String, dynamic>)
        .tokens;
  }

  AuthResult _lireAuthPayload(Map<String, dynamic> payload) {
    return AuthResult(
      tokens: StoredTokens(
        accessToken: payload['accessToken'] as String,
        refreshToken: payload['refreshToken'] as String,
        expiresAt: DateTime.parse(payload['expiresAt'] as String),
      ),
      me: Me.fromJson(payload['me'] as Map<String, dynamic>),
      isNewUser: payload['isNewUser'] as bool? ?? false,
    );
  }

  void _verifierErreur(QueryResult resultat) {
    if (resultat.hasException) {
      throw ApiError.depuis(resultat.exception!);
    }
  }
}

class OtpRequest {
  const OtpRequest({
    required this.expiresInSeconds,
    required this.retryAfterSeconds,
  });

  final int expiresInSeconds;
  final int retryAfterSeconds;
}

class AuthResult {
  const AuthResult({
    required this.tokens,
    required this.me,
    required this.isNewUser,
  });

  final StoredTokens tokens;
  final Me me;
  final bool isNewUser;
}
