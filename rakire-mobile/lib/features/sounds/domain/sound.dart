import '../../../core/domain/user.dart';

/// Un son réutilisable : la bande son d'une vidéo publique, ou un morceau d'artiste.
class Sound {
  const Sound({
    required this.id,
    required this.title,
    required this.audioUrl,
    this.artistName,
    this.owner,
    this.durationMs = 0,
    this.useCount = 0,
    this.original = true,
  });

  final String id;
  final String title;
  final String? artistName;

  /// Le créateur du son, s'il est sur la plateforme.
  final AppUser? owner;

  /// L'extrait audio seul, sans l'image : plus léger que la vidéo, mais pas gratuit
  /// (environ 0,5 Mo pour trente secondes en local). Il ne se télécharge qu'à la demande.
  final String audioUrl;
  final int durationMs;

  /// Nombre de vidéos qui le reprennent.
  final int useCount;

  /// Extrait d'une vidéo, et non fourni par un artiste partenaire ou sous licence.
  final bool original;

  /// « Awa Konaté » pour un morceau d'artiste, « @awa » pour un son original.
  String? get auteur =>
      artistName ?? (owner == null ? null : '@${owner!.username}');

  factory Sound.fromJson(Map<String, dynamic> json) => Sound(
        id: json['id'] as String,
        title: json['title'] as String,
        artistName: json['artistName'] as String?,
        owner: json['owner'] == null
            ? null
            : AppUser.fromJson(json['owner'] as Map<String, dynamic>),
        audioUrl: json['audioUrl'] as String,
        durationMs: (json['durationMs'] as num?)?.toInt() ?? 0,
        useCount: (json['useCount'] as num?)?.toInt() ?? 0,
        original: (json['source'] as String?) != 'LICENSED' &&
            (json['source'] as String?) != 'PARTNER_ARTIST',
      );

  /// Exige [AppUser.fragment].
  static const String fragment = '''
fragment SoundCard on Sound {
  id
  title
  artistName
  owner { ...UserBase }
  audioUrl
  durationMs
  source
  useCount
}
''';
}

class SoundPage {
  const SoundPage({required this.items, this.nextCursor, this.hasMore = false});

  final List<Sound> items;
  final String? nextCursor;
  final bool hasMore;

  factory SoundPage.fromJson(Map<String, dynamic> json) => SoundPage(
        items: ((json['items'] as List?) ?? const [])
            .map((e) => Sound.fromJson(e as Map<String, dynamic>))
            .toList(),
        nextCursor: json['nextCursor'] as String?,
        hasMore: json['hasMore'] as bool? ?? false,
      );
}
