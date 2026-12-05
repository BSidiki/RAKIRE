import 'package:flutter_test/flutter_test.dart';

import '../../tool/traductions.dart';

void main() {
  test('Le tableur relit guillemets, séparateurs et retours à la ligne', () {
    const csv = '''cle;aide;francais;Mooré
a;;"Un ; deux";"Yãmb ""x"""
b;;"deux
lignes";
''';
    final lignes = lireCsv(csv);
    expect(lignes, hasLength(3));
    expect(lignes[1], ['a', '', 'Un ; deux', 'Yãmb "x"']);
    expect(lignes[2], ['b', '', 'deux\nlignes', '']);
  });

  test('Un tableur à virgules est aussi accepté', () {
    expect(lireCsv('cle,francais\nx,"a, b"\n')[1], ['x', 'a, b']);
  });

  test('Les branches de pluriel ne sont pas des variables', () {
    expect(variables('{count, plural, one{abonné} =1{x} other{{count} abonnés}}'), {'count'});
    expect(variables('Envoyé au {telephone}'), {'telephone'});
  });
}
