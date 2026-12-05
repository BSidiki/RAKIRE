import 'package:flutter/material.dart';

/// Les couleurs de Rakiré, telles que les fixe le guide du logo (branding/GUIDE-LOGO.md).
///
/// Tout écran les prend ici, jamais en valeur littérale : changer une teinte de la marque
/// doit se faire en un seul endroit.
class RakireColors {
  const RakireColors._();

  /// Bulle rouge : couleur principale (boutons, cœur aimé, bouton de création).
  static const Color laterite = Color(0xFFC8442A);

  /// Bulle jaune : les actions et ce qui attire l'œil (onglet actif, mots-dièse).
  static const Color soleil = Color(0xFFF2B134);

  /// Le nom, et le fond de l'icône.
  static const Color indigo = Color(0xFF1F2A5C);

  /// Textes sur fond sombre.
  static const Color coton = Color(0xFFFFF6E9);

  /// Fond de l'application, d'après la maquette.
  static const Color fond = Color(0xFF141414);

  /// Champs, feuilles, cartes : un cran au-dessus du fond.
  static const Color surface = Color(0xFF1F2026);

  /// Séparateurs discrets, comme la bordure de la barre du bas de la maquette.
  static const Color trait = Color(0xFF2A2A2A);
}

/// L'habillage de l'application.
///
/// Fond sombre, et pas seulement par goût : le fil occupe tout l'écran avec de la vidéo, et
/// sur les écrans OLED très répandus sur le parc Android visé, le noir consomme nettement
/// moins de batterie.
///
/// Deux polices, embarquées dans l'application : **Baloo 2** pour les titres (celle du
/// logo), **Poppins** pour le reste. Ni l'une ni l'autre ne contient les lettres propres au
/// mooré et au dioula (ɛ, ɔ, ɲ, ŋ, ʋ, ɩ, tons) : **RakireLangues**, un extrait de Noto Sans
/// de 11 Ko, les fournit en secours. Sans lui, chaque téléphone les dessinerait avec sa
/// police système, au milieu d'un mot en Poppins.
class AppTheme {
  const AppTheme._();

  static const String policeTitres = 'Baloo2';
  static const String policeTexte = 'Poppins';
  static const List<String> policesDeSecours = ['RakireLangues'];

  static ThemeData get sombre {
    final base = ThemeData.dark(useMaterial3: true);

    final textes = base.textTheme
        .apply(
          fontFamily: policeTexte,
          fontFamilyFallback: policesDeSecours,
          bodyColor: RakireColors.coton,
          displayColor: RakireColors.coton,
        )
        .copyWith(
          displaySmall: const TextStyle(
              fontFamily: policeTitres, fontFamilyFallback: policesDeSecours,
              fontWeight: FontWeight.w800,
              fontSize: 36,
              color: RakireColors.coton),
          headlineMedium: const TextStyle(
              fontFamily: policeTitres, fontFamilyFallback: policesDeSecours,
              fontWeight: FontWeight.w800,
              fontSize: 28,
              color: RakireColors.coton),
          titleLarge: const TextStyle(
              fontFamily: policeTitres, fontFamilyFallback: policesDeSecours,
              fontWeight: FontWeight.w800,
              fontSize: 22,
              color: RakireColors.coton),
        );

    return base.copyWith(
      scaffoldBackgroundColor: RakireColors.fond,
      textTheme: textes,
      colorScheme: base.colorScheme.copyWith(
        primary: RakireColors.laterite,
        onPrimary: RakireColors.coton,
        secondary: RakireColors.soleil,
        onSecondary: RakireColors.indigo,
        tertiary: RakireColors.indigo,
        surface: RakireColors.surface,
        onSurface: RakireColors.coton,
        outlineVariant: RakireColors.trait,
      ),
      appBarTheme: const AppBarTheme(
        backgroundColor: Colors.transparent,
        foregroundColor: RakireColors.coton,
        elevation: 0,
        centerTitle: true,
        titleTextStyle: TextStyle(
          fontFamily: policeTitres, fontFamilyFallback: policesDeSecours,
          fontWeight: FontWeight.w800,
          fontSize: 20,
          color: RakireColors.coton,
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          backgroundColor: RakireColors.laterite,
          foregroundColor: RakireColors.coton,
          minimumSize: const Size.fromHeight(52),
          textStyle: const TextStyle(
              fontFamily: policeTexte, fontFamilyFallback: policesDeSecours, fontWeight: FontWeight.w600, fontSize: 15),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          foregroundColor: RakireColors.coton,
          side: const BorderSide(color: RakireColors.coton, width: 1.2),
          textStyle: const TextStyle(
              fontFamily: policeTexte, fontFamilyFallback: policesDeSecours, fontWeight: FontWeight.w600, fontSize: 15),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(foregroundColor: RakireColors.soleil),
      ),
      floatingActionButtonTheme: const FloatingActionButtonThemeData(
        backgroundColor: RakireColors.laterite,
        foregroundColor: RakireColors.coton,
      ),
      progressIndicatorTheme:
          const ProgressIndicatorThemeData(color: RakireColors.soleil),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: RakireColors.surface,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide.none,
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: RakireColors.soleil, width: 1.5),
        ),
      ),
      bottomSheetTheme: const BottomSheetThemeData(
        backgroundColor: RakireColors.fond,
        dragHandleColor: RakireColors.trait,
      ),
      dividerTheme: const DividerThemeData(color: RakireColors.trait),
      snackBarTheme: const SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        backgroundColor: RakireColors.indigo,
        contentTextStyle:
            TextStyle(fontFamily: policeTexte, fontFamilyFallback: policesDeSecours, color: RakireColors.coton),
      ),
      switchTheme: SwitchThemeData(
        thumbColor: WidgetStateProperty.resolveWith((etats) =>
            etats.contains(WidgetState.selected) ? RakireColors.coton : null),
        trackColor: WidgetStateProperty.resolveWith((etats) =>
            etats.contains(WidgetState.selected) ? RakireColors.laterite : null),
      ),
    );
  }
}
