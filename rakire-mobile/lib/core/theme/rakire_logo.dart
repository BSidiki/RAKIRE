import 'package:flutter/material.dart';
import 'package:flutter_svg/flutter_svg.dart';

/// Le logo de Rakiré, tel que le fournit le guide (branding/GUIDE-LOGO.md).
///
/// Toujours depuis les SVG, jamais redessiné : le guide interdit de déformer, recolorer ou
/// modifier les expressions des bulles. Le nom est vectorisé dans le fichier, il ne dépend
/// d'aucune police installée.
class RakireLogo extends StatelessWidget {
  const RakireLogo.complet({super.key, this.largeur = 200})
      : _fichier = 'assets/brand/rakire-logo-sombre.svg',
        _libelle = 'Rakiré';

  const RakireLogo.horizontal({super.key, this.largeur = 160})
      : _fichier = 'assets/brand/rakire-logo-horizontal-sombre.svg',
        _libelle = 'Rakiré';

  /// Le symbole seul, sans le nom. Le guide fixe sa taille minimale à 24 px de haut.
  const RakireLogo.symbole({super.key, this.largeur = 48})
      : _fichier = 'assets/brand/rakire-symbole.svg',
        _libelle = 'Rakiré';

  final double largeur;
  final String _fichier;
  final String _libelle;

  @override
  Widget build(BuildContext context) {
    return SvgPicture.asset(
      _fichier,
      width: largeur,
      semanticsLabel: _libelle,
    );
  }
}
