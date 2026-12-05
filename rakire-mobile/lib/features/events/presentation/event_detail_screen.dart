import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/dates.dart';
import '../../../core/format/nombres.dart';
import '../../../core/providers.dart';
import '../../../core/share/partage.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/application/feed_controller.dart';
import '../../feed/domain/video.dart';
import '../../feed/presentation/video_grid.dart';
import '../../messaging/presentation/inbox_screen.dart' show Avatar;
import '../../profile/presentation/profile_screen.dart';
import '../application/events_providers.dart';
import '../domain/event.dart';
import 'events_screen.dart';
import '../../../l10n/l10n.dart';

/// La fiche d'un événement.
///
/// L'achat n'est pas proposé : un billet exige un paiement Mobile Money, et aucun opérateur
/// n'est encore branché (R37, R38). Le bouton le dit, plutôt que de mener à une erreur.
class EventDetailScreen extends ConsumerWidget {
  const EventDetailScreen({super.key, required this.evenementId});

  final String evenementId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final fiche = ref.watch(ficheEvenementProvider(evenementId));
    return Scaffold(
      body: switch (fiche) {
        AsyncData(value: null) => Scaffold(
            appBar: AppBar(),
            body: Center(child: Text(context.t.eventUnavailable)),
          ),
        AsyncData(value: final Evenement e) => _Fiche(e),
        AsyncError(:final error) => Scaffold(
            appBar: AppBar(),
            body: Center(
              child: Column(mainAxisSize: MainAxisSize.min, children: [
                Text(error is ApiError ? error.message : ApiError.reseau.message),
                const SizedBox(height: 12),
                OutlinedButton(
                    onPressed: () => ref.invalidate(ficheEvenementProvider(evenementId)),
                    child: Text(context.t.commonRetry)),
              ]),
            ),
          ),
        _ => const Center(child: CircularProgressIndicator()),
      },
    );
  }
}

class _Fiche extends ConsumerWidget {
  const _Fiche(this.e);

  final Evenement e;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final texte = Theme.of(context).textTheme;
    final moiId = ref.watch(authControllerProvider).value?.user.id;
    final organisateur = moiId == e.organisateur.id;

    return CustomScrollView(slivers: [
      SliverAppBar(
        expandedHeight: 220,
        pinned: true,
        flexibleSpace: FlexibleSpaceBar(background: Affiche(e)),
        actions: [
          if (e.statut == StatutEvenement.publie)
            IconButton(
              tooltip: context.t.eventShareWhatsApp,
              icon: const Icon(Icons.share),
              onPressed: () => const Partage().versWhatsApp(context.t
                  .eventShareMessage(e.titre, dateEtHeure(e.debut), e.lieu, e.ville)),
            ),
        ],
      ),
      SliverPadding(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 32),
        sliver: SliverList.list(children: [
          if (organisateur || e.statut != StatutEvenement.publie) ...[
            Align(alignment: Alignment.centerLeft, child: PastilleDeStatut(e.statut)),
            const SizedBox(height: 8),
          ],
          Text(e.titre,
              style: const TextStyle(
                  fontFamily: AppTheme.policeTitres, fontWeight: FontWeight.w800, fontSize: 24)),
          const SizedBox(height: 8),
          _Ligne(Icons.schedule, [
            dateEtHeure(e.debut),
            if (e.fin != null) context.t.eventEndsAt(dateEtHeure(e.fin!)),
          ].join('\n')),
          _Ligne(Icons.place_outlined, '${e.lieu}\n${e.ville}'),
          const SizedBox(height: 8),
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: Avatar(e.organisateur, rayon: 18),
            title: Text(e.organisateur.displayName),
            subtitle: Text(context.t.eventOrganizedBy(e.organisateur.username)),
            onTap: () => Navigator.of(context).push(MaterialPageRoute(
                builder: (_) => ProfileScreen(username: e.organisateur.username))),
          ),
          if (e.description?.isNotEmpty == true) ...[
            const SizedBox(height: 8),
            Text(e.description!, style: texte.bodyMedium),
          ],
          const SizedBox(height: 20),
          Text(context.t.eventTicketsHeading, style: texte.titleMedium),
          const SizedBox(height: 8),
          for (final t in e.tarifs)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(t.nom),
              subtitle: Text(t.complet
                  ? context.t.eventSoldOut
                  : context.t.eventSeatsLeft(t.restantes)),
              trailing: Text(montantXof(t.prixXof),
                  style: const TextStyle(fontWeight: FontWeight.w700)),
            ),
          const SizedBox(height: 8),
          if (e.statut == StatutEvenement.publie && !organisateur) ...[
            FilledButton(onPressed: null, child: Text(context.t.eventBuyTicket)),
            const SizedBox(height: 6),
            Text(context.t.eventSaleSoon,
                textAlign: TextAlign.center, style: texte.bodySmall),
          ],
          if (organisateur) _ActionsOrganisateur(e),
          if (e.statut == StatutEvenement.annule)
            Text(context.t.eventCancelled, style: texte.bodyMedium),
          if (e.videos.isNotEmpty) ...[
            const SizedBox(height: 24),
            Text(context.t.eventVideos, style: texte.titleMedium),
            const SizedBox(height: 8),
            SizedBox(
              height: 200,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: e.videos.length,
                separatorBuilder: (_, _) => const SizedBox(width: 6),
                itemBuilder: (context, i) => SizedBox(
                  width: 112,
                  child: Miniature(
                    video: e.videos[i],
                    onTap: () => _lire(context, e.videos, i),
                  ),
                ),
              ),
            ),
          ],
        ]),
      ),
    ]);
  }

  /// Les vidéos de promotion, en plein écran, avec les gestes habituels du fil.
  void _lire(BuildContext context, List<FeedVideo> videos, int index) {
    final provider = NotifierProvider.autoDispose<FeedController, FeedState>(
      () => FeedController.depuis(
        (_, _, _) async => const VideoPage(items: [], nextCursor: null, hasMore: false),
        deja: FeedState(videos: videos, hasMore: false),
      ),
    );
    Navigator.of(context).push(MaterialPageRoute(
        builder: (_) => VideosScreen(provider: provider, pageInitiale: index)));
  }
}

class _Ligne extends StatelessWidget {
  const _Ligne(this.icone, this.texte);

  final IconData icone;
  final String texte;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Icon(icone, size: 20, color: RakireColors.soleil),
          const SizedBox(width: 10),
          Expanded(child: Text(texte)),
        ]),
      );
}

/// Publier un brouillon, ou annuler un événement. Les deux sont sans retour : confirmation.
class _ActionsOrganisateur extends ConsumerStatefulWidget {
  const _ActionsOrganisateur(this.e);

  final Evenement e;

  @override
  ConsumerState<_ActionsOrganisateur> createState() => _ActionsOrganisateurState();
}

class _ActionsOrganisateurState extends ConsumerState<_ActionsOrganisateur> {
  bool _enCours = false;

  Future<bool> _confirmer(String titre, String texte, String bouton) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(titre),
        content: Text(texte),
        actions: [
          TextButton(
              onPressed: () => Navigator.of(c).pop(false), child: Text(context.t.commonBack)),
          FilledButton(onPressed: () => Navigator.of(c).pop(true), child: Text(bouton)),
        ],
      ),
    );
    return ok == true;
  }

  Future<void> _agir(Future<Evenement> Function() action) async {
    setState(() => _enCours = true);
    final messager = ScaffoldMessenger.of(context);
    try {
      final maj = await action();
      ref.invalidate(ficheEvenementProvider(widget.e.id));
      if (ref.exists(mesEvenementsProvider)) {
        ref.read(mesEvenementsProvider.notifier).remplacer((x) => x.id == maj.id, maj);
      }
    } on ApiError catch (e) {
      messager.showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _enCours = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = ref.read(eventsApiProvider);
    final e = widget.e;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      if (e.statut == StatutEvenement.brouillon) ...[
        Text(
          context.t.eventDraftVisibility,
          style: Theme.of(context).textTheme.bodySmall,
        ),
        const SizedBox(height: 8),
        FilledButton(
          onPressed: _enCours
              ? null
              : () async {
                  if (await _confirmer(context.t.eventPublishConfirmTitle,
                      context.t.eventPublishConfirmText, context.t.eventPublish)) {
                    await _agir(() => api.publier(e.id));
                  }
                },
          child: Text(context.t.eventPublish),
        ),
      ],
      if (e.statut == StatutEvenement.brouillon || e.statut == StatutEvenement.publie)
        TextButton(
          onPressed: _enCours
              ? null
              : () async {
                  if (await _confirmer(context.t.eventCancelConfirmTitle,
                      context.t.eventCancelConfirmText, context.t.eventCancel)) {
                    await _agir(() => api.annuler(e.id));
                  }
                },
          child: Text(context.t.eventCancel),
        ),
    ]);
  }
}
