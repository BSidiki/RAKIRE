import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/format/nombres.dart';

void main() {
  test('les petits nombres restent entiers', () {
    expect(nombreCourt(0), '0');
    expect(nombreCourt(318), '318');
    expect(nombreCourt(999), '999');
  });

  test('les milliers en k, avec une virgule a la francaise', () {
    expect(nombreCourt(1000), '1k');
    expect(nombreCourt(1200), '1,2k');
    expect(nombreCourt(12400), '12,4k', reason: 'le chiffre de la maquette');
    expect(nombreCourt(124300), '124k', reason: 'au-dela de 100, pas de decimale');
  });

  test('on tronque, on n arrondit pas', () {
    // 999 950 arrondi donnerait « 1000k » : absurde a cote de « 1M ».
    expect(nombreCourt(999950), '999k');
    expect(nombreCourt(1290), '1,2k');
  });

  test('les millions en M', () {
    expect(nombreCourt(1000000), '1M');
    expect(nombreCourt(1250000), '1,2M');
  });
}
