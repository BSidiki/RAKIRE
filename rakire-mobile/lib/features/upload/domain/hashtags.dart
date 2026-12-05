/// Les mots-dièse écrits dans une légende.
class Hashtags {
  const Hashtags._();

  /// Extrait les mots-dièse, sans le `#`, en minuscules et sans doublon.
  ///
  /// L'expression accepte les lettres de toute écriture et pas seulement l'alphabet
  /// latin non accentué : « #déguerpissement » ou « #côtedivoire » doivent fonctionner,
  /// et les langues nationales écrites avec des diacritiques aussi.
  static List<String> extraire(String texte) {
    return RegExp(r'#([\p{L}\p{N}_]{2,30})', unicode: true)
        .allMatches(texte)
        .map((occurrence) => occurrence.group(1)!.toLowerCase())
        .toSet()
        .toList(growable: false);
  }

  /// Le mot-dièse que désigne une saisie de recherche (« #Ouaga », « ouaga »), tel que le
  /// serveur le range : sans croisillon, en minuscules. `null` si la saisie n'en est pas un
  /// — une espace, un signe, ou moins de deux caractères.
  static String? depuisSaisie(String saisie) {
    final t = saisie.trim().replaceFirst(RegExp(r'^#+'), '').toLowerCase();
    return RegExp(r'^[\p{L}\p{N}_]{2,30}$', unicode: true).hasMatch(t) ? t : null;
  }
}
