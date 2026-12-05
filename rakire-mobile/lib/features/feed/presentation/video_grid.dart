import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/format/nombres.dart';
import '../../../core/network/connection_watcher.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../application/feed_controller.dart';
import '../domain/video.dart';
import 'feed_screen.dart';
import '../../../l10n/l10n.dart';

/// Une liste de vidéos en miniatures : un mot-dièse, un son.
///
/// Des miniatures, jamais des lecteurs : neuf vidéos jouées ensemble dépenseraient les
/// données de l'utilisateur sans qu'il ait rien demandé. Toucher une miniature ouvre la
/// liste en plein écran, sur cette vidéo, **avec le même contrôleur** — les likes donnés
/// là-bas se retrouvent ici au retour.
class GrilleDeVideos extends ConsumerStatefulWidget {
  const GrilleDeVideos({
    super.key,
    required this.provider,
    required this.vide,
    this.entete,
  });

  final NotifierProvider<FeedController, FeedState> provider;

  /// Le message d'une liste vide.
  final String vide;

  /// Posé au-dessus de la grille, et défilant avec elle.
  final Widget? entete;

  @override
  ConsumerState<GrilleDeVideos> createState() => _GrilleDeVideosState();
}

class _GrilleDeVideosState extends ConsumerState<GrilleDeVideos> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(widget.provider.notifier).demarrer();
    });
  }

  void _ouvrir(int index) => Navigator.of(context).push(MaterialPageRoute(
      builder: (_) => VideosScreen(provider: widget.provider, pageInitiale: index)));

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(widget.provider);
    final controleur = ref.read(widget.provider.notifier);
    final texte = Theme.of(context).textTheme;

    Widget? message;
    if (etat.videos.isEmpty) {
      if (etat.chargement) {
        message = const Center(child: CircularProgressIndicator());
      } else if (etat.erreur != null) {
        message = Column(mainAxisSize: MainAxisSize.min, children: [
          Text(etat.erreur!, textAlign: TextAlign.center),
          const SizedBox(height: 12),
          OutlinedButton(onPressed: controleur.rafraichir, child: Text(context.t.commonRetry)),
        ]);
      } else {
        message = Text(widget.vide, textAlign: TextAlign.center, style: texte.bodyMedium);
      }
    }

    return RefreshIndicator(
      onRefresh: controleur.rafraichir,
      child: NotificationListener<ScrollNotification>(
        onNotification: (n) {
          if (n.metrics.extentAfter < 400) controleur.chargerLaSuite();
          return false;
        },
        child: CustomScrollView(
          physics: const AlwaysScrollableScrollPhysics(),
          slivers: [
            if (widget.entete != null) SliverToBoxAdapter(child: widget.entete),
            if (message != null)
              SliverFillRemaining(
                hasScrollBody: false,
                child: Center(
                  child: Padding(padding: const EdgeInsets.all(32), child: message),
                ),
              )
            else
              SliverPadding(
                padding: const EdgeInsets.all(2),
                sliver: SliverGrid(
                  gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: 3,
                    crossAxisSpacing: 2,
                    mainAxisSpacing: 2,
                    childAspectRatio: 9 / 16,
                  ),
                  delegate: SliverChildBuilderDelegate(
                    (context, i) => Miniature(
                        video: etat.videos[i], onTap: () => _ouvrir(i)),
                    childCount: etat.videos.length,
                  ),
                ),
              ),
            if (etat.chargement && etat.videos.isNotEmpty)
              const SliverToBoxAdapter(
                child: Padding(
                  padding: EdgeInsets.all(16),
                  child: Center(child: CircularProgressIndicator()),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

/// La miniature d'une vidéo, avec son nombre de vues.
class Miniature extends StatelessWidget {
  const Miniature({super.key, required this.video, this.onTap, this.etiquette});

  final FeedVideo video;
  final VoidCallback? onTap;

  /// Posée en haut de la miniature : « En préparation », « Refusée ».
  final String? etiquette;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      button: onTap != null,
      label: context.t.gridVideoBy(video.author.username),
      child: GestureDetector(
        onTap: onTap,
        child: Stack(fit: StackFit.expand, children: [
          const ColoredBox(color: RakireColors.surface),
          if (video.thumbnailUrl != null)
            Image.network(video.thumbnailUrl!,
                fit: BoxFit.cover, errorBuilder: (_, _, _) => const SizedBox.shrink()),
          if (etiquette != null)
            Positioned(
              left: 4,
              top: 4,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                decoration: BoxDecoration(
                  color: video.estRefusee ? RakireColors.laterite : RakireColors.indigo,
                  borderRadius: BorderRadius.circular(6),
                ),
                child: Text(etiquette!,
                    style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w600)),
              ),
            ),
          Positioned(
            left: 4,
            bottom: 4,
            child: Row(children: [
              const Icon(Icons.play_arrow, size: 14),
              const SizedBox(width: 2),
              Text(nombreCourt(video.viewCount), style: const TextStyle(fontSize: 11)),
            ]),
          ),
        ]),
      ),
    );
  }
}

/// Une liste de vidéos en plein écran, ouverte depuis une grille.
class VideosScreen extends ConsumerWidget {
  const VideosScreen({super.key, required this.provider, this.pageInitiale = 0});

  final NotifierProvider<FeedController, FeedState> provider;
  final int pageInitiale;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final connexion = ref.watch(connectionProvider).value ?? ConnectionKind.payante;
    final modeEconomie = ref.watch(authControllerProvider).value?.dataSaver ?? false;
    return Scaffold(
      extendBodyBehindAppBar: true,
      appBar: AppBar(backgroundColor: Colors.transparent, elevation: 0),
      body: VideoPager(
        provider: provider,
        pageInitiale: pageInitiale,
        connexion: connexion,
        modeEconomie: modeEconomie,
        ecranVide: (_) => MessageDeFil(
            icone: Icons.videocam_off_outlined, titre: context.t.gridNoMoreVideos),
      ),
    );
  }
}
