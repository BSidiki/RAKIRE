import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:video_player/video_player.dart';

import '../../../core/theme/app_theme.dart';
import '../application/offline_controller.dart';
import '../data/offline_store.dart';
import '../domain/offline_video.dart';
import '../../../l10n/l10n.dart';

/// Ouvre les vidéos préchargées, s'il y en a.
void ouvrirHorsLigne(BuildContext context) => Navigator.of(context)
    .push(MaterialPageRoute(builder: (_) => const OfflineScreen()));

/// Les vidéos préchargées, lues sans réseau.
///
/// Un habillage réduit : auteur et légende. J'aime, commentaires, partage et abonnement
/// exigent le serveur ; les montrer pour qu'ils échouent au toucher serait pire que de
/// ne pas les montrer.
class OfflineScreen extends ConsumerStatefulWidget {
  const OfflineScreen({super.key});

  @override
  ConsumerState<OfflineScreen> createState() => _OfflineScreenState();
}

class _OfflineScreenState extends ConsumerState<OfflineScreen> {
  int _index = 0;

  @override
  Widget build(BuildContext context) {
    final videos = ref.watch(offlineControllerProvider.select((e) => e.videos));
    final store = ref.watch(offlineStoreProvider).value;

    return Scaffold(
      extendBodyBehindAppBar: true,
      appBar: AppBar(
        backgroundColor: Colors.transparent,
        elevation: 0,
        title: Text(context.t.offlineTitle),
      ),
      body: videos.isEmpty || store == null
          ? Center(
              child: Padding(
                padding: const EdgeInsets.all(32),
                child: Text(
                  context.t.offlineEmpty,
                  textAlign: TextAlign.center,
                ),
              ),
            )
          : PageView.builder(
              scrollDirection: Axis.vertical,
              itemCount: videos.length,
              onPageChanged: (i) => setState(() => _index = i),
              itemBuilder: (context, i) => _TuileHorsLigne(
                key: ValueKey(videos[i].id),
                video: videos[i],
                store: store,
                active: i == _index,
              ),
            ),
    );
  }
}

class _TuileHorsLigne extends ConsumerStatefulWidget {
  const _TuileHorsLigne({
    super.key,
    required this.video,
    required this.store,
    required this.active,
  });

  final OfflineVideo video;
  final OfflineStore store;
  final bool active;

  @override
  ConsumerState<_TuileHorsLigne> createState() => _TuileHorsLigneState();
}

class _TuileHorsLigneState extends ConsumerState<_TuileHorsLigne> {
  VideoPlayerController? _lecteur;
  bool _echec = false;

  /// Capturé à la création : `ref` n'est plus utilisable dans `dispose`.
  late final OfflineController _controleur = ref.read(offlineControllerProvider.notifier);

  @override
  void initState() {
    super.initState();
    if (widget.active) _preparer();
  }

  @override
  void didUpdateWidget(_TuileHorsLigne ancien) {
    super.didUpdateWidget(ancien);
    if (widget.active && !ancien.active) {
      _preparer();
    } else if (!widget.active && ancien.active) {
      _liberer();
    }
  }

  @override
  void dispose() {
    _liberer();
    super.dispose();
  }

  Future<void> _preparer() async {
    final lecteur =
        VideoPlayerController.file(widget.store.fichier(widget.video.fichier));
    try {
      await lecteur.initialize();
      await lecteur.setLooping(true);
      if (!mounted || !widget.active) {
        await lecteur.dispose();
        return;
      }
      setState(() => _lecteur = lecteur);
      await lecteur.play();
    } catch (_) {
      await lecteur.dispose();
      if (mounted) setState(() => _echec = true);
    }
  }

  /// Libère le lecteur en gardant le visionnage, qui partira au retour du réseau.
  void _liberer() {
    final lecteur = _lecteur;
    _lecteur = null;
    if (lecteur == null) return;
    final vu = lecteur.value.position.inMilliseconds;
    final duree = lecteur.value.duration.inMilliseconds;
    _controleur.signalerVue(
      videoId: widget.video.id,
      dureeVueMs: vu,
      termine: duree > 0 && vu >= duree * 0.9,
    );
    lecteur.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final video = widget.video.video;
    final lecteur = _lecteur;
    final miniature = widget.video.miniature;
    const ombre = [Shadow(offset: Offset(0, 1), blurRadius: 3, color: Colors.black)];

    return GestureDetector(
      onTap: () {
        final l = _lecteur;
        if (l == null) return;
        setState(() => l.value.isPlaying ? l.pause() : l.play());
      },
      child: Stack(fit: StackFit.expand, children: [
        const ColoredBox(color: Colors.black),
        if (lecteur == null && miniature != null)
          Image.file(widget.store.fichier(miniature),
              fit: BoxFit.cover, errorBuilder: (_, _, _) => const SizedBox.shrink()),
        if (lecteur != null)
          FittedBox(
            fit: BoxFit.cover,
            clipBehavior: Clip.hardEdge,
            child: SizedBox(
              width: lecteur.value.size.width,
              height: lecteur.value.size.height,
              child: VideoPlayer(lecteur),
            ),
          ),
        if (_echec)
          Center(child: Text(context.t.offlineUnplayable))
        else if (lecteur != null && !lecteur.value.isPlaying)
          const Center(child: Icon(Icons.play_arrow, size: 72, color: Color(0xCCFFF6E9))),
        Positioned(
          left: 16,
          right: 16,
          bottom: 24 + MediaQuery.paddingOf(context).bottom,
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              decoration: BoxDecoration(
                  color: RakireColors.fond, borderRadius: BorderRadius.circular(999)),
              child: Text(context.t.offlineTitle,
                  style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600)),
            ),
            const SizedBox(height: 8),
            Text('@${video.author.username}',
                style: const TextStyle(
                    fontWeight: FontWeight.w600, fontSize: 16, shadows: ombre)),
            if (video.caption?.isNotEmpty == true) ...[
              const SizedBox(height: 6),
              Text(video.caption!,
                  maxLines: 3,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 14, shadows: ombre)),
            ],
          ]),
        ),
      ]),
    );
  }
}
