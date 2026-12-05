import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/theme/rakire_logo.dart';
import '../../feed/domain/video.dart';
import '../domain/duel.dart';
import 'choix_video.dart';
import '../../../l10n/l10n.dart';

/// Défier l'auteur d'une vidéo : choisir une alliance, puis une de mes vidéos.
///
/// Le défi n'est qu'une **invitation** : l'adversaire reste libre de refuser, et son
/// silence ne vaut pas accord (règle 4.1). La feuille le dit avant l'envoi, pour qu'on
/// sache ce qu'on déclenche.
Future<void> ouvrirDefi(BuildContext context, AppUser adversaire) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (_) => _DefiSheet(adversaire: adversaire),
  );
}

class _DefiSheet extends ConsumerStatefulWidget {
  const _DefiSheet({required this.adversaire});

  final AppUser adversaire;

  @override
  ConsumerState<_DefiSheet> createState() => _DefiSheetState();
}

class _DefiSheetState extends ConsumerState<_DefiSheet> {
  List<Alliance>? _alliances;
  String? _erreur;
  Alliance? _alliance;
  FeedVideo? _video;
  bool _envoi = false;

  @override
  void initState() {
    super.initState();
    _charger();
  }

  Future<void> _charger() async {
    setState(() => _erreur = null);
    try {
      final alliances = await ref.read(rakireApiProvider).alliances();
      if (!mounted) return;
      setState(() {
        _alliances = alliances;
        // Une seule alliance : inutile de la faire choisir.
        if (alliances.length == 1) _alliance = alliances.first;
      });
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    }
  }

  Future<void> _choisirVideo() async {
    final video = await choisirMaVideo(context, titre: context.t.duelMyChallengeVideo);
    if (video != null && mounted) setState(() => _video = video);
  }

  Future<void> _envoyer() async {
    final alliance = _alliance;
    final video = _video;
    if (alliance == null || video == null) return;
    setState(() => _envoi = true);
    final messager = ScaffoldMessenger.of(context);
    try {
      await ref.read(rakireApiProvider).defier(
            adversaireId: widget.adversaire.id,
            allianceId: alliance.id,
            videoId: video.id,
          );
      if (!mounted) return;
      Navigator.of(context).pop();
      messager.showSnackBar(SnackBar(
          content: Text(context.t.duelChallengeSent(widget.adversaire.username))));
    } on ApiError catch (e) {
      if (!mounted) return;
      setState(() => _envoi = false);
      messager.showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final alliances = _alliances;

    final Widget contenu;
    if (_erreur != null) {
      contenu = Column(mainAxisSize: MainAxisSize.min, children: [
        Text(_erreur!, textAlign: TextAlign.center),
        const SizedBox(height: 12),
        OutlinedButton(onPressed: _charger, child: Text(context.t.commonRetry)),
      ]);
    } else if (alliances == null) {
      contenu = const Padding(
        padding: EdgeInsets.all(32),
        child: Center(child: CircularProgressIndicator()),
      );
    } else if (alliances.isEmpty) {
      contenu = const CatalogueVide();
    } else {
      contenu = _formulaire(texte, alliances);
    }

    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
        child: SingleChildScrollView(child: contenu),
      ),
    );
  }

  Widget _formulaire(TextTheme texte, List<Alliance> alliances) {
    final pret = _alliance != null && _video != null && !_envoi;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(context.t.duelChallengeTitle(widget.adversaire.username), style: texte.titleLarge),
        const SizedBox(height: 16),
        Text(context.t.duelAlliance, style: texte.titleSmall),
        const SizedBox(height: 4),
        for (final a in alliances)
          RadioListTile<String>(
            value: a.id,
            groupValue: _alliance?.id,
            onChanged: _envoi ? null : (_) => setState(() => _alliance = a),
            contentPadding: EdgeInsets.zero,
            title: Text(a.titre),
            subtitle: a.description == null ? null : Text(a.description!),
          ),
        // Les sujets interdits se lisent avant de défier, pas après un signalement.
        if (_alliance?.sujetsInterdits case final interdits?) ...[
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: RakireColors.surface,
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: RakireColors.soleil.withValues(alpha: 0.6)),
            ),
            child: Text(context.t.duelOffLimits(interdits), style: texte.bodySmall),
          ),
          const SizedBox(height: 8),
        ],
        const SizedBox(height: 8),
        Text(context.t.duelMyVideo, style: texte.titleSmall),
        const SizedBox(height: 4),
        OutlinedButton.icon(
          onPressed: _envoi ? null : _choisirVideo,
          icon: Icon(_video == null ? Icons.video_library_outlined : Icons.check),
          label: Text(_video == null
              ? context.t.duelPickMyVideo
              : (_video!.caption?.isNotEmpty == true
                  ? _video!.caption!
                  : context.t.duelVideoChosen)),
        ),
        const SizedBox(height: 16),
        Text(
          context.t.duelInvitationNotice(widget.adversaire.username),
          style: texte.bodySmall,
        ),
        const SizedBox(height: 16),
        FilledButton(
          onPressed: pret ? _envoyer : null,
          child: _envoi
              ? const SizedBox(
                  width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
              : Text(context.t.duelSendChallenge),
        ),
      ],
    );
  }
}

/// Aucune alliance n'est encore reconnue : on ne peut défier personne.
///
/// Le catalogue est saisi puis validé par un comité de modérateurs locaux (R31 côté
/// serveur). Le bouton « Défier » existe parce que la maquette le place au cœur de
/// l'écran ; il dit la vérité plutôt que de mener à un formulaire qui échouerait.
class CatalogueVide extends StatelessWidget {
  const CatalogueVide({super.key});

  @override
  Widget build(BuildContext context) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        const RakireLogo.symbole(largeur: 72),
        const SizedBox(height: 16),
        Text(context.t.duelComingSoon,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 12),
        Text(
          context.t.duelComingSoonDetail,
          textAlign: TextAlign.center,
          style: Theme.of(context)
              .textTheme
              .bodyMedium
              ?.copyWith(color: RakireColors.coton.withValues(alpha: 0.85)),
        ),
      ],
    );
  }
}
