import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/features/rankings/domain/leaderboard.dart';

Map<String, dynamic> _ligne(int rang, String id, int score) => {
      'rank': rang,
      'score': score,
      'user': {'id': id, 'username': id, 'displayName': id},
    };

void main() {
  final palmares = Leaderboard.fromJson({
    'periodStart': '2026-09-21',
    'city': {'name': 'Ouagadougou'},
    'entries': [_ligne(1, 'awa', 1200), _ligne(2, 'moi', 800)],
  });

  test('lit la période, la ville et les lignes dans l’ordre', () {
    expect(palmares.debut, DateTime(2026, 9, 21));
    expect(palmares.ville, 'Ouagadougou');
    expect(palmares.entrees.map((e) => e.rang), [1, 2]);
    expect(palmares.entrees.first.score, 1200);
  });

  test('retrouve ma ligne, et rien si je n’y suis pas', () {
    expect(palmares.pour('moi')?.rang, 2);
    expect(palmares.pour('absent'), isNull);
    expect(palmares.pour(null), isNull);
  });

  test('ordinal français', () {
    expect(ordinal(1), '1er');
    expect(ordinal(2), '2e');
    expect(ordinal(11), '11e');
  });

  test('deux demandes identiques désignent le même palmarès (pas de rechargement)', () {
    const a = RequeteClassement(portee: Portee.pays, periode: Periode.mois, lieu: 'BF');
    const b = RequeteClassement(portee: Portee.pays, periode: Periode.mois, lieu: 'BF');
    const c = RequeteClassement(portee: Portee.pays, periode: Periode.semaine, lieu: 'BF');
    expect(a, b);
    expect(a.hashCode, b.hashCode);
    expect(a == c, isFalse);
  });

  test('le compte porte sa ville et son pays, pour choisir le classement', () {
    final u = AppUser.fromJson({
      'id': 'u', 'username': 'u', 'displayName': 'U',
      'city': {'id': '7', 'name': 'Bobo-Dioulasso', 'countryCode': 'BF'},
    });
    expect(u.cityId, '7');
    expect(u.cityCountryCode, 'BF');
    expect(u.copyWith(isFollowedByMe: true).cityId, '7');
  });
}
