import '../../../core/domain/user.dart';
import '../../../core/network/connection_watcher.dart';

/// Une qualité proposée par le serveur pour une vidéo.
class Rendition {
  const Rendition({
    required this.quality,
    required this.url,
    required this.bitrateKbps,
    this.sizeBytes,
  });

  /// `Q240`, `Q480`, `Q720` — les valeurs de l'énumération `VideoQuality` du serveur.
  final String quality;
  final String url;
  final int bitrateKbps;
  final int? sizeBytes;

  /// « 240p » pour « Q240 ».
  String get libelle => '${quality.replaceFirst('Q', '')}p';

  factory Rendition.fromJson(Map<String, dynamic> json) => Rendition(
        quality: json['quality'] as String,
        url: json['url'] as String,
        bitrateKbps: (json['bitrateKbps'] as num?)?.toInt() ?? 0,
        sizeBytes: (json['sizeBytes'] as num?)?.toInt(),
      );
}

/// Le son d'une vidéo, tel qu'on l'affiche sous la légende.
class VideoSound {
  const VideoSound({required this.id, required this.title, this.ownerUsername});

  final String id;
  final String title;

  /// Le créateur du son, s'il est sur la plateforme.
  final String? ownerUsername;

  /// « Son original · kouka_bf », comme sur la maquette.
  String get libelle =>
      ownerUsername == null ? title : '$title · $ownerUsername';

  factory VideoSound.fromJson(Map<String, dynamic> json) {
    final proprietaire = json['owner'] as Map<String, dynamic>?;
    return VideoSound(
      id: json['id'] as String,
      title: json['title'] as String,
      ownerUsername: proprietaire?['username'] as String?,
    );
  }
}

/// Une vidéo du fil.
class FeedVideo {
  const FeedVideo({
    required this.id,
    required this.author,
    this.caption,
    this.durationMs,
    this.thumbnailUrl,
    this.playbackUrl,
    this.renditions = const [],
    this.cityName,
    this.hashtags = const [],
    this.viewCount = 0,
    this.likeCount = 0,
    this.commentCount = 0,
    this.shareCount = 0,
    this.likedByMe = false,
    this.sound,
    this.status,
    this.motifDeRefus,
  });

  final String id;
  final AppUser author;
  final VideoSound? sound;
  final String? caption;
  final int? durationMs;
  final String? thumbnailUrl;

  /// Playlist HLS maître : le lecteur y choisit seul la qualité selon le débit.
  final String? playbackUrl;

  final List<Rendition> renditions;
  final String? cityName;
  final List<String> hashtags;
  final int viewCount;
  final int likeCount;
  final int commentCount;
  final int shareCount;
  final bool likedByMe;

  /// Statut du traitement. Demandé seulement sur son propre profil ; `null` ailleurs, où
  /// seules des vidéos publiées arrivent.
  final String? status;

  /// Code `VideoRejectionReason`, pour l'auteur d'une vidéo refusée.
  final String? motifDeRefus;

  bool get estPubliee => status == null || status == 'PUBLISHED';
  bool get estRefusee => status == 'REJECTED';
  bool get estEnPreparation => status == 'PROCESSING' || status == 'UPLOADING';

  factory FeedVideo.fromJson(Map<String, dynamic> json) {
    final ville = json['city'] as Map<String, dynamic>?;
    return FeedVideo(
      id: json['id'] as String,
      author: AppUser.fromJson(json['author'] as Map<String, dynamic>),
      caption: json['caption'] as String?,
      durationMs: (json['durationMs'] as num?)?.toInt(),
      thumbnailUrl: json['thumbnailUrl'] as String?,
      playbackUrl: json['playbackUrl'] as String?,
      renditions: ((json['renditions'] as List?) ?? const [])
          .map((e) => Rendition.fromJson(e as Map<String, dynamic>))
          .toList(growable: false),
      cityName: ville?['name'] as String?,
      hashtags: ((json['hashtags'] as List?) ?? const [])
          .map((e) => e as String)
          .toList(growable: false),
      viewCount: (json['viewCount'] as num?)?.toInt() ?? 0,
      likeCount: (json['likeCount'] as num?)?.toInt() ?? 0,
      commentCount: (json['commentCount'] as num?)?.toInt() ?? 0,
      shareCount: (json['shareCount'] as num?)?.toInt() ?? 0,
      likedByMe: json['likedByMe'] as bool? ?? false,
      sound: json['sound'] == null
          ? null
          : VideoSound.fromJson(json['sound'] as Map<String, dynamic>),
      status: json['status'] as String?,
      motifDeRefus: json['rejectionReason'] as String?,
    );
  }

  FeedVideo copyWith({
    AppUser? author,
    int? likeCount,
    bool? likedByMe,
    int? commentCount,
    int? shareCount,
  }) =>
      FeedVideo(
        id: id,
        author: author ?? this.author,
        caption: caption,
        durationMs: durationMs,
        thumbnailUrl: thumbnailUrl,
        playbackUrl: playbackUrl,
        renditions: renditions,
        cityName: cityName,
        hashtags: hashtags,
        viewCount: viewCount,
        likeCount: likeCount ?? this.likeCount,
        commentCount: commentCount ?? this.commentCount,
        shareCount: shareCount ?? this.shareCount,
        likedByMe: likedByMe ?? this.likedByMe,
        sound: sound,
        status: status,
        motifDeRefus: motifDeRefus,
      );

  /// L'adresse à donner au lecteur, choisie selon ce que coûtent les données.
  ///
  /// La playlist HLS est meilleure sur le papier — elle s'adapte toute seule — mais elle
  /// s'adapte **au débit, pas au porte-monnaie** : sur une 4G rapide vendue au mégaoctet,
  /// elle monterait en 720p et viderait le forfait. Dès que l'utilisateur paie ses données,
  /// ou qu'il a demandé le mode économie, on impose donc la piste la plus légère.
  ///
  /// Rend `null` pour une vidéo encore en cours de traitement, qui n'a aucune piste.
  String? urlDeLecture({
    required ConnectionKind connexion,
    required bool modeEconomie,
  }) {
    final imposerLePlusLeger =
        modeEconomie || connexion == ConnectionKind.payante;

    if (imposerLePlusLeger && renditions.isNotEmpty) {
      final triees = [...renditions]
        ..sort((a, b) => a.bitrateKbps.compareTo(b.bitrateKbps));
      return triees.first.url;
    }
    return playbackUrl ?? (renditions.isEmpty ? null : renditions.first.url);
  }

  /// La piste que [urlDeLecture] retient, ou `null` quand la lecture est adaptative.
  ///
  /// Sert au badge de l'écran : il doit afficher la qualité réellement lue, pas une valeur
  /// décorative. La maquette montrait « Éco · 480p » ; en mode économie, la règle impose la
  /// piste la plus légère.
  Rendition? pisteImposee({
    required ConnectionKind connexion,
    required bool modeEconomie,
  }) {
    final imposer = modeEconomie || connexion == ConnectionKind.payante;
    if (!imposer || renditions.isEmpty) return null;
    return ([...renditions]..sort((a, b) => a.bitrateKbps.compareTo(b.bitrateKbps)))
        .first;
  }

  static const String fragment = '''
fragment VideoCard on Video {
  id
  author { ...UserBase }
  caption
  durationMs
  thumbnailUrl
  playbackUrl
  renditions { quality url bitrateKbps sizeBytes }
  city { id name }
  hashtags
  viewCount
  likeCount
  commentCount
  shareCount
  likedByMe
  sound { id title owner { username } }
}
''';
}

/// Une page du fil, telle que la rend `VideoPage`.
class VideoPage {
  const VideoPage({
    required this.items,
    required this.nextCursor,
    required this.hasMore,
  });

  final List<FeedVideo> items;
  final String? nextCursor;
  final bool hasMore;

  factory VideoPage.fromJson(Map<String, dynamic> json) => VideoPage(
        items: ((json['items'] as List?) ?? const [])
            .map((e) => FeedVideo.fromJson(e as Map<String, dynamic>))
            .toList(),
        nextCursor: json['nextCursor'] as String?,
        hasMore: json['hasMore'] as bool? ?? false,
      );
}
