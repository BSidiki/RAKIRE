import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:video_player/video_player.dart';

import '../../../core/format/nombres.dart';
import '../../../core/network/connection_watcher.dart';
import '../../../core/theme/app_theme.dart';
import '../../profile/presentation/profile_screen.dart';
import '../domain/video.dart';
import '../../../l10n/l10n.dart';

/// Une vidéo plein écran dans le fil, habillée selon la maquette.
///
/// Le lecteur n'est créé que lorsque la vidéo est **à l'écran** et détruit dès qu'elle en
/// sort : garder trois lecteurs vivants consommerait de la mémoire, de la batterie, et
/// surtout des données pour des vidéos que personne ne regarde.
class VideoTile extends StatefulWidget {
  const VideoTile({
    super.key,
    required this.video,
    required this.active,
    required this.connexion,
    required this.modeEconomie,
    required this.onLike,
    required this.onVisionnage,
    this.moi,
    this.onCommentaires,
    this.onPartager,
    this.onSuivre,
    this.onDefier,
    this.onHashtag,
    this.onSon,
    this.onSignaler,
    this.onEnvoyer,
    this.onCadeau,
  });

  final FeedVideo video;

  /// Vrai lorsque cette vidéo est celle que l'utilisateur regarde.
  final bool active;

  final ConnectionKind connexion;
  final bool modeEconomie;

  /// Le nom d'utilisateur connecté : pas de « + » d'abonnement sur ses propres vidéos.
  final String? moi;

  final VoidCallback onLike;
  final VoidCallback? onCommentaires;
  final VoidCallback? onPartager;
  final VoidCallback? onSuivre;
  final VoidCallback? onDefier;

  /// Un mot-dièse de la légende a été touché (sans le croisillon).
  final ValueChanged<String>? onHashtag;

  /// La ligne du son a été touchée.
  final VoidCallback? onSon;

  /// Signaler la vidéo ; `null` sur ses propres vidéos.
  final VoidCallback? onSignaler;

  /// Envoyer la vidéo à quelqu'un, en message.
  final VoidCallback? onEnvoyer;

  /// Offrir un cadeau à l'auteur ; `null` sur ses propres vidéos.
  final VoidCallback? onCadeau;

  /// Appelé quand la vidéo quitte l'écran, avec le temps réellement regardé.
  final void Function(int dureeVueMs, bool termine) onVisionnage;

  @override
  State<VideoTile> createState() => _VideoTileState();
}

class _VideoTileState extends State<VideoTile> {
  VideoPlayerController? _lecteur;
  bool _enPreparation = false;
  String? _erreur;

  /// Un par mot-dièse cliquable de la légende ; à libérer, sinon ils fuient.
  final List<TapGestureRecognizer> _reconnaisseurs = [];

  /// Ombre des textes posés sur la vidéo, comme sur la maquette : lisibles sur une image
  /// claire sans bandeau qui masquerait la scène.
  static const List<Shadow> _ombre = [
    Shadow(offset: Offset(0, 1), blurRadius: 3, color: Colors.black),
  ];

  @override
  void initState() {
    super.initState();
    if (widget.active) _preparer();
  }

  @override
  void didUpdateWidget(VideoTile ancien) {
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
    _oublierReconnaisseurs();
    super.dispose();
  }

  Future<void> _preparer() async {
    final url = widget.video.urlDeLecture(
      connexion: widget.connexion,
      modeEconomie: widget.modeEconomie,
    );
    if (url == null) {
      setState(() => _erreur = context.t.videoNotReady);
      return;
    }

    setState(() {
      _enPreparation = true;
      _erreur = null;
    });

    final lecteur = VideoPlayerController.networkUrl(Uri.parse(url));
    try {
      await lecteur.initialize();
      await lecteur.setLooping(true);
      if (!mounted || !widget.active) {
        await lecteur.dispose();
        return;
      }
      setState(() {
        _lecteur = lecteur;
        _enPreparation = false;
      });
      await lecteur.play();
    } catch (_) {
      await lecteur.dispose();
      if (mounted) {
        setState(() {
          _enPreparation = false;
          _erreur = context.t.videoPlaybackFailed;
        });
      }
    }
  }

  /// Libère le lecteur en remontant d'abord le temps regardé.
  void _liberer() {
    final lecteur = _lecteur;
    _lecteur = null;
    if (lecteur != null) {
      final vu = lecteur.value.position.inMilliseconds;
      final duree = lecteur.value.duration.inMilliseconds;
      // « Terminée » au-delà de 90 % : les dernières images passent rarement, entre le
      // geste de défilement et la fin réelle du fichier.
      widget.onVisionnage(vu, duree > 0 && vu >= duree * 0.9);
      lecteur.dispose();
    }
  }

  void _ouvrirLeProfil() {
    Navigator.of(context).push(MaterialPageRoute(
      builder: (_) => ProfileScreen(username: widget.video.author.username),
    ));
  }

  @override
  Widget build(BuildContext context) {
    final video = widget.video;
    final haut = MediaQuery.of(context).padding.top;

    return Stack(
      fit: StackFit.expand,
      children: [
        _image(video),
        if (_lecteur != null)
          Center(
            child: AspectRatio(
              aspectRatio: _lecteur!.value.aspectRatio,
              child: VideoPlayer(_lecteur!),
            ),
          ),
        if (_enPreparation) const Center(child: CircularProgressIndicator()),
        if (_erreur != null)
          Center(
            child: Padding(
              padding: const EdgeInsets.all(32),
              child: Text(_erreur!,
                  textAlign: TextAlign.center,
                  style: const TextStyle(shadows: _ombre)),
            ),
          ),
        _degrade(),
        Positioned(left: 12, top: haut + 12, child: _badgeDeQualite(video)),
        Positioned(left: 16, right: 84, bottom: 20, child: _informations(video)),
        Positioned(right: 8, bottom: 78, child: _colonneDActions(video)),
        Positioned(left: 0, right: 0, bottom: 0, child: _progression()),
      ],
    );
  }

  /// La miniature reste sous la vidéo : elle s'affiche pendant le chargement, et remplace
  /// la vidéo si la lecture échoue. Bien plus léger qu'un écran noir.
  Widget _image(FeedVideo video) {
    final url = video.thumbnailUrl;
    if (url == null) return const ColoredBox(color: Colors.black);
    return Image.network(url,
        fit: BoxFit.cover,
        errorBuilder: (_, __, ___) => const ColoredBox(color: Colors.black));
  }

  Widget _degrade() => const DecoratedBox(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.center,
            end: Alignment.bottomCenter,
            colors: [Colors.transparent, Color(0xCC000000)],
          ),
        ),
      );

  /// « Éco · 240p » quand la qualité est imposée, « Auto » sinon.
  ///
  /// La qualité affichée est celle réellement lue, pas un libellé décoratif : c'est ce qui
  /// permet à l'utilisateur de comprendre pourquoi l'image est moins fine, et combien il
  /// dépense.
  Widget _badgeDeQualite(FeedVideo video) {
    final piste = video.pisteImposee(
      connexion: widget.connexion,
      modeEconomie: widget.modeEconomie,
    );
    final texte = piste == null
        ? context.t.videoQualityAuto
        : context.t.videoQualityEco(piste.libelle);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: RakireColors.fond,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(texte,
          style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600)),
    );
  }

  Widget _informations(FeedVideo video) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        GestureDetector(
          onTap: _ouvrirLeProfil,
          child: Text('@${video.author.username}',
              style: const TextStyle(
                  fontWeight: FontWeight.w600, fontSize: 16, shadows: _ombre)),
        ),
        if (video.caption != null && video.caption!.isNotEmpty) ...[
          const SizedBox(height: 6),
          _legende(video.caption!),
        ],
        if (video.sound != null) ...[
          const SizedBox(height: 6),
          GestureDetector(
            onTap: widget.onSon,
            child: Row(
              children: [
                const Icon(Icons.music_note, size: 16, shadows: _ombre),
                const SizedBox(width: 6),
                Flexible(
                  child: Text(video.sound!.libelle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(fontSize: 13, shadows: _ombre)),
                ),
              ],
            ),
          ),
        ],
      ],
    );
  }

  /// La légende, mots-dièse en jaune comme sur la maquette.
  void _oublierReconnaisseurs() {
    for (final r in _reconnaisseurs) {
      r.dispose();
    }
    _reconnaisseurs.clear();
  }

  Widget _legende(String legende) {
    _oublierReconnaisseurs();
    final morceaux = <TextSpan>[];
    var debut = 0;
    for (final m in RegExp(r'#[\p{L}\p{N}_]+', unicode: true).allMatches(legende)) {
      if (m.start > debut) {
        morceaux.add(TextSpan(text: legende.substring(debut, m.start)));
      }
      final surTag = widget.onHashtag;
      final tag = m.group(0)!.substring(1).toLowerCase();
      TapGestureRecognizer? reconnaisseur;
      if (surTag != null) {
        reconnaisseur = TapGestureRecognizer()..onTap = () => surTag(tag);
        _reconnaisseurs.add(reconnaisseur);
      }
      morceaux.add(TextSpan(
        text: m.group(0),
        recognizer: reconnaisseur,
        style: const TextStyle(
            fontWeight: FontWeight.w600, color: RakireColors.soleil),
      ));
      debut = m.end;
    }
    if (debut < legende.length) {
      morceaux.add(TextSpan(text: legende.substring(debut)));
    }
    return Text.rich(
      TextSpan(children: morceaux),
      maxLines: 3,
      overflow: TextOverflow.ellipsis,
      style: const TextStyle(fontSize: 14, height: 1.4, shadows: _ombre),
    );
  }

  Widget _colonneDActions(FeedVideo video) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        _avatar(video),
        const SizedBox(height: 16),
        _action(
          icone: Icon(Icons.favorite,
              size: 32,
              color: video.likedByMe ? RakireColors.laterite : RakireColors.coton),
          libelle: nombreCourt(video.likeCount),
          semantique: video.likedByMe ? context.t.videoUnlike : context.t.videoLike,
          onTap: widget.onLike,
        ),
        _action(
          icone: const Icon(Icons.mode_comment, size: 30, color: RakireColors.coton),
          libelle: nombreCourt(video.commentCount),
          semantique: context.t.videoComments,
          onTap: widget.onCommentaires,
        ),
        if (widget.onCadeau != null)
          _action(
            icone: const Icon(Icons.card_giftcard, size: 30, color: RakireColors.soleil),
            libelle: context.t.giftAction,
            semantique: context.t.giftActionHint(video.author.username),
            onTap: widget.onCadeau,
          ),
        _action(
          icone: Transform.flip(
            flipX: true,
            child: const Icon(Icons.reply, size: 30, color: RakireColors.coton),
          ),
          libelle: 'WhatsApp',
          semantique: context.t.videoShareWhatsApp,
          onTap: widget.onPartager,
        ),
        _action(
          icone: SvgPicture.asset('assets/brand/rakire-symbole.svg',
              width: 34, height: 28),
          libelle: context.t.videoChallenge,
          semantique: context.t.videoChallengeHint,
          onTap: widget.onDefier,
        ),
        // « Plus » : envoyer à un ami, signaler. Discret, mais toujours là — tout contenu
        // doit pouvoir être signalé (règle 4.6) — et sans allonger la colonne.
        if (widget.onSignaler != null || widget.onEnvoyer != null)
          IconButton(
            tooltip: context.t.videoMore,
            onPressed: _plus,
            icon: const Icon(Icons.more_horiz,
                size: 28, color: RakireColors.coton, shadows: _ombre),
          ),
      ],
    );
  }

  void _plus() {
    showModalBottomSheet<void>(
      context: context,
      builder: (feuille) => SafeArea(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          if (widget.onEnvoyer != null)
            ListTile(
              leading: const Icon(Icons.send_outlined),
              title: Text(context.t.videoSendToFriend),
              onTap: () {
                Navigator.of(feuille).pop();
                widget.onEnvoyer!();
              },
            ),
          if (widget.onSignaler != null)
            ListTile(
              leading: const Icon(Icons.flag_outlined),
              title: Text(context.t.videoReport),
              onTap: () {
                Navigator.of(feuille).pop();
                widget.onSignaler!();
              },
            ),
        ]),
      ),
    );
  }

  /// L'avatar de l'auteur, avec le « + » d'abonnement tant qu'on ne le suit pas.
  Widget _avatar(FeedVideo video) {
    final auteur = video.author;
    final proposerDeSuivre = !auteur.isFollowedByMe &&
        widget.moi != null &&
        widget.moi != auteur.username &&
        widget.onSuivre != null;

    return SizedBox(
      width: 52,
      height: 60,
      child: Stack(
        alignment: Alignment.topCenter,
        children: [
          GestureDetector(
            onTap: _ouvrirLeProfil,
            child: Container(
              width: 48,
              height: 48,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: RakireColors.indigo,
                border: Border.all(color: RakireColors.coton, width: 2),
                image: auteur.avatarUrl == null
                    ? null
                    : DecorationImage(
                        image: NetworkImage(auteur.avatarUrl!), fit: BoxFit.cover),
              ),
              alignment: Alignment.center,
              child: auteur.avatarUrl != null
                  ? null
                  : Text(
                      auteur.displayName.characters.take(1).toString().toUpperCase(),
                      style: const TextStyle(
                        fontFamily: AppTheme.policeTitres,
                        fontWeight: FontWeight.w800,
                        fontSize: 20,
                        color: RakireColors.soleil,
                      ),
                    ),
            ),
          ),
          if (proposerDeSuivre)
            Positioned(
              bottom: 0,
              child: Semantics(
                button: true,
                label: context.t.videoFollow(auteur.username),
                child: GestureDetector(
                  onTap: widget.onSuivre,
                  child: Container(
                    width: 24,
                    height: 24,
                    decoration: const BoxDecoration(
                        shape: BoxShape.circle, color: RakireColors.laterite),
                    alignment: Alignment.center,
                    child: const Icon(Icons.add, size: 18, color: RakireColors.coton),
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _action({
    required Widget icone,
    required String libelle,
    required String semantique,
    VoidCallback? onTap,
  }) {
    return Semantics(
      button: true,
      label: semantique,
      child: InkResponse(
        onTap: onTap,
        radius: 32,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: SizedBox(
            width: 56,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                icone,
                const SizedBox(height: 4),
                Text(libelle,
                    style: const TextStyle(
                        fontSize: 12, fontWeight: FontWeight.w600, shadows: _ombre)),
              ],
            ),
          ),
        ),
      ),
    );
  }

  /// Fine barre d'avancement, au pied de la vidéo.
  Widget _progression() {
    final lecteur = _lecteur;
    if (lecteur == null) {
      return const SizedBox(height: 3, child: ColoredBox(color: Color(0xFF4A4A4A)));
    }
    return ValueListenableBuilder<VideoPlayerValue>(
      valueListenable: lecteur,
      builder: (context, valeur, _) {
        final total = valeur.duration.inMilliseconds;
        final part = total == 0 ? 0.0 : valeur.position.inMilliseconds / total;
        return LinearProgressIndicator(
          value: part.clamp(0.0, 1.0),
          minHeight: 3,
          backgroundColor: const Color(0xFF4A4A4A),
          color: RakireColors.coton,
        );
      },
    );
  }
}
