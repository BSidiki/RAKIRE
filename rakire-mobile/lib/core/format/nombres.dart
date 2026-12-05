import '../../l10n/l10n.dart';

/// Un compteur en quelques caractères, à la française : « 12,4k », « 1,2M ».
///
/// Sur l'écran d'une vidéo, la colonne de droite n'a que la largeur d'une icône : « 12 400 »
/// déborderait. La virgule est la marque décimale en français ; une décimale nulle
/// disparaît (« 3k » et non « 3,0k »).
String nombreCourt(int valeur) {
  if (valeur < 1000) return '$valeur';
  if (valeur < 1000000) return _abreger(valeur / 1000, 'k');
  return _abreger(valeur / 1000000, 'M');
}

String _abreger(double valeur, String unite) {
  // Au-delà de 100, une décimale n'apporte rien (« 124k », pas « 124,3k »).
  if (valeur >= 100) return '${valeur.floor()}$unite';
  // On tronque plutôt que d'arrondir : 999 950 ne doit pas s'afficher « 1000k ».
  final dixiemes = (valeur * 10).floor();
  final entier = dixiemes ~/ 10;
  final decimale = dixiemes % 10;
  return decimale == 0 ? '$entier$unite' : '$entier,$decimale$unite';
}

/// Une taille de fichier lisible : « 850 Ko », « 43 Mo », « 1,2 Go ». Unités décimales,
/// comme les affichent les téléphones et les forfaits.
String tailleLisible(int octets) {
  if (octets < 1000 * 1000) return textes.fileSizeKilobytes((octets / 1000).ceil());
  if (octets < 1000 * 1000 * 1000) {
    return textes.fileSizeMegabytes((octets / (1000 * 1000)).round());
  }
  final dixiemes = (octets / (100 * 1000 * 1000)).round();
  final decimale = dixiemes % 10;
  return textes.fileSizeGigabytes(
      decimale == 0 ? '${dixiemes ~/ 10}' : '${dixiemes ~/ 10},$decimale');
}

/// Un entier lisible, groupé par milliers : « 1 250 », « 12 500 ». Espace fine insécable,
/// comme [montantXof].
String entierLisible(int valeur) {
  final chiffres = valeur.abs().toString();
  final groupes = <String>[];
  for (var fin = chiffres.length; fin > 0; fin -= 3) {
    groupes.insert(0, chiffres.substring(fin - 3 < 0 ? 0 : fin - 3, fin));
  }
  return '${valeur < 0 ? '-' : ''}${groupes.join('\u202F')}';
}

/// Un montant en francs CFA : « 2 000 F CFA », « Gratuit ». Espaces insécables : le montant
/// ne se coupe jamais en fin de ligne. Toujours un entier — la règle 4.3 du serveur ne
/// connaît pas de centimes.
String montantXof(int montant) {
  if (montant == 0) return textes.priceFree;
  final chiffres = montant.abs().toString();
  final groupes = <String>[];
  for (var fin = chiffres.length; fin > 0; fin -= 3) {
    groupes.insert(0, chiffres.substring(fin - 3 < 0 ? 0 : fin - 3, fin));
  }
  return '${montant < 0 ? '-' : ''}${groupes.join('\u202F')}\u00A0F\u00A0CFA';
}
