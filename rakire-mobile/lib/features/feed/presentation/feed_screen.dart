import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/connection_watcher.dart';
import '../../../core/providers.dart';
import '../../../core/share/partage.dart';
import '../../../core/theme/app_theme.dart';
import '../../rakire/presentation/defi_sheet.dart';
import '../application/view_reporter.dart';
import '../../auth/application/auth_controller.dart';
import '../../comments/presentation/comments_sheet.dart';
import '../../profile/presentation/profile_screen.dart';
import '../../events/presentation/events_screen.dart';
import '../../messaging/presentation/envoyer_a_un_ami.dart';
import '../../gifts/domain/gift.dart';
import '../../live/presentation/lives_screen.dart';
import '../../gifts/presentation/gift_sheet.dart';
import '../../moderation/domain/report.dart';
import '../../moderation/presentation/report_sheet.dart';
import '../../offline/application/offline_controller.dart';
import '../../offline/presentation/offline_screen.dart';
import '../../search/presentation/search_screen.dart';
import '../../sounds/presentation/sound_screen.dart';
import '../application/feed_controller.dart';
import 'hashtag_screen.dart';
import 'video_tile.dart';
import '../../../l10n/l10n.dart';

/// L'écran principal : deux fils, « Pour toi » et « Abonnements ».
///
/// La création et le profil ont quitté cet écran pour la barre du bas, comme sur la
/// maquette.
class FeedScreen extends ConsumerStatefulWidget {
  const FeedScreen({super.key, this.visible = true});

  /// Faux quand un autre onglet de la barre du bas est affiché. La vidéo en cours doit
  /// alors s'arrêter : elle continuerait sinon de jouer, et de consommer des données,
  /// derrière un écran qui la cache.
  final bool visible;

  @override
  ConsumerState<FeedScreen> createState() => _FeedScreenState();
}

class _FeedScreenState extends ConsumerState<FeedScreen> {
  FeedKind _onglet = FeedKind.pourToi;

  @override
  Widget build(BuildContext context) {
    final connexion = ref.watch(connectionProvider).value ??
        ConnectionKind.payante;
    final modeEconomie =
        ref.watch(authControllerProvider).value?.dataSaver ?? false;
    final horsLigne =
        ref.watch(offlineControllerProvider.select((e) => e.videos.length));

    return Scaffold(
      extendBodyBehindAppBar: true,
      appBar: AppBar(
        automaticallyImplyLeading: false,
        title: _selecteurDOnglet(),
        actions: [
          IconButton(
            tooltip: context.t.feedLives,
            icon: const Icon(Icons.sensors),
            onPressed: () => Navigator.of(context)
                .push(MaterialPageRoute(builder: (_) => const LivesScreen())),
          ),
          IconButton(
            tooltip: context.t.feedEvents,
            icon: const Icon(Icons.event_outlined),
            onPressed: () => Navigator.of(context)
                .push(MaterialPageRoute(builder: (_) => const EventsScreen())),
          ),
          IconButton(
            tooltip: context.t.feedSearch,
            icon: const Icon(Icons.search),
            onPressed: () => Navigator.of(context)
                .push(MaterialPageRoute(builder: (_) => const SearchScreen())),
          ),
          if (!connexion.enLigne)
            IconButton(
              tooltip: context.t.feedOfflineVideos,
              onPressed: () => ouvrirHorsLigne(context),
              icon: Badge(
                isLabelVisible: horsLigne > 0,
                backgroundColor: RakireColors.soleil,
                textColor: RakireColors.indigo,
                label: Text('$horsLigne'),
                child: const Icon(Icons.cloud_off, size: 22),
              ),
            ),
        ],
      ),
      body: VideoPager(
        key: ValueKey(_onglet),
        provider: feedProviderPour(_onglet),
        ecranVide: (reessayer) => _filVide(_onglet, reessayer),
        connexion: connexion,
        modeEconomie: modeEconomie,
        visible: widget.visible,
      ),
    );
  }

  /// Un fil vide dit **pourquoi** il l'est, pas seulement qu'il l'est. « Revenez bientôt »
  /// laissait croire à un créateur que ses vidéos étaient perdues, alors qu'elles étaient
  /// en ligne : « Pour toi » exclut par principe ses propres vidéos, et « Abonnements » ne
  /// montre que les comptes suivis.
  Widget _filVide(FeedKind sorte, Future<void> Function() reessayer) {
    final moi = ref.read(authControllerProvider).value?.user.username;
    final versMonProfil = moi == null
        ? null
        : OutlinedButton.icon(
            onPressed: () => Navigator.of(context).push(MaterialPageRoute(
              builder: (_) => ProfileScreen(username: moi),
            )),
            icon: const Icon(Icons.person_outline),
            label: Text(context.t.feedSeeMyVideos),
          );

    return switch (sorte) {
      FeedKind.pourToi => MessageDeFil(
          icone: Icons.explore_outlined,
          titre: context.t.feedForYouEmptyTitle,
          detail: context.t.feedForYouEmptyDetail,
          actions: [
            if (versMonProfil != null) versMonProfil,
            TextButton(onPressed: reessayer, child: Text(context.t.commonRefresh)),
          ],
        ),
      FeedKind.abonnements => MessageDeFil(
          icone: Icons.group_outlined,
          titre: context.t.feedFollowingEmptyTitle,
          detail: context.t.feedFollowingEmptyDetail,
          actions: [
            TextButton(onPressed: reessayer, child: Text(context.t.commonRefresh)),
          ],
        ),
    };
  }

  /// « Abonnements · Pour toi », l'onglet actif souligné de jaune, comme sur la maquette.
  Widget _selecteurDOnglet() {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        for (final sorte in [FeedKind.abonnements, FeedKind.pourToi])
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 10),
            child: InkWell(
              onTap: () => setState(() => _onglet = sorte),
              child: Container(
                constraints: const BoxConstraints(minHeight: 44),
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  border: Border(
                    bottom: BorderSide(
                      color: _onglet == sorte
                          ? RakireColors.soleil
                          : Colors.transparent,
                      width: 3,
                    ),
                  ),
                ),
                child: Text(
                  switch (sorte) {
                    FeedKind.pourToi => context.t.feedForYou,
                    FeedKind.abonnements => context.t.feedFollowing,
                  },
                  style: TextStyle(
                    fontFamily: AppTheme.policeTexte,
                    fontSize: 15,
                    color: RakireColors.coton
                        .withValues(alpha: _onglet == sorte ? 1 : 0.75),
                    fontWeight:
                        _onglet == sorte ? FontWeight.w600 : FontWeight.w500,
                  ),
                ),
              ),
            ),
          ),
      ],
    );
  }
}

/// Le défilement vertical d'un fil : l'accueil, un mot-dièse, un son…
class VideoPager extends ConsumerStatefulWidget {
  const VideoPager({
    super.key,
    required this.provider,
    required this.ecranVide,
    required this.connexion,
    required this.modeEconomie,
    this.visible = true,
    this.pageInitiale = 0,
  });

  final NotifierProvider<FeedController, FeedState> provider;

  /// Ce qu'on montre quand la liste est vide, chargée et sans erreur.
  final Widget Function(Future<void> Function() reessayer) ecranVide;

  /// Ouvert depuis une grille : on commence sur la vidéo touchée.
  final int pageInitiale;
  final ConnectionKind connexion;
  final bool modeEconomie;
  final bool visible;

  @override
  ConsumerState<VideoPager> createState() => _VideoPagerState();
}

class _VideoPagerState extends ConsumerState<VideoPager> {
  late final _pages = PageController(initialPage: widget.pageInitiale);
  late int _index = widget.pageInitiale;

  /// Capturé au montage, car `ref` n'est plus interrogeable dans `dispose`.
  ViewReporter? _visionnages;

  @override
  void initState() {
    super.initState();
    // Après la première image, jamais pendant la construction : demander un chargement
    // depuis un `build` revient à modifier un provider qu'un élément est en train de lire.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _visionnages = ref.read(viewReporterProvider);
      ref.read(widget.provider.notifier).demarrer();
    });
  }

  @override
  void dispose() {
    _pages.dispose();
    // Ce qui n'a pas encore été remonté part maintenant : l'utilisateur peut fermer
    // l'application juste après.
    _visionnages?.vider();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final provider = widget.provider;
    final etat = ref.watch(provider);
    final controleur = ref.read(provider.notifier);

    if (etat.estVide) {
      return _ecranVide(etat.chargement, etat.erreur, controleur.rafraichir);
    }

    return RefreshIndicator(
      onRefresh: controleur.rafraichir,
      child: PageView.builder(
        controller: _pages,
        scrollDirection: Axis.vertical,
        itemCount: etat.videos.length,
        onPageChanged: (index) {
          setState(() => _index = index);
          // Deux vidéos avant la fin : le temps de charger sur une connexion lente.
          if (index >= etat.videos.length - 2) {
            controleur.chargerLaSuite();
          }
        },
        itemBuilder: (context, index) {
          final video = etat.videos[index];
          return VideoTile(
            key: ValueKey(video.id),
            video: video,
            active: index == _index && widget.visible,
            moi: ref.watch(authControllerProvider).value?.user.username,
            onSuivre: () => controleur.suivreAuteur(video.author.id),
            onDefier: video.author.id ==
                    ref.read(authControllerProvider).value?.user.id
                ? null
                : () => ouvrirDefi(context, video.author),
            connexion: widget.connexion,
            modeEconomie: widget.modeEconomie,
            onLike: () => controleur.basculerLike(video.id),
            onSon: video.sound == null
                ? null
                : () => Navigator.of(context).push(MaterialPageRoute(
                    builder: (_) => SoundScreen(soundId: video.sound!.id))),
            onEnvoyer: () => envoyerAUnAmi(context, video),
            onCadeau: video.author.id ==
                    ref.read(authControllerProvider).value?.user.id
                ? null
                : () => offrirUnCadeau(
                      context,
                      contexte: ContexteDuCadeau(
                          destinataireId: video.author.id, videoId: video.id),
                      destinataire: video.author.username,
                    ),
            onSignaler: video.author.id ==
                    ref.read(authControllerProvider).value?.user.id
                ? null
                : () => signaler(context, CibleSignalement(TypeDeCible.video, video.id)),
            onHashtag: (tag) => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => HashtagScreen(tag: tag))),
            onCommentaires: () => afficherCommentaires(
              context,
              videoId: video.id,
              auteurDeLaVideo: video.author.username,
            ),
            onPartager: () async {
              final lien = await controleur.lienDePartage(video.id);
              if (lien == null) return;
              // WhatsApp directement, comme l'annonce le bouton ; la feuille de partage du
              // système s'il n'est pas installé.
              await const Partage().versWhatsApp(
                textes.feedShareMessage(video.author.username, lien),
              );
            },
            onVisionnage: (dureeVueMs, termine) {
              if (dureeVueMs <= 0) return;
              _visionnages?.signaler(
                    videoId: video.id,
                    dureeVueMs: dureeVueMs,
                    termine: termine,
                  );
            },
          );
        },
      ),
    );
  }

  /// Chargement et erreur sont communs à tous les fils ; le vide est propre à chacun.
  Widget _ecranVide(bool chargement, String? erreur, Future<void> Function() reessayer) {
    if (chargement) {
      return const Center(child: CircularProgressIndicator());
    }
    if (erreur != null) {
      // Sans réseau, les vidéos préchargées sont justement faites pour ce moment.
      final horsLigne =
          ref.watch(offlineControllerProvider.select((e) => e.videos.length));
      return MessageDeFil(
        icone: Icons.wifi_off,
        titre: erreur,
        actions: [
          FilledButton(onPressed: reessayer, child: Text(context.t.commonRetry)),
          if (horsLigne > 0)
            OutlinedButton.icon(
              onPressed: () => ouvrirHorsLigne(context),
              icon: const Icon(Icons.download_done),
              label: Text(context.t.feedWatchOffline(horsLigne)),
            ),
        ],
      );
    }

    return widget.ecranVide(reessayer);
  }
}

/// Un message centré, avec un titre, une explication et des actions.
class MessageDeFil extends StatelessWidget {
  const MessageDeFil({
    super.key,
    required this.icone,
    required this.titre,
    this.detail,
    this.actions = const [],
  });

  final IconData icone;
  final String titre;
  final String? detail;
  final List<Widget> actions;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icone, size: 48),
            const SizedBox(height: 16),
            Text(titre,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.titleMedium),
            if (detail != null) ...[
              const SizedBox(height: 8),
              Text(detail!,
                  textAlign: TextAlign.center,
                  style: Theme.of(context).textTheme.bodyMedium),
            ],
            const SizedBox(height: 24),
            Wrap(
              alignment: WrapAlignment.center,
              spacing: 12,
              runSpacing: 8,
              children: actions,
            ),
          ],
        ),
      ),
    );
  }
}
