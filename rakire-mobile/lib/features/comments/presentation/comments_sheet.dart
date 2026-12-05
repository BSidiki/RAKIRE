import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/format/dates.dart';
import '../../auth/application/auth_controller.dart';
import '../application/comments_controller.dart';
import '../domain/comment.dart';
import '../../moderation/domain/report.dart';
import '../../moderation/presentation/report_sheet.dart';
import '../../../l10n/l10n.dart';

/// Ouvre la feuille de commentaires d'une vidéo.
Future<void> afficherCommentaires(
  BuildContext context, {
  required String videoId,
  required String auteurDeLaVideo,
}) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    showDragHandle: true,
    builder: (_) => DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.7,
      minChildSize: 0.4,
      maxChildSize: 0.95,
      builder: (context, defilement) => CommentsSheet(
        videoId: videoId,
        auteurDeLaVideo: auteurDeLaVideo,
        defilement: defilement,
      ),
    ),
  );
}

/// Les commentaires d'une vidéo, et le champ pour en écrire un.
class CommentsSheet extends ConsumerStatefulWidget {
  const CommentsSheet({
    super.key,
    required this.videoId,
    required this.auteurDeLaVideo,
    required this.defilement,
  });

  final String videoId;

  /// Nom d'utilisateur de l'auteur de la vidéo : il peut supprimer les commentaires reçus.
  final String auteurDeLaVideo;

  final ScrollController defilement;

  @override
  ConsumerState<CommentsSheet> createState() => _CommentsSheetState();
}

class _CommentsSheetState extends ConsumerState<CommentsSheet> {
  final _saisie = TextEditingController();
  final _focus = FocusNode();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      ref.read(commentsControllerProvider(widget.videoId).notifier).demarrer();
    });
    widget.defilement.addListener(_versLaFin);
  }

  @override
  void dispose() {
    widget.defilement.removeListener(_versLaFin);
    _saisie.dispose();
    _focus.dispose();
    super.dispose();
  }

  void _versLaFin() {
    final position = widget.defilement.position;
    if (position.maxScrollExtent - position.pixels < 300) {
      ref.read(commentsControllerProvider(widget.videoId).notifier).chargerLaSuite();
    }
  }

  Future<void> _envoyer() async {
    final parti = await ref
        .read(commentsControllerProvider(widget.videoId).notifier)
        .envoyer(_saisie.text);
    if (parti && mounted) {
      _saisie.clear();
      _focus.unfocus();
    }
  }

  @override
  Widget build(BuildContext context) {
    final provider = commentsControllerProvider(widget.videoId);
    final etat = ref.watch(provider);
    final controleur = ref.read(provider.notifier);
    final moi = ref.watch(authControllerProvider).value?.user.username;

    return Column(
      children: [
        Expanded(child: _liste(etat, controleur, moi)),
        if (etat.erreur != null)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
            child: Text(etat.erreur!,
                style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ),
        _saisieDeCommentaire(etat, controleur),
      ],
    );
  }

  Widget _liste(CommentsState etat, CommentsController controleur, String? moi) {
    if (etat.chargement && etat.commentaires.isEmpty) {
      return const Center(child: CircularProgressIndicator());
    }
    if (etat.commentaires.isEmpty) {
      return ListView(
        controller: widget.defilement,
        children: [
          const SizedBox(height: 64),
          const Icon(Icons.mode_comment_outlined, size: 40),
          const SizedBox(height: 12),
          Center(child: Text(context.t.commentsEmpty)),
        ],
      );
    }

    return ListView.builder(
      controller: widget.defilement,
      padding: const EdgeInsets.only(bottom: 8),
      itemCount: etat.commentaires.length + (etat.hasMore ? 1 : 0),
      itemBuilder: (context, index) {
        if (index >= etat.commentaires.length) {
          return const Padding(
            padding: EdgeInsets.all(16),
            child: Center(child: CircularProgressIndicator()),
          );
        }
        final commentaire = etat.commentaires[index];
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            _commentaire(commentaire, etat, controleur, moi),
            _filDeReponses(commentaire, etat, controleur, moi),
          ],
        );
      },
    );
  }

  Widget _filDeReponses(VideoComment parent, CommentsState etat,
      CommentsController controleur, String? moi) {
    final reponses = etat.reponses[parent.id];
    final enChargement = etat.reponsesEnChargement.contains(parent.id);

    if (reponses == null) {
      // Pas de compteur de réponses côté serveur : on propose d'ouvrir le fil, sans
      // promettre qu'il contient quelque chose.
      return Padding(
        padding: const EdgeInsets.only(left: 60),
        child: Align(
          alignment: Alignment.centerLeft,
          child: TextButton(
            onPressed: enChargement ? null : () => controleur.chargerReponses(parent.id),
            child: Text(enChargement ? context.t.commonLoading : context.t.commentsShowReplies),
          ),
        ),
      );
    }
    if (reponses.isEmpty) {
      return Padding(
        padding: const EdgeInsets.only(left: 68, bottom: 8),
        child: Text(context.t.commentsNoReplies, style: const TextStyle(fontSize: 12)),
      );
    }
    return Padding(
      padding: const EdgeInsets.only(left: 44),
      child: Column(
        children: [
          for (final r in reponses) _commentaire(r, etat, controleur, moi),
        ],
      ),
    );
  }

  Widget _commentaire(VideoComment c, CommentsState etat,
      CommentsController controleur, String? moi) {
    final peutSupprimer =
        moi != null && (moi == c.author.username || moi == widget.auteurDeLaVideo);
    final aime = etat.aimes.contains(c.id);

    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 16),
      leading: CircleAvatar(
        radius: c.estUneReponse ? 14 : 18,
        backgroundImage:
            c.author.avatarUrl == null ? null : NetworkImage(c.author.avatarUrl!),
        child: c.author.avatarUrl == null
            ? Text(c.author.displayName.characters.take(1).toString())
            : null,
      ),
      title: Text('@${c.author.username} · ${ilYa(c.createdAt)}',
          style: Theme.of(context).textTheme.bodySmall),
      subtitle: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const SizedBox(height: 2),
          Text(c.content, style: Theme.of(context).textTheme.bodyMedium),
          Row(
            children: [
              TextButton(
                onPressed: () {
                  controleur.repondre(c);
                  _focus.requestFocus();
                },
                child: Text(context.t.commentsReply),
              ),
              if (peutSupprimer)
                TextButton(
                  onPressed: () => _confirmerSuppression(controleur, c),
                  child: Text(context.t.commonDelete),
                ),
              if (moi != null && moi != c.author.username)
                TextButton(
                  onPressed: () => signaler(
                      context, CibleSignalement(TypeDeCible.commentaire, c.id)),
                  child: Text(context.t.commonReport),
                ),
            ],
          ),
        ],
      ),
      trailing: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          IconButton(
            visualDensity: VisualDensity.compact,
            // Désactivé une fois aimé : le serveur ne sait pas retirer un like de
            // commentaire, l'application ne fait pas semblant.
            onPressed: aime ? null : () => controleur.aimer(c),
            icon: Icon(aime ? Icons.favorite : Icons.favorite_border, size: 18,
                color: aime ? Theme.of(context).colorScheme.primary : null),
          ),
          Text('${c.likeCount}', style: const TextStyle(fontSize: 11)),
        ],
      ),
    );
  }

  Future<void> _confirmerSuppression(
      CommentsController controleur, VideoComment c) async {
    final confirme = await showDialog<bool>(
      context: context,
      builder: (contexte) => AlertDialog(
        title: Text(context.t.commentsDeleteConfirm),
        actions: [
          TextButton(
              onPressed: () => Navigator.of(contexte).pop(false),
              child: Text(context.t.commonCancel)),
          FilledButton(
              onPressed: () => Navigator.of(contexte).pop(true),
              child: Text(context.t.commonDelete)),
        ],
      ),
    );
    if (confirme == true) await controleur.supprimer(c);
  }

  Widget _saisieDeCommentaire(CommentsState etat, CommentsController controleur) {
    return SafeArea(
      top: false,
      child: Padding(
        padding: EdgeInsets.only(
          left: 12,
          right: 4,
          top: 4,
          bottom: 4 + MediaQuery.of(context).viewInsets.bottom,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (etat.repondreA != null)
              Row(
                children: [
                  Expanded(
                    child: Text(context.t.commentsReplyingTo(etat.repondreA!.author.username),
                        style: Theme.of(context).textTheme.bodySmall),
                  ),
                  IconButton(
                    visualDensity: VisualDensity.compact,
                    icon: const Icon(Icons.close, size: 16),
                    onPressed: controleur.annulerReponse,
                  ),
                ],
              ),
            Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _saisie,
                    focusNode: _focus,
                    enabled: !etat.envoi,
                    minLines: 1,
                    maxLines: 4,
                    inputFormatters: [
                      LengthLimitingTextInputFormatter(CommentRules.longueurMax),
                    ],
                    decoration: InputDecoration(
                      hintText: context.t.commentsHint,
                      isDense: true,
                    ),
                    onSubmitted: (_) => _envoyer(),
                  ),
                ),
                IconButton(
                  onPressed: etat.envoi ? null : _envoyer,
                  icon: etat.envoi
                      ? const SizedBox(
                          width: 18,
                          height: 18,
                          child: CircularProgressIndicator(strokeWidth: 2))
                      : const Icon(Icons.send),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
