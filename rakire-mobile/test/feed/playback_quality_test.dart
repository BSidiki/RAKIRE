import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/core/domain/user.dart';
import 'package:rakire/core/network/connection_watcher.dart';
import 'package:rakire/features/feed/domain/video.dart';

/// Le choix de la piste vidéo est une règle produit, pas un détail technique : sur le
/// marché visé, lire en 720p sur des données mobiles dépense l'argent de l'utilisateur.
void main() {
  const auteur = AppUser(id: 'u1', username: 'awa', displayName: 'Awa');

  FeedVideo videoAvecPistes() => const FeedVideo(
        id: 'v1',
        author: auteur,
        playbackUrl: 'https://cdn/master.m3u8',
        renditions: [
          Rendition(quality: 'Q720', url: 'https://cdn/720.m3u8', bitrateKbps: 1800),
          Rendition(quality: 'Q240', url: 'https://cdn/240.m3u8', bitrateKbps: 300),
          Rendition(quality: 'Q480', url: 'https://cdn/480.m3u8', bitrateKbps: 800),
        ],
      );

  test('en Wi-Fi sans mode économie, la playlist adaptative est utilisée', () {
    final url = videoAvecPistes().urlDeLecture(
      connexion: ConnectionKind.gratuite,
      modeEconomie: false,
    );
    expect(url, 'https://cdn/master.m3u8');
  });

  test('sur données mobiles, la piste la plus légère est imposée', () {
    // Le point du test : la playlist adaptative choisit selon le débit, pas selon le coût.
    // Une 4G rapide vendue au mégaoctet monterait en 720p.
    final url = videoAvecPistes().urlDeLecture(
      connexion: ConnectionKind.payante,
      modeEconomie: false,
    );
    expect(url, 'https://cdn/240.m3u8');
  });

  test('le mode économie impose la piste la plus légère même en Wi-Fi', () {
    final url = videoAvecPistes().urlDeLecture(
      connexion: ConnectionKind.gratuite,
      modeEconomie: true,
    );
    expect(url, 'https://cdn/240.m3u8');
  });

  test('une vidéo sans piste ni playlist ne se lit pas', () {
    const enTraitement = FeedVideo(id: 'v2', author: auteur);
    expect(
      enTraitement.urlDeLecture(
          connexion: ConnectionKind.gratuite, modeEconomie: false),
      isNull,
    );
  });

  test('sans playlist adaptative, on retombe sur une piste disponible', () {
    const sansMaster = FeedVideo(
      id: 'v3',
      author: auteur,
      renditions: [
        Rendition(quality: 'Q480', url: 'https://cdn/480.m3u8', bitrateKbps: 800),
      ],
    );
    expect(
      sansMaster.urlDeLecture(
          connexion: ConnectionKind.gratuite, modeEconomie: false),
      'https://cdn/480.m3u8',
    );
  });

  test('le badge dit la piste reellement imposee', () {
    final piste = videoAvecPistes().pisteImposee(
      connexion: ConnectionKind.payante,
      modeEconomie: false,
    );
    expect(piste!.libelle, '240p', reason: 'la plus legere, et non 480p comme la maquette');
  });

  test('sans economie, le badge dit « Auto »', () {
    expect(
      videoAvecPistes().pisteImposee(
          connexion: ConnectionKind.gratuite, modeEconomie: false),
      isNull,
    );
  });
}
