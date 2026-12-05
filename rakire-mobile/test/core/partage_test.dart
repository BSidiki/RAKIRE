import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/share/partage.dart';

void main() {
  test('WhatsApp installe : il s ouvre, sans feuille de partage', () async {
    Uri? ouverte;
    var feuilles = 0;
    final partage = Partage(
      ouvrir: (adresse) async {
        ouverte = adresse;
        return true;
      },
      feuille: (_) async => feuilles++,
    );

    expect(await partage.versWhatsApp('Regarde ça : https://rakire.bf/v/1'), isTrue);

    expect(ouverte!.scheme, 'whatsapp');
    expect(ouverte!.queryParameters['text'], 'Regarde ça : https://rakire.bf/v/1',
        reason: 'le message doit arriver intact, accents et lien compris');
    expect(feuilles, 0);
  });

  test('WhatsApp absent : on retombe sur la feuille de partage', () async {
    String? partage;
    final p = Partage(
      ouvrir: (_) async => false,
      feuille: (texte) async => partage = texte,
    );

    expect(await p.versWhatsApp('lien'), isFalse);
    expect(partage, 'lien', reason: 'le bouton doit toujours faire quelque chose');
  });

  test('une erreur d ouverture ne fait pas echouer le partage', () async {
    var feuilles = 0;
    final p = Partage(
      ouvrir: (_) async => throw Exception('aucune application'),
      feuille: (_) async => feuilles++,
    );

    await p.versWhatsApp('lien');
    expect(feuilles, 1);
  });
}
