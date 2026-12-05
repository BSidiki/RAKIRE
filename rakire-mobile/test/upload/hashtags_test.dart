import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/features/upload/domain/hashtags.dart';

void main() {
  test('extrait les mots-diese sans le croisillon', () {
    expect(Hashtags.extraire('Bonne ambiance #ouaga #danse'),
        ['ouaga', 'danse']);
  });

  test('accepte les lettres accentuees et les langues nationales', () {
    // Le point du test : une expression limitee a [a-z0-9] amputerait « #déguerpissement »
    // en « d », et rejetterait la plupart des mots ecrits en moore ou en dioula.
    expect(Hashtags.extraire('#déguerpissement #côtedivoire'),
        ['déguerpissement', 'côtedivoire']);
  });

  test('met en minuscules et supprime les doublons', () {
    expect(Hashtags.extraire('#Ouaga #OUAGA #ouaga'), ['ouaga']);
  });

  test('ignore un croisillon seul ou suivi d un seul caractere', () {
    expect(Hashtags.extraire('# #a numero # 5'), isEmpty);
  });

  test('une legende sans mot-diese ne donne rien', () {
    expect(Hashtags.extraire('Juste une legende ordinaire'), isEmpty);
  });
}
