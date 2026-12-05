import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// Aucun texte visible n'est écrit en dur dans le code : il passerait inaperçu en
/// français et resterait en français pour tout le monde, mooré et dioula compris.
///
/// La détection vise les endroits où un texte s'affiche — `Text('…')`, `tooltip: '…'`,
/// `label: '…'`… — et ne retient qu'une chaîne qui contient encore un mot une fois les
/// interpolations retirées : `'@${user.username}'` ou `'#$tag'` passent.
void main() {
  // Arguments et paramètres qui finissent à l'écran.
  final affiche = RegExp(
    r'''(?:\bText\(|\b(?:tooltip|label|labelText|hintText|helperText|title|titre|detail|texte|libelle|semantique|message|erreur|vide|explication|aide|content|confirmer|helpText|semanticLabel)\s*:\s*|_erreur\s*=\s*|return\s+)(?:const\s+)?(['"])((?:(?!\1).)*)\1''',
  );
  final mot = RegExp(r'[A-Za-zÀ-ÿ]{3,}');
  // Exceptions assumées : noms propres et textes de debug.
  const permis = {'Rakiré', 'WhatsApp', 'Auto'};

  test('Aucun texte affiché en dur dans lib/', () {
    final fautes = <String>[];
    final fichiers = Directory('lib')
        .listSync(recursive: true)
        .whereType<File>()
        .where((f) => f.path.endsWith('.dart'))
        .where((f) => !f.path.replaceAll('\\', '/').contains('lib/l10n/'));
    for (final f in fichiers) {
      final lignes = f.readAsLinesSync();
      for (var i = 0; i < lignes.length; i++) {
        final ligne = lignes[i].trimLeft();
        if (ligne.startsWith('//')) continue;
        for (final m in affiche.allMatches(lignes[i])) {
          final brut = m.group(2)!;
          final sansInterpolation = brut
              .replaceAll(RegExp(r'\$\{[^}]*\}'), '')
              .replaceAll(RegExp(r'\$\w+'), '');
          if (permis.contains(brut) || !mot.hasMatch(sansInterpolation)) continue;
          // Chaîne coupée par un guillemet à l'intérieur d'une interpolation, ou chemin.
          if ('{'.allMatches(brut).length != '}'.allMatches(brut).length) continue;
          if (brut.contains('/')) continue;
          // Les codes serveur et identifiants (MAJUSCULES, snake_case) ne s'affichent pas.
          if (RegExp(r'^[A-Z0-9_]+$|^[a-z0-9_.\-/]+$').hasMatch(brut)) continue;
          fautes.add('${f.path}:${i + 1}  « $brut »');
        }
      }
    }
    expect(fautes, isEmpty,
        reason: 'Textes à déplacer dans lib/l10n/app_fr.arb :\n${fautes.join('\n')}');
  });
}
