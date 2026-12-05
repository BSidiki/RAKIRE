import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../feed/domain/video.dart';
import '../../search/application/search_controller.dart'
    show delaiDeRechercheProvider, longueurMinimale;
import '../application/messaging_controllers.dart';
import '../domain/messaging.dart';
import 'inbox_screen.dart';
import '../../../l10n/l10n.dart';

/// Envoie une vidéo à quelqu'un, dans Rakiré.
///
/// Les conversations récentes d'abord — c'est presque toujours à elles qu'on envoie —,
/// puis une recherche parmi les comptes. Le serveur décide seul si l'on peut écrire à la
/// personne choisie, et le refus est dit sans motif.
Future<void> envoyerAUnAmi(BuildContext context, FeedVideo video) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (_) => FractionallySizedBox(
      heightFactor: 0.75,
      child: _ChoixDuDestinataire(video: video),
    ),
  );
}

class _ChoixDuDestinataire extends ConsumerStatefulWidget {
  const _ChoixDuDestinataire({required this.video});

  final FeedVideo video;

  @override
  ConsumerState<_ChoixDuDestinataire> createState() => _ChoixDuDestinataireState();
}

class _ChoixDuDestinataireState extends ConsumerState<_ChoixDuDestinataire> {
  Timer? _attente;
  String _requete = '';
  List<AppUser>? _trouves;
  final Set<String> _envoisEnCours = {};

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(conversationsProvider.notifier).ouvrir();
    });
  }

  @override
  void dispose() {
    _attente?.cancel();
    super.dispose();
  }

  void _chercher(String texte) {
    _attente?.cancel();
    setState(() {
      _requete = texte.trim();
      _trouves = null;
    });
    if (_requete.length < longueurMinimale) return;
    _attente = Timer(ref.read(delaiDeRechercheProvider), () async {
      final demande = _requete;
      try {
        final page = await ref.read(searchApiProvider).comptes(demande);
        if (mounted && demande == _requete) setState(() => _trouves = page.items);
      } on ApiError {
        if (mounted && demande == _requete) setState(() => _trouves = const []);
      }
    });
  }

  Future<void> _envoyer(AppUser a) async {
    setState(() => _envoisEnCours.add(a.id));
    final messager = ScaffoldMessenger.of(context);
    // Tient la conversation en vie le temps de l'envoi : elle n'est ouverte nulle part.
    final abonnement = ref.listenManual(chatProvider(a.id), (_, _) {});
    try {
      final controleur = ref.read(chatProvider(a.id).notifier);
      await controleur.partagerVideo(widget.video, a);
      final dernier = ref.read(chatProvider(a.id)).messages.firstOrNull;
      final reussi = dernier != null && dernier.etat == EtatDEnvoi.envoye;
      if (!mounted) return;
      if (reussi) {
        Navigator.of(context).pop();
        messager.showSnackBar(SnackBar(content: Text(context.t.messagingVideoSentTo(a.username))));
      } else {
        setState(() => _envoisEnCours.remove(a.id));
        final impossible = ref.read(chatProvider(a.id)).ecritureImpossible;
        messager.showSnackBar(SnackBar(
            content: Text(impossible
                ? context.t.messagingCannotWriteTo(a.username)
                : context.t.messagingVideoSendFailed)));
      }
    } finally {
      abonnement.close();
    }
  }

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final recents = ref.watch(conversationsProvider).items.map((c) => c.autre).toList();
    final personnes = _requete.length >= longueurMinimale ? (_trouves ?? const []) : recents;

    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(20, 0, 20, 8),
        child: Text(context.t.messagingSendToTitle, style: texte.titleLarge),
      ),
      Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16),
        child: TextField(
          onChanged: _chercher,
          decoration: InputDecoration(
            prefixIcon: const Icon(Icons.search),
            hintText: context.t.messagingSearchAccount,
          ),
        ),
      ),
      if (_requete.length < longueurMinimale && recents.isNotEmpty)
        Padding(
          padding: const EdgeInsets.fromLTRB(20, 12, 20, 4),
          child: Text(context.t.messagingRecentConversations, style: texte.titleSmall),
        ),
      Expanded(
        child: _requete.length >= longueurMinimale && _trouves == null
            ? const Center(child: CircularProgressIndicator())
            : personnes.isEmpty
                ? Center(
                    child: Padding(
                      padding: const EdgeInsets.all(24),
                      child: Text(
                        _requete.length >= longueurMinimale
                            ? context.t.messagingNoAccountFound
                            : context.t.messagingSearchPrompt,
                        textAlign: TextAlign.center,
                      ),
                    ),
                  )
                : ListView(children: [
                    for (final p in personnes)
                      ListTile(
                        leading: Avatar(p),
                        title: Text(p.displayName),
                        subtitle: Text('@${p.username}'),
                        trailing: _envoisEnCours.contains(p.id)
                            ? const SizedBox(
                                width: 20,
                                height: 20,
                                child: CircularProgressIndicator(strokeWidth: 2))
                            : FilledButton(
                                onPressed: () => _envoyer(p), child: Text(context.t.chatSend)),
                      ),
                  ]),
      ),
    ]);
  }
}
