import 'dart:io';

import '../../../core/errors/api_error.dart';

/// Envoie un fichier vers une URL signée, sans passer par l'API.
///
/// Le fichier est lu **en flux** et non chargé en mémoire. Ce n'est pas une optimisation :
/// sur les téléphones d'entrée de gamme visés, charger vingt-cinq mégaoctets d'un coup
/// suffit à faire tuer l'application par le système.
class FileUploader {
  const FileUploader();

  /// Dépose [fichier] à l'adresse signée.
  ///
  /// [contentType] et la taille doivent être **exactement** ceux annoncés au moment de la
  /// demande : ils sont signés dans l'URL, et le stockage rejette toute autre valeur.
  ///
  /// [progression] reçoit une valeur entre 0 et 1, pour que l'utilisateur voie où en est
  /// un envoi qui peut durer plusieurs minutes sur un réseau lent.
  Future<void> envoyer({
    required File fichier,
    required String url,
    required String contentType,
    void Function(double)? progression,
  }) async {
    final taille = await fichier.length();
    final client = HttpClient();

    try {
      final requete = await client.putUrl(Uri.parse(url));
      requete.headers.contentType = ContentType.parse(contentType);
      requete.contentLength = taille;

      var envoyes = 0;
      final flux = fichier.openRead().map((morceau) {
        envoyes += morceau.length;
        progression?.call(taille == 0 ? 1 : envoyes / taille);
        return morceau;
      });

      await requete.addStream(flux);
      final reponse = await requete.close();
      await reponse.drain<void>();

      if (reponse.statusCode < 200 || reponse.statusCode >= 300) {
        // Le stockage n'est pas notre API : il ne parle pas en ErrorCode. On traduit vers
        // le vocabulaire de l'application plutôt que de montrer un code HTTP brut.
        throw ApiError(
          reponse.statusCode == 403 ? 'UPLOAD_EXPIRED' : 'UPLOAD_FAILED',
          serverMessage: 'HTTP ${reponse.statusCode}',
        );
      }
    } on SocketException catch (e) {
      // Surtout pas « pas de connexion » : l'application vient de parler à l'API, donc
      // elle a du réseau. C'est le stockage — un autre hôte, un autre port — qui est
      // injoignable. Envoyer l'utilisateur vérifier son Wi-Fi serait le lancer sur une
      // fausse piste, et masquer la vraie cause en développement.
      throw ApiError('UPLOAD_UNREACHABLE',
          serverMessage: '${e.message} (${e.address?.host}:${e.port})');
    } on HttpException catch (e) {
      throw ApiError('UPLOAD_FAILED', serverMessage: e.message);
    } finally {
      client.close();
    }
  }
}
