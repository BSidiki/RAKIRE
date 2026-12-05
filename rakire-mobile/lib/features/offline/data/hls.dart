/// Lecture minimale d'une playlist HLS de **média** (une seule qualité).
///
/// Le serveur découpe chaque qualité d'une vidéo publique en morceaux MPEG-TS de quatre
/// secondes, listés dans une playlist `.m3u8`. Pour la lecture hors-ligne, on télécharge
/// ces morceaux dans l'ordre et on les met bout à bout dans un seul fichier : le format
/// MPEG-TS se concatène tel quel, sans réencodage, et le lecteur le lit comme un fichier.
class Hls {
  const Hls._();

  /// Les adresses des morceaux, dans l'ordre de lecture.
  ///
  /// Les lignes de la playlist qui ne commencent pas par `#` sont des morceaux ; leurs
  /// adresses sont relatives à celle de la playlist, ou absolues.
  ///
  /// Lève [FormatException] pour une playlist **maîtresse** (qui liste des qualités, pas des
  /// morceaux) ou chiffrée : on ne saurait pas quoi en faire hors-ligne.
  static List<Uri> morceaux(String playlist, Uri adresse) {
    final lignes = playlist.split(RegExp(r'\r?\n')).map((l) => l.trim());
    if (!lignes.any((l) => l.startsWith('#EXTM3U'))) {
      throw const FormatException('Ce n\'est pas une playlist HLS');
    }
    final resultat = <Uri>[];
    for (final ligne in lignes) {
      if (ligne.startsWith('#EXT-X-STREAM-INF')) {
        throw const FormatException('Playlist maîtresse : une qualité doit être choisie');
      }
      if (ligne.startsWith('#EXT-X-KEY') && !ligne.contains('METHOD=NONE')) {
        throw const FormatException('Playlist chiffrée');
      }
      if (ligne.isEmpty || ligne.startsWith('#')) continue;
      resultat.add(adresse.resolve(ligne));
    }
    if (resultat.isEmpty) {
      throw const FormatException('Playlist sans morceau');
    }
    return resultat;
  }
}
