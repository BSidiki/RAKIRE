import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../application/rakire_controllers.dart';
import '../domain/duel.dart';
import 'choix_video.dart';
import '../../../l10n/l10n.dart';

/// Répondre à un défi, ou le refuser.
///
/// Accepter n'est pas un simple bouton : il faut engager **sa propre vidéo**. Le
/// consentement se matérialise par un acte, comme l'exige le serveur (règle 4.1). Refuser
/// est définitif et ne demande aucune justification.
class ActionsInvitation extends ConsumerStatefulWidget {
  const ActionsInvitation({
    super.key,
    required this.duel,
    this.apresAcceptation,
    this.apresRefus,
  });

  final Duel duel;
  final void Function(Duel accepte)? apresAcceptation;
  final VoidCallback? apresRefus;

  @override
  ConsumerState<ActionsInvitation> createState() => _ActionsInvitationState();
}

class _ActionsInvitationState extends ConsumerState<ActionsInvitation> {
  bool _enCours = false;

  /// L'onglet Rakiré, s'il est ouvert, relit ses listes.
  void _prevenirLOnglet() {
    if (ref.exists(rakireHubProvider)) {
      ref.read(rakireHubProvider.notifier).rafraichir();
    }
  }

  Future<void> _repondre() async {
    final video = await choisirMaVideo(context, titre: context.t.duelMyResponseVideo);
    if (video == null || !mounted) return;
    setState(() => _enCours = true);
    final messager = ScaffoldMessenger.of(context);
    try {
      final duel = await ref.read(rakireApiProvider).accepter(widget.duel.id, video.id);
      _prevenirLOnglet();
      if (!mounted) return;
      setState(() => _enCours = false);
      messager.showSnackBar(SnackBar(content: Text(context.t.duelAccepted)));
      widget.apresAcceptation?.call(duel);
    } on ApiError catch (e) {
      if (!mounted) return;
      setState(() => _enCours = false);
      messager.showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  Future<void> _refuser() async {
    final confirme = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(context.t.duelDeclineTitle),
        content: Text(context.t.duelDeclineDetail),
        actions: [
          TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: Text(context.t.commonCancel)),
          TextButton(
              onPressed: () => Navigator.of(context).pop(true),
              child: Text(context.t.duelDecline)),
        ],
      ),
    );
    if (confirme != true || !mounted) return;
    setState(() => _enCours = true);
    final messager = ScaffoldMessenger.of(context);
    try {
      await ref.read(rakireApiProvider).refuser(widget.duel.id);
      _prevenirLOnglet();
      if (!mounted) return;
      setState(() => _enCours = false);
      widget.apresRefus?.call();
    } on ApiError catch (e) {
      if (!mounted) return;
      setState(() => _enCours = false);
      messager.showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  @override
  Widget build(BuildContext context) {
    return Row(children: [
      Expanded(
        child: SizedBox(
          height: 48,
          child: OutlinedButton(
            onPressed: _enCours ? null : _refuser,
            child: Text(context.t.duelDecline),
          ),
        ),
      ),
      const SizedBox(width: 10),
      Expanded(
        child: SizedBox(
          height: 48,
          child: FilledButton(
            style: FilledButton.styleFrom(
              backgroundColor: RakireColors.laterite,
              foregroundColor: RakireColors.coton,
            ),
            onPressed: _enCours ? null : _repondre,
            child: _enCours
                ? const SizedBox(
                    width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
                : Text(context.t.duelAccept),
          ),
        ),
      ),
    ]);
  }
}
