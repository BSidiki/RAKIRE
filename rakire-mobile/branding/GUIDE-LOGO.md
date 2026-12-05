# Rakiré — guide d'utilisation du logo

## Fichiers
| Fichier | Usage |
|---|---|
| rakire-logo.svg / .png | Logo principal (symbole au-dessus du nom), sur fond clair |
| rakire-logo-sombre.svg / .png | Logo principal sur fond indigo |
| rakire-logo-horizontal(-sombre).svg / .png | En-têtes, bannières, signatures d'e-mail |
| rakire-symbole.svg | Symbole seul (écran de démarrage, favicon, filigrane des vidéos) |
| rakire-icone.svg / rakire-icone-1024.png | Icône de l'app (carré plein, le téléphone applique la forme) |
| rakire-play-store-512.png | Icône de la fiche Google Play |
| rakire-icone-premier-plan(-1024.png) | Premier plan de l'icône adaptative Android (fond : #1F2A5C) |
| rakire-icone-arrondie.svg | Présentations et maquettes uniquement |

Les SVG n'utilisent aucune police : le mot « rakiré » est vectorisé (Baloo 2 ExtraBold).

## Couleurs
- Latérite `#C8442A` — bulle rouge, couleur principale
- Soleil `#F2B134` — bulle jaune, actions
- Indigo `#1F2A5C` — nom, textes, fond de l'icône
- Coton `#FFF6E9` — fonds clairs, nom sur fond sombre

## Règles
- Espace libre autour du logo : au moins la hauteur d'un œil de bulle ×4 (≈ la moitié de la hauteur du « k »).
- Taille minimale : 24 px de haut pour le symbole seul, 80 px de large pour le logo avec le nom.
- Ne pas déformer, pivoter, recolorer les bulles, ajouter d'ombre ni de contour.
- Ne pas poser le logo coloré sur une photo chargée : utiliser un bandeau indigo ou coton.
- La bulle rouge sourit, la jaune fait un clin d'œil : ne pas modifier les expressions.

## Intégration Flutter
- Icônes : paquet `flutter_launcher_icons` avec `rakire-icone-1024.png`,
  `adaptive_icon_foreground: rakire-icone-premier-plan-1024.png`,
  `adaptive_icon_background: "#1F2A5C"`.
- Logo dans l'app : `flutter_svg` avec les fichiers SVG.
