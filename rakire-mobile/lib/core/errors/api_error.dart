import 'package:graphql_flutter/graphql_flutter.dart';

import '../../l10n/l10n.dart';

/// Une erreur métier renvoyée par le serveur.
///
/// Le serveur envoie un code dans `extensions.code` et un message en français. **L'app ne
/// lit que le code** : c'est la règle du CLAUDE.md du backend, et c'est ce qui permettra
/// d'afficher le mooré ou le dioula sans rien changer côté serveur. Le message du serveur
/// n'est gardé que pour les journaux.
class ApiError implements Exception {
  ApiError(this.code, {this.serverMessage});

  /// Valeur de `ErrorCode` côté serveur, ou `null` si l'erreur n'en portait pas.
  final String? code;

  /// Texte du serveur, à ne jamais montrer tel quel à l'utilisateur.
  final String? serverMessage;

  /// Message destiné à l'écran, dans la langue de l'application.
  String get message => _texte(code, textes);

  bool get estAuthentification =>
      code == 'UNAUTHENTICATED' || code == 'INVALID_REFRESH_TOKEN';

  /// Reconstruit une [ApiError] à partir de ce que remonte le client GraphQL.
  ///
  /// Une panne de réseau n'a pas de code : elle devient [reseau], et non une erreur
  /// inconnue. Sur les connexions visées par le produit, c'est le cas le plus fréquent.
  static ApiError depuis(OperationException exception) {
    final erreurs = exception.graphqlErrors;
    if (erreurs.isNotEmpty) {
      final premiere = erreurs.first;
      final code = premiere.extensions?['code'];
      return ApiError(code is String ? code : null,
          serverMessage: premiere.message);
    }
    return reseau;
  }

  static ApiError get reseau => ApiError('NETWORK');

  /// Les codes du serveur, traduits dans la langue de l'application.
  ///
  /// Un code absent de cette table retombe sur un message générique : une version du
  /// serveur plus récente que l'application ne provoque donc jamais d'écran vide.
  static String _texte(String? code, AppLocalizations t) => switch (code) {
      'NETWORK' => t.errorNetwork,
      'UPLOAD_FAILED' => t.errorUploadFailed,
      'UPLOAD_EXPIRED' => t.errorUploadExpired,
      'UPLOAD_CANCELLED' => t.errorUploadCancelled,
      'UPLOAD_UNREACHABLE' => t.errorUploadUnreachable,
      'COMPRESSION_FAILED' => t.errorCompressionFailed,
      'VALIDATION' => t.errorValidation,
      'NOT_FOUND' => t.errorNotFound,
      'TOO_MANY_REQUESTS' => t.errorTooManyRequests,
      'INVALID_CURSOR' => t.errorInvalidCursor,
      'USER_BLOCKED' => t.errorUserBlocked,
      'SELF_ACTION' => t.errorSelfAction,
      'INSUFFICIENT_COINS' => t.errorInsufficientCoins,
      'INSUFFICIENT_EARNINGS' => t.errorInsufficientEarnings,
      'SOLD_OUT' => t.errorSoldOut,
      'DUEL_ALREADY_PENDING' => t.errorDuelAlreadyPending,
      'DUEL_INVITATION_CLOSED' => t.errorDuelInvitationClosed,
      'DUEL_VOTING_CLOSED' => t.errorDuelVotingClosed,
      'ALREADY_VOTED' => t.errorAlreadyVoted,
      'SERVICE_UNAVAILABLE' => t.errorServiceUnavailable,
      'MESSAGING_NOT_ALLOWED' => t.errorMessagingNotAllowed,
      'UPLOAD_TYPE_NOT_ALLOWED' => t.errorUploadTypeNotAllowed,
      'UPLOAD_TOO_LARGE' => t.errorUploadTooLarge,
      'OBJECT_NOT_FOUND' => t.errorObjectNotFound,
      'INVALID_MEDIA' => t.errorInvalidMedia,
      'TRANSCODING_FAILED' => t.errorTranscodingFailed,
      'TRANSCRIPTION_FAILED' => t.errorTranscriptionFailed,
      'SUBSCRIPTION_FAILED' => t.errorSubscriptionFailed,
      'UNAUTHENTICATED' => t.errorUnauthenticated,
      'FORBIDDEN' => t.errorForbidden,
      'INVALID_PHONE' => t.errorInvalidPhone,
      'SMS_COUNTRY_NOT_SUPPORTED' => t.errorSmsCountryNotSupported,
      'SMS_BUDGET_EXHAUSTED' => t.errorSmsBudgetExhausted,
      'SMS_SEND_FAILED' => t.errorSmsSendFailed,
      'OTP_INVALID' => t.errorOtpInvalid,
      'OTP_EXPIRED' => t.errorOtpExpired,
      'OTP_TOO_MANY_ATTEMPTS' => t.errorOtpTooManyAttempts,
      'REGISTRATION_REQUIRED' => t.errorRegistrationRequired,
      'INVALID_REGISTRATION' => t.errorInvalidRegistration,
      'USERNAME_TAKEN' => t.errorUsernameTaken,
      'UNDERAGE' => t.errorUnderage,
      'AGE_RESTRICTED' => t.errorAgeRestricted,
      'ACCOUNT_DISABLED' => t.errorAccountDisabled,
      'INVALID_REFRESH_TOKEN' => t.errorInvalidRefreshToken,
      _ => t.errorFallback,
    };

  @override
  String toString() => 'ApiError($code)';
}
