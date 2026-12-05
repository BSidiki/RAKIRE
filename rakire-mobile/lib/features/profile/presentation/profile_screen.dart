import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/application/feed_controller.dart';
import '../../feed/presentation/video_grid.dart';
import '../../feed/domain/video.dart';
import '../../upload/domain/upload_ticket.dart';
import '../../messaging/presentation/chat_screen.dart';
import '../../moderation/domain/report.dart';
import '../../moderation/presentation/moderation_screen.dart';
import '../../moderation/presentation/report_sheet.dart';
import '../domain/profile.dart';
import '../application/profile_controller.dart';
import '../../rankings/presentation/rankings_screen.dart';
import '../../wallet/presentation/wallet_screen.dart';
import 'settings_screen.dart';
import '../../../l10n/l10n.dart';

/// Le profil de quelqu'un : ses informations, ses vidéos, et ce qu'on peut faire avec lui.
class ProfileScreen extends ConsumerStatefulWidget {
  const ProfileScreen({super.key, required this.username});

  final String username;

  @override
  ConsumerState<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends ConsumerState<ProfileScreen> {
  final _defilement = ScrollController();

  @override
  void initState() {
    super.initState();
    // Après la première image : déclencher depuis un `build` reviendrait à modifier un
    // provider qu'un élément est en train de lire.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      ref.read(profileControllerProvider(widget.username).notifier).demarrer();
    });
    _defilement.addListener(_versLaFin);
  }

  @override
  void dispose() {
    _defilement.removeListener(_versLaFin);
    _defilement.dispose();
    super.dispose();
  }

  void _versLaFin() {
    if (!_defilement.hasClients) return;
    final reste = _defilement.position.maxScrollExtent - _defilement.offset;
    if (reste < 600) {
      ref
          .read(profileControllerProvider(widget.username).notifier)
          .chargerPlusDeVideos();
    }
  }

  @override
  Widget build(BuildContext context) {
    final provider = profileControllerProvider(widget.username);
    final etat = ref.watch(provider);
    final controleur = ref.read(provider.notifier);

    // Comparaison sur le nom d'utilisateur, seul identifiant que l'écran connaisse avant
    // d'avoir chargé le profil.
    final moi = ref.watch(authControllerProvider).value?.user.username;
    final cEstMoi = moi != null && moi == widget.username;

    return Scaffold(
      appBar: AppBar(
        title: Text('@${widget.username}'),
        actions: [
          // Visible des seuls modérateurs ; le serveur revérifie le rôle à chaque action.
          if (cEstMoi && (ref.watch(authControllerProvider).value?.estModerateur ?? false))
            IconButton(
              icon: const Icon(Icons.shield_outlined),
              tooltip: context.t.profileModeration,
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const ModerationScreen()),
              ),
            ),
          if (cEstMoi)
            IconButton(
              icon: const Icon(Icons.account_balance_wallet_outlined),
              tooltip: context.t.profileWallet,
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const WalletScreen()),
              ),
            ),
          if (cEstMoi)
            IconButton(
              icon: const Icon(Icons.emoji_events_outlined),
              tooltip: context.t.profileTopCreators,
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const RankingsScreen()),
              ),
            ),
          if (cEstMoi)
            IconButton(
              icon: const Icon(Icons.settings_outlined),
              tooltip: context.t.profileSettings,
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const SettingsScreen()),
              ),
            )
          else if (etat.profil != null)
            _menuDeBlocage(controleur, etat.profil!.user.id),
        ],
      ),
      body: _corps(etat, controleur, cEstMoi),
    );
  }

  Widget _corps(
      ProfileState etat, ProfileController controleur, bool cEstMoi) {
    if (etat.chargement && etat.profil == null) {
      return const Center(child: CircularProgressIndicator());
    }
    if (etat.introuvable) {
      return _Message(
        icone: Icons.person_off_outlined,
        texte: context.t.profileNotFound,
      );
    }
    final profil = etat.profil;
    if (profil == null) {
      return _Message(
        icone: Icons.wifi_off,
        texte: etat.erreur ?? context.t.profileUnavailable,
        action: controleur.recharger,
      );
    }

    return RefreshIndicator(
      onRefresh: controleur.recharger,
      child: CustomScrollView(
        controller: _defilement,
        slivers: [
          SliverToBoxAdapter(child: _entete(profil.user, controleur, cEstMoi)),
          if (profil.videos.isEmpty)
            SliverFillRemaining(
              hasScrollBody: false,
              child: _Message(
                icone: Icons.videocam_off_outlined,
                texte: cEstMoi
                    ? context.t.profileNoVideosMine
                    : context.t.profileNoVideos,
              ),
            )
          else
            _grille(profil),
          if (etat.chargementDesVideos)
            const SliverToBoxAdapter(
              child: Padding(
                padding: EdgeInsets.all(24),
                child: Center(child: CircularProgressIndicator()),
              ),
            ),
        ],
      ),
    );
  }

  Widget _entete(AppUser user, ProfileController controleur, bool cEstMoi) {
    return Padding(
      padding: const EdgeInsets.all(20),
      child: Column(
        children: [
          CircleAvatar(
            radius: 44,
            backgroundImage:
                user.avatarUrl == null ? null : NetworkImage(user.avatarUrl!),
            child: user.avatarUrl == null
                ? Text(user.displayName.characters.take(1).toString(),
                    style: const TextStyle(fontSize: 32))
                : null,
          ),
          const SizedBox(height: 12),
          Text(user.displayName,
              style: Theme.of(context).textTheme.titleLarge),
          if (user.cityName != null) ...[
            const SizedBox(height: 4),
            Text(user.cityName!, style: Theme.of(context).textTheme.bodySmall),
          ],
          if (user.bio != null && user.bio!.isNotEmpty) ...[
            const SizedBox(height: 12),
            Text(user.bio!, textAlign: TextAlign.center),
          ],
          const SizedBox(height: 20),
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              _compteur(user.followerCount, context.t.profileFollowers(user.followerCount)),
              const SizedBox(width: 40),
              _compteur(user.followingCount, context.t.profileFollowing(user.followingCount)),
            ],
          ),
          const SizedBox(height: 20),
          if (!cEstMoi) _boutonAbonnement(user, controleur),
          if (!cEstMoi) ...[
            const SizedBox(height: 8),
            // Le serveur dit seulement si l'on peut écrire, jamais pourquoi pas : un
            // blocage ne doit pas se deviner à la façon dont l'écran se refuse.
            if (user.canMessage)
              OutlinedButton.icon(
                onPressed: () => ouvrirConversation(context, user),
                style: OutlinedButton.styleFrom(minimumSize: const Size(220, 48)),
                icon: const Icon(Icons.chat_bubble_outline),
                label: Text(context.t.profileMessage),
              )
            else
              Text(context.t.profileMessagesUnavailable,
                  style: Theme.of(context).textTheme.bodySmall),
          ],
        ],
      ),
    );
  }

  Widget _compteur(int valeur, String libelle) {
    return Column(
      children: [
        Text('$valeur',
            style: Theme.of(context)
                .textTheme
                .titleMedium
                ?.copyWith(fontWeight: FontWeight.bold)),
        Text(libelle, style: Theme.of(context).textTheme.bodySmall),
      ],
    );
  }

  Widget _boutonAbonnement(AppUser user, ProfileController controleur) {
    if (user.isFollowedByMe) {
      return OutlinedButton(
        onPressed: controleur.basculerAbonnement,
        style: OutlinedButton.styleFrom(minimumSize: const Size(220, 48)),
        child: Text(context.t.profileFollowed),
      );
    }
    return FilledButton(
      onPressed: controleur.basculerAbonnement,
      style: FilledButton.styleFrom(minimumSize: const Size(220, 48)),
      // « Aussi » quand la personne nous suit déjà : c'est l'information utile.
      child: Text(user.followsMe ? context.t.profileFollowBack : context.t.profileFollow),
    );
  }

  Widget _menuDeBlocage(ProfileController controleur, String userId) {
    return PopupMenuButton<String>(
      onSelected: (choix) async {
        if (choix == 'signaler') {
          await signaler(context, CibleSignalement(TypeDeCible.compte, userId));
        } else if (choix == 'bloquer') {
          final confirme = await _confirmerLeBlocage();
          if (confirme) await controleur.bloquer();
        } else {
          await controleur.debloquer();
        }
      },
      itemBuilder: (_) => [
        PopupMenuItem(value: 'bloquer', child: Text(context.t.profileBlock)),
        PopupMenuItem(value: 'debloquer', child: Text(context.t.profileUnblock)),
        PopupMenuItem(value: 'signaler', child: Text(context.t.profileReport)),
      ],
    );
  }

  /// Bloquer supprime les abonnements des deux côtés : c'est irréversible d'un simple
  /// clic, donc on demande confirmation.
  Future<bool> _confirmerLeBlocage() async {
    final reponse = await showDialog<bool>(
      context: context,
      builder: (contexte) => AlertDialog(
        title: Text(context.t.profileBlockConfirm),
        content: Text(context.t.profileBlockDetail),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(contexte).pop(false),
            child: Text(context.t.commonCancel),
          ),
          FilledButton(
            onPressed: () => Navigator.of(contexte).pop(true),
            child: Text(context.t.profileBlockAction),
          ),
        ],
      ),
    );
    return reponse ?? false;
  }

  Widget _grille(Profile profil) {
    final videos = profil.videos;
    return SliverPadding(
      padding: const EdgeInsets.symmetric(horizontal: 2),
      sliver: SliverGrid(
        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: 3,
          crossAxisSpacing: 2,
          mainAxisSpacing: 2,
          childAspectRatio: 9 / 16,
        ),
        delegate: SliverChildBuilderDelegate(
          // Une miniature, jamais la vidéo elle-même : neuf lecteurs sur une grille
          // consommeraient les données de l'utilisateur sans qu'il ait rien demandé.
          (context, index) {
            final video = videos[index];
            return Miniature(
              video: video,
              etiquette: video.estRefusee
                  ? context.t.profileVideoRejected
                  : video.estEnPreparation
                      ? context.t.profileVideoProcessing
                      : null,
              onTap: () => _toucher(profil, video),
            );
          },
          childCount: videos.length,
        ),
      ),
    );
  }

  /// Une vidéo publiée s'ouvre en plein écran ; les autres disent où elles en sont.
  ///
  /// Celles-là n'apparaissent que sur son propre profil : une vidéo refusée ne le disait
  /// autrefois à personne, et disparaissait sans un mot.
  void _toucher(Profile profil, FeedVideo video) {
    if (video.estRefusee) {
      showDialog<void>(
        context: context,
        builder: (context) => AlertDialog(
          title: Text(context.t.profileVideoNotPublished),
          content: Text(VideoUploadRules.motifDeRefus(video.motifDeRefus)),
          actions: [
            TextButton(
                onPressed: () => Navigator.of(context).pop(), child: Text(context.t.commonUnderstood)),
          ],
        ),
      );
      return;
    }
    if (video.estEnPreparation) {
      ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(context.t.profileVideoProcessingSnack)));
      return;
    }
    _lire(profil, video);
  }

  /// Ouvre les vidéos publiées du profil en plein écran, sur celle qui a été touchée.
  ///
  /// La liste déjà chargée est reprise telle quelle : rien n'est retéléchargé, et la
  /// suite se charge au même curseur que la grille.
  void _lire(Profile profil, FeedVideo video) {
    final lisibles = profil.videos.where((v) => v.estPubliee).toList();
    final provider = profilFeedProvider(
      widget.username,
      FeedState(videos: lisibles, cursor: profil.cursor, hasMore: profil.hasMore),
    );
    Navigator.of(context).push(MaterialPageRoute(
        builder: (_) => VideosScreen(
            provider: provider, pageInitiale: lisibles.indexWhere((v) => v.id == video.id))));
  }
}

class _Message extends StatelessWidget {
  const _Message({required this.icone, required this.texte, this.action});

  final IconData icone;
  final String texte;
  final Future<void> Function()? action;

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
            Text(texte, textAlign: TextAlign.center),
            if (action != null) ...[
              const SizedBox(height: 24),
              FilledButton(
                onPressed: action,
                child: Text(context.t.commonRetry),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
