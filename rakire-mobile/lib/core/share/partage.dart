import 'package:share_plus/share_plus.dart';
import 'package:url_launcher/url_launcher.dart';

/// Partage d'un texte, WhatsApp d'abord.
///
/// C'est par WhatsApp que la plupart des vidéos circuleront, et le bouton de la maquette le
/// dit. Un appui ouvre donc WhatsApp directement, message prêt. S'il n'est pas installé, on
/// retombe sur la feuille de partage du système plutôt que d'échouer : le bouton doit
/// toujours faire quelque chose d'utile.
class Partage {
  const Partage({this.ouvrir = _ouvrirParDefaut, this.feuille = _feuilleParDefaut});

  /// Ouvre une adresse dans une autre application ; rend faux si personne ne la prend.
  final Future<bool> Function(Uri adresse) ouvrir;

  /// Ouvre la feuille de partage du système.
  final Future<void> Function(String texte) feuille;

  /// @return vrai si WhatsApp a été ouvert, faux si l'on est passé par la feuille.
  Future<bool> versWhatsApp(String texte) async {
    final adresse = Uri(
      scheme: 'whatsapp',
      host: 'send',
      queryParameters: {'text': texte},
    );
    try {
      if (await ouvrir(adresse)) {
        return true;
      }
    } catch (_) {
      // Aucune application pour ce lien : c'est le cas normal sans WhatsApp.
    }
    await feuille(texte);
    return false;
  }

  static Future<bool> _ouvrirParDefaut(Uri adresse) =>
      launchUrl(adresse, mode: LaunchMode.externalApplication);

  static Future<void> _feuilleParDefaut(String texte) async {
    await SharePlus.instance.share(ShareParams(text: texte));
  }
}
