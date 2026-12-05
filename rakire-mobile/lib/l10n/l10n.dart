import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';

import 'generated/app_localizations.dart';

export 'generated/app_localizations.dart';

/// Les langues proposées dans l'application.
///
/// Le code est celui que le serveur conserve dans `Me.language` : c'est lui qui décide
/// aussi de la langue des notifications composées côté serveur.
enum Langue {
  francais('fr', 'Français'),
  moore('mos', 'Mooré'),
  dioula('dyu', 'Dioula');

  const Langue(this.code, this.nom);

  final String code;

  /// Le nom de la langue **dans cette langue** : quelqu'un qui ne lit pas le français
  /// doit pouvoir retrouver la sienne.
  final String nom;

  Locale get locale => Locale(code);

  /// La langue d'un code reçu du serveur ; le français pour un code inconnu ou absent.
  static Langue depuis(String? code) =>
      values.firstWhere((l) => l.code == code, orElse: () => francais);
}

extension TextesDuContexte on BuildContext {
  /// Les textes de l'écran, dans la langue de l'application.
  AppLocalizations get t => AppLocalizations.of(this);
}

/// Les textes courants, pour le code qui n'a pas de contexte : une erreur du serveur, une
/// règle de validation.
///
/// Tenu à jour par l'application à chaque changement de langue ([retenirLesTextes]) ; en
/// français tant qu'aucun écran n'a été construit, dans les tests notamment.
AppLocalizations get textes => _courants;
AppLocalizations _courants = lookupAppLocalizations(const Locale('fr'));

void retenirLesTextes(AppLocalizations t) => _courants = t;

/// Les traductions de Flutter lui-même — boutons des calendriers, infobulles, « Coller » —
/// n'existent ni en mooré ni en dioula. Sans secours, un calendrier ouvert en mooré ferait
/// échouer l'écran ; avec, il s'affiche en français, comme les textes non encore traduits.
const List<LocalizationsDelegate<dynamic>> delegues = [
  AppLocalizations.delegate,
  GlobalMaterialLocalizations.delegate,
  GlobalWidgetsLocalizations.delegate,
  GlobalCupertinoLocalizations.delegate,
  _EnFrancais<MaterialLocalizations>(GlobalMaterialLocalizations.delegate),
  _EnFrancais<WidgetsLocalizations>(GlobalWidgetsLocalizations.delegate),
  _EnFrancais<CupertinoLocalizations>(GlobalCupertinoLocalizations.delegate),
];

class _EnFrancais<T> extends LocalizationsDelegate<T> {
  const _EnFrancais(this.delegue);

  final LocalizationsDelegate<T> delegue;

  @override
  bool isSupported(Locale locale) =>
      !delegue.isSupported(locale) &&
      Langue.values.any((l) => l.code == locale.languageCode);

  @override
  Future<T> load(Locale locale) => delegue.load(Langue.francais.locale);

  @override
  bool shouldReload(covariant LocalizationsDelegate<T> old) => false;
}
