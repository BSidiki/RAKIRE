import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/errors/api_error.dart';
import 'package:rakire/l10n/l10n.dart';

Map<String, dynamic> _arb(String langue) =>
    jsonDecode(File('lib/l10n/app_$langue.arb').readAsStringSync()) as Map<String, dynamic>;

Iterable<String> _cles(Map<String, dynamic> arb) => arb.keys.where((k) => !k.startsWith('@'));

/// Les noms entre accolades d'un message : `{count}`, `{telephone}`… Les branches des
/// pluriels (`=1{…}`, `one{abonné}`, `other{…}`) n'en sont pas.
Set<String> _variables(String message) =>
    RegExp(r'(?<![\w=])\{(\w+)(?:\}|,\s*(?:plural|select|selectordinal)\b)')
        .allMatches(message)
        .map((m) => m.group(1)!)
        .toSet();

void main() {
  final francais = _arb('fr');

  group('Fichiers de traduction', () {
    for (final langue in ['mos', 'dyu']) {
      test('$langue : aucune clé inconnue du français, mêmes variables', () {
        final arb = _arb(langue);
        expect(arb['@@locale'], langue);
        for (final cle in _cles(arb).where((k) => k != '@@locale')) {
          // Une clé supprimée du français et oubliée ici ne s'afficherait plus nulle part.
          expect(francais.containsKey(cle), isTrue, reason: '$langue : clé orpheline « $cle »');
          // Une variable renommée ou perdue afficherait « {count} » tel quel à l'écran.
          expect(_variables(arb[cle] as String), _variables(francais[cle] as String),
              reason: '$langue : variables différentes pour « $cle »');
        }
      });
    }

    test("Les listes gardent leur nombre d'éléments dans chaque langue", () {
      const tailles = {'dateWeekdaysShort': 7, 'dateMonthsShort': 12};
      for (final langue in ['fr', 'mos', 'dyu']) {
        final arb = _arb(langue);
        tailles.forEach((cle, n) {
          final valeur = arb[cle] as String?;
          if (valeur == null) return; // pas encore traduite : le français s'affiche
          expect(valeur.split('|'), hasLength(n), reason: '$langue : « $cle »');
        });
      }
    });

    test('Pluriels français : 0 et 1 au singulier', () {
      final fr = lookupAppLocalizations(Langue.francais.locale);
      expect(fr.profileFollowers(0), 'abonné');
      expect(fr.profileFollowers(1), 'abonné');
      expect(fr.profileFollowers(2), 'abonnés');
      expect(fr.offlineVideoCount(3), '3 vidéos');
    });

    test('Chaque texte à variable décrit ses variables', () {
      for (final cle in _cles(francais)) {
        final vars = _variables(francais[cle] as String);
        if (vars.isEmpty) continue;
        final meta = francais['@$cle'] as Map<String, dynamic>?;
        final declarees = (meta?['placeholders'] as Map<String, dynamic>?)?.keys.toSet();
        expect(declarees, vars, reason: '« $cle » : variables non déclarées');
      }
    });
  });

  group('Langue', () {
    test('un code inconnu ou absent retombe sur le français', () {
      expect(Langue.depuis('mos'), Langue.moore);
      expect(Langue.depuis('dyu'), Langue.dioula);
      expect(Langue.depuis('en'), Langue.francais);
      expect(Langue.depuis(null), Langue.francais);
    });

    test('un texte pas encore traduit reste en français, jamais vide', () {
      final moore = lookupAppLocalizations(Langue.moore.locale);
      final fr = lookupAppLocalizations(Langue.francais.locale);
      expect(moore.localeName, 'mos');
      expect(moore.otpTitle, isNotEmpty);
      expect(moore.otpResendIn(12), fr.otpResendIn(12));
    });
  });

  group('Erreurs du serveur', () {
    tearDown(() => retenirLesTextes(lookupAppLocalizations(Langue.francais.locale)));

    test('traduites par leur code, message générique pour un code inconnu', () {
      expect(ApiError('OTP_EXPIRED').message, 'Ce code a expiré. Demandez-en un nouveau.');
      expect(ApiError('CODE_VENU_DU_FUTUR').message,
          'Une erreur est survenue. Réessayez dans un instant.');
      expect(ApiError(null).message, isNotEmpty);
    });

    test('toutes les erreurs connues ont un texte propre', () {
      final generique = ApiError('CODE_VENU_DU_FUTUR').message;
      final codes = _cles(francais)
          .where((k) => k.startsWith('error') && k != 'errorFallback');
      expect(codes, isNotEmpty);
      for (final cle in codes) {
        // errorOtpExpired -> OTP_EXPIRED
        final code = cle
            .substring('error'.length)
            .replaceAllMapped(RegExp(r'(?<=.)([A-Z])'), (m) => '_${m[1]}')
            .toUpperCase();
        expect(ApiError(code).message, isNot(generique), reason: '$code non branché');
      }
    });
  });

  testWidgets('En mooré, les écrans de Flutter lui-même s\'ouvrent, en français',
      (tester) async {
    late BuildContext contexte;
    await tester.pumpWidget(MaterialApp(
      locale: Langue.moore.locale,
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: delegues,
      builder: (context, enfant) {
        retenirLesTextes(context.t);
        return enfant!;
      },
      home: Builder(builder: (context) {
        contexte = context;
        return Text(context.t.otpTitle);
      }),
    ));
    addTearDown(() => retenirLesTextes(lookupAppLocalizations(Langue.francais.locale)));

    expect(find.text('Votre code'), findsOneWidget);
    expect(textes.localeName, 'mos');

    // Un calendrier : sans traductions de secours, il échouerait faute de
    // MaterialLocalizations pour « mos ».
    showDatePicker(
      context: contexte,
      initialDate: DateTime(2000),
      firstDate: DateTime(1950),
      lastDate: DateTime(2020),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(find.text('Annuler'), findsOneWidget);
  });
}
