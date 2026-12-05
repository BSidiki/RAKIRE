import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Les jetons de session, rangés dans le coffre du téléphone.
///
/// Trousseau iOS et Keystore Android, jamais un simple fichier de préférences : le jeton
/// de rafraîchissement vaut trente jours d'accès au compte. Sur un téléphone partagé ou
/// revendu — courant sur le marché visé — cette différence compte.
class TokenStore {
  TokenStore([FlutterSecureStorage? storage])
      : _storage = storage ?? const FlutterSecureStorage();

  final FlutterSecureStorage _storage;

  static const _cleAcces = 'rakire.accessToken';
  static const _cleRafraichissement = 'rakire.refreshToken';
  static const _cleEcheance = 'rakire.expiresAt';

  Future<StoredTokens?> lire() async {
    final acces = await _storage.read(key: _cleAcces);
    final rafraichissement = await _storage.read(key: _cleRafraichissement);
    final echeance = await _storage.read(key: _cleEcheance);
    if (acces == null || rafraichissement == null || echeance == null) {
      return null;
    }
    final date = DateTime.tryParse(echeance);
    if (date == null) {
      return null;
    }
    return StoredTokens(
      accessToken: acces,
      refreshToken: rafraichissement,
      expiresAt: date,
    );
  }

  Future<void> ecrire(StoredTokens jetons) async {
    await _storage.write(key: _cleAcces, value: jetons.accessToken);
    await _storage.write(key: _cleRafraichissement, value: jetons.refreshToken);
    await _storage.write(
        key: _cleEcheance, value: jetons.expiresAt.toIso8601String());
  }

  Future<void> effacer() async {
    await _storage.delete(key: _cleAcces);
    await _storage.delete(key: _cleRafraichissement);
    await _storage.delete(key: _cleEcheance);
  }
}

class StoredTokens {
  const StoredTokens({
    required this.accessToken,
    required this.refreshToken,
    required this.expiresAt,
  });

  final String accessToken;
  final String refreshToken;
  final DateTime expiresAt;

  /// Vrai lorsqu'il faut renouveler, marge comprise.
  bool expireAvant(DateTime instant) => expiresAt.isBefore(instant);
}
