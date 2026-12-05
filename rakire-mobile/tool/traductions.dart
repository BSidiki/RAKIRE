// Échange des traductions avec les traducteurs, par tableur.
//
//   dart run tool/traductions.dart exporter [traductions.csv]
//   dart run tool/traductions.dart importer traductions.csv
//
// L'export produit une ligne par texte : la clé, une aide pour le traducteur, le texte
// français, puis une colonne par langue, préremplie avec ce qui est déjà traduit. Le
// fichier s'ouvre dans Excel ou LibreOffice (point-virgule, UTF-8 avec BOM : les accents
// et les lettres ɛ, ɔ, ŋ passent).
//
// L'import ne reprend que les cellules remplies : une cellule vide laisse le texte en
// français dans l'application, jamais vide. Une traduction dont les variables ({count},
// {username}…) diffèrent du français est refusée et signalée : elle afficherait sinon
// « {count} » tel quel, ou planterait.
import 'dart:convert';
import 'dart:io';

const _dossier = 'lib/l10n';
const _langues = {'mos': 'Mooré', 'dyu': 'Dioula'};

void main(List<String> args) {
  if (args.isEmpty || !{'exporter', 'importer'}.contains(args.first)) {
    stderr.writeln('Usage : dart run tool/traductions.dart exporter|importer [fichier.csv]');
    exit(64);
  }
  final chemin = args.length > 1 ? args[1] : 'traductions.csv';
  if (args.first == 'exporter') {
    exporter(chemin);
  } else {
    exit(importer(chemin) ? 0 : 1);
  }
}

Map<String, dynamic> _lire(String langue) {
  final f = File('$_dossier/app_$langue.arb');
  if (!f.existsSync()) return {'@@locale': langue};
  return jsonDecode(f.readAsStringSync()) as Map<String, dynamic>;
}

Iterable<String> _cles(Map<String, dynamic> arb) =>
    arb.keys.where((k) => !k.startsWith('@'));

/// Les variables d'un message, hors branches de pluriel (`one{…}`, `=1{…}`).
Set<String> variables(String message) =>
    RegExp(r'(?<![\w=])\{(\w+)(?:\}|,\s*(?:plural|select|selectordinal)\b)')
        .allMatches(message)
        .map((m) => m.group(1)!)
        .toSet();

void exporter(String chemin) {
  final fr = _lire('fr');
  final autres = {for (final l in _langues.keys) l: _lire(l)};
  final lignes = <List<String>>[
    ['cle', 'aide', 'francais', ..._langues.values],
  ];
  for (final cle in _cles(fr)) {
    final meta = fr['@$cle'] as Map<String, dynamic>?;
    final message = fr[cle] as String;
    final vars = variables(message);
    final aide = [
      if (meta?['description'] case final String d) d,
      if (message.contains(RegExp(r',\s*plural,')))
        'Pluriel : garder « {${vars.first}, plural, … } » et les mots one/other/=1, '
            'traduire seulement le texte à l\'intérieur des accolades',
      if (vars.isNotEmpty) 'À recopier tel quel : ${vars.map((v) => '{$v}').join(' ')}',
    ].join('. ');
    lignes.add([
      cle,
      aide,
      fr[cle] as String,
      for (final l in _langues.keys) autres[l]![cle] as String? ?? '',
    ]);
  }
  final texte = lignes.map((l) => l.map(_cellule).join(';')).join('\r\n');
  File(chemin).writeAsStringSync('﻿$texte\r\n');
  stdout.writeln('${lignes.length - 1} textes exportés dans $chemin');
}

String _cellule(String v) =>
    RegExp(r'[;"\r\n]').hasMatch(v) ? '"${v.replaceAll('"', '""')}"' : v;

bool importer(String chemin) {
  var texte = File(chemin).readAsStringSync();
  if (texte.startsWith('﻿')) texte = texte.substring(1);
  final lignes = lireCsv(texte);
  if (lignes.isEmpty) {
    stderr.writeln('Fichier vide.');
    return false;
  }
  final entete = lignes.first;
  final iCle = entete.indexOf('cle');
  final colonnes = {
    for (final e in _langues.entries)
      if (entete.contains(e.value)) e.key: entete.indexOf(e.value),
  };
  if (iCle < 0 || colonnes.isEmpty) {
    stderr.writeln("Entête attendue : cle;aide;francais;${_langues.values.join(';')}");
    return false;
  }

  final fr = _lire('fr');
  var ok = true;
  for (final MapEntry(key: langue, value: col) in colonnes.entries) {
    final arb = <String, dynamic>{'@@locale': langue};
    var n = 0;
    for (final ligne in lignes.skip(1)) {
      if (ligne.length <= col || ligne.length <= iCle) continue;
      final cle = ligne[iCle].trim();
      final valeur = ligne[col].trim();
      if (valeur.isEmpty) continue;
      final reference = fr[cle];
      if (reference is! String) {
        stderr.writeln('$langue : clé inconnue « $cle », ignorée');
        continue;
      }
      if (!_memeEnsemble(variables(valeur), variables(reference))) {
        stderr.writeln('$langue : « $cle » refusée, variables attendues '
            '${variables(reference)}, trouvées ${variables(valeur)}');
        ok = false;
        continue;
      }
      arb[cle] = valeur;
      n++;
    }
    const encodeur = JsonEncoder.withIndent('  ');
    File('$_dossier/app_$langue.arb').writeAsStringSync('${encodeur.convert(arb)}\n');
    stdout.writeln('${_langues[langue]} : $n textes');
  }
  stdout.writeln('Puis : flutter gen-l10n && flutter test test/l10n');
  return ok;
}

bool _memeEnsemble(Set<String> a, Set<String> b) => a.length == b.length && a.containsAll(b);

/// CSV à point-virgule ou à virgule (selon l'entête), guillemets doublés, retours à la
/// ligne permis dans une cellule entre guillemets.
List<List<String>> lireCsv(String texte) {
  final premiere = texte.split('\n').first;
  final sep = premiere.contains(';') ? ';' : ',';
  final lignes = <List<String>>[];
  var ligne = <String>[];
  final cellule = StringBuffer();
  var guillemets = false;
  for (var i = 0; i < texte.length; i++) {
    final c = texte[i];
    if (guillemets) {
      if (c == '"') {
        if (i + 1 < texte.length && texte[i + 1] == '"') {
          cellule.write('"');
          i++;
        } else {
          guillemets = false;
        }
      } else {
        cellule.write(c);
      }
    } else if (c == '"') {
      guillemets = true;
    } else if (c == sep) {
      ligne.add(cellule.toString());
      cellule.clear();
    } else if (c == '\n' || c == '\r') {
      if (c == '\r' && i + 1 < texte.length && texte[i + 1] == '\n') i++;
      ligne.add(cellule.toString());
      cellule.clear();
      if (ligne.any((v) => v.isNotEmpty)) lignes.add(ligne);
      ligne = <String>[];
    } else {
      cellule.write(c);
    }
  }
  if (cellule.isNotEmpty || ligne.isNotEmpty) {
    ligne.add(cellule.toString());
    if (ligne.any((v) => v.isNotEmpty)) lignes.add(ligne);
  }
  return lignes;
}
