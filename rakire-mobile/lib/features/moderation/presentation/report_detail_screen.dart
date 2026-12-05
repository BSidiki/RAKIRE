import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/dates.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/widgets/demande_de_texte.dart';
import '../../events/presentation/event_detail_screen.dart';
import '../../feed/application/feed_controller.dart';
import '../../feed/domain/video.dart';
import '../../feed/presentation/video_grid.dart';
import '../../messaging/presentation/inbox_screen.dart' show Avatar;
import '../../profile/presentation/profile_screen.dart';
import '../../rakire/presentation/duel_screen.dart';
import '../domain/queue.dart';
import '../domain/report.dart';
import 'moderation_screen.dart';
import '../../../l10n/l10n.dart';

/// Un signalement : ce qui a été signalé, pourquoi, et la décision.
class ReportDetailScreen extends ConsumerStatefulWidget {
  const ReportDetailScreen({super.key, required this.signalement});

  final SignalementEnFile signalement;

  @override
  ConsumerState<ReportDetailScreen> createState() => _ReportDetailScreenState();
}

class _ReportDetailScreenState extends ConsumerState<ReportDetailScreen> {
  bool _enCours = false;

  SignalementEnFile get s => widget.signalement;

  Future<void> _trancher(Decision d) async {
    final note = await _confirmer(d);
    if (note == null || !mounted) return;
    setState(() => _enCours = true);
    final messager = ScaffoldMessenger.of(context);
    try {
      await ref.read(moderationApiProvider).trancher(s.id, d, note: note);
      // Le serveur clôt tous les signalements de la même cible : la file suit.
      if (ref.exists(fileDeModerationProvider)) {
        ref.read(fileDeModerationProvider.notifier).retirer(
            (x) => x.typeDeCible == s.typeDeCible && x.cibleId == s.cibleId);
      }
      if (!mounted) return;
      Navigator.of(context).pop();
      messager.showSnackBar(
          SnackBar(content: Text(context.t.moderationDecisionSaved(d.libelle))));
    } on ApiError catch (e) {
      if (mounted) setState(() => _enCours = false);
      messager.showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  /// La confirmation, avec la note. Rend la note (éventuellement vide), ou `null` si le
  /// modérateur renonce.
  Future<String?> _confirmer(Decision d) => demanderUnTexte(
        context,
        titre: context.t.moderationConfirmTitle(d.libelle),
        explication: d.effet,
        libelle: d.visePersonne
            ? context.t.moderationReasonRequiredLabel
            : context.t.moderationNoteOptionalLabel,
        aide: d.visePersonne ? context.t.moderationReasonHelp : null,
        obligatoire: d.visePersonne,
      );

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final a = s.apercu;
    return Scaffold(
      appBar: AppBar(title: Text(s.motif?.libelle ?? context.t.moderationReportFallbackTitle)),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        if (s.urgent)
          _Encart(
            couleur: RakireColors.laterite,
            texte: context.t.moderationChildSafetyBanner,
          ),
        if (s.typeDeCible == 'DUEL' ||
            s.motif == MotifSignalement.harcelement ||
            s.motif == MotifSignalement.haine)
          _Encart(
            couleur: RakireColors.indigo,
            texte: context.t.moderationRakireBanner,
          ),
        if (s.automatique)
          _Encart(
            couleur: RakireColors.indigo,
            texte: context.t.moderationAutomaticBanner,
          ),
        Text(
          [
            context.t.moderationReportCount(s.nombre),
            context.t.moderationOldest(ilYa(s.cree)),
            if (s.preTri != null)
              s.preTri == 'BLOCK'
                  ? context.t.moderationAnalysisBlock
                  : context.t.moderationAnalysisReview,
          ].join(' · '),
          style: texte.bodySmall,
        ),
        if (s.precisions?.isNotEmpty == true) ...[
          const SizedBox(height: 8),
          Text(context.t.moderationReportDetails, style: texte.titleSmall),
          Text(context.t.moderationQuoted(s.precisions!)),
        ],
        const SizedBox(height: 16),
        Text(context.t.moderationReportedContent, style: texte.titleSmall),
        const SizedBox(height: 8),
        _contenu(context, a),
        const SizedBox(height: 24),
        Text(context.t.moderationDecisionHeader, style: texte.titleSmall),
        const SizedBox(height: 8),
        for (final d in Decision.values)
          if (!d.visePersonne || s.visableParUneSanction)
            Padding(
              padding: const EdgeInsets.only(bottom: 8),
              child: d == Decision.aucune
                  ? OutlinedButton(
                      onPressed: _enCours ? null : () => _trancher(d), child: Text(d.libelle))
                  : FilledButton(
                      style: FilledButton.styleFrom(
                        backgroundColor:
                            d.visePersonne ? RakireColors.laterite : RakireColors.indigo,
                        foregroundColor: RakireColors.coton,
                      ),
                      onPressed: _enCours ? null : () => _trancher(d),
                      child: Text(d.libelle),
                    ),
            ),
        Text(
          context.t.moderationDecisionFootnote,
          style: texte.bodySmall,
        ),
      ]),
    );
  }

  Widget _contenu(BuildContext context, Apercu a) {
    if (!a.existe) return Text(context.t.moderationContentDeleted);
    switch (s.typeDeCible) {
      case 'DUEL':
        return OutlinedButton.icon(
          icon: const Icon(Icons.open_in_new),
          label: Text(context.t.moderationOpenDuel),
          onPressed: () => Navigator.of(context).push(
              MaterialPageRoute(builder: (_) => DuelScreen(duelId: s.cibleId))),
        );
      case 'EVENT':
        return OutlinedButton.icon(
          icon: const Icon(Icons.open_in_new),
          label: Text(context.t.moderationOpenEvent),
          onPressed: () => Navigator.of(context).push(MaterialPageRoute(
              builder: (_) => EventDetailScreen(evenementId: s.cibleId))),
        );
    }
    final auteur = a.auteur;
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      if (auteur != null)
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: Avatar(auteur, rayon: 18),
          title: Text(auteur.displayName),
          subtitle: Text('@${auteur.username}'),
          trailing: const Icon(Icons.chevron_right),
          onTap: () => Navigator.of(context).push(MaterialPageRoute(
              builder: (_) => ProfileScreen(username: auteur.username))),
        ),
      if (a.statut != null)
        Text(context.t.moderationCurrentStatus(a.statut!),
            style: Theme.of(context).textTheme.bodySmall),
      if (s.typeDeCible == 'MESSAGE')
        Text(context.t.moderationPrivateMessageNotice,
            style: Theme.of(context).textTheme.bodySmall),
      if (a.texte?.isNotEmpty == true) ...[
        const SizedBox(height: 8),
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
              color: RakireColors.surface, borderRadius: BorderRadius.circular(12)),
          child: Text(a.texte!),
        ),
      ],
      if (a.image != null) ...[
        const SizedBox(height: 8),
        ClipRRect(
          borderRadius: BorderRadius.circular(12),
          child: Image.network(a.image!,
              errorBuilder: (_, _, _) => Text(context.t.moderationImageUnavailable)),
        ),
      ],
      if (a.video != null) ...[
        const SizedBox(height: 8),
        SizedBox(
          width: 140,
          height: 248,
          child: ClipRRect(
            borderRadius: BorderRadius.circular(12),
            child: Miniature(video: a.video!, onTap: () => _lire(context, a.video!)),
          ),
        ),
      ],
    ]);
  }

  void _lire(BuildContext context, FeedVideo video) {
    final provider = NotifierProvider.autoDispose<FeedController, FeedState>(
      () => FeedController.depuis(
        (_, _, _) async => const VideoPage(items: [], nextCursor: null, hasMore: false),
        deja: FeedState(videos: [video], hasMore: false),
      ),
    );
    Navigator.of(context)
        .push(MaterialPageRoute(builder: (_) => VideosScreen(provider: provider)));
  }
}

class _Encart extends StatelessWidget {
  const _Encart({required this.couleur, required this.texte});

  final Color couleur;
  final String texte;

  @override
  Widget build(BuildContext context) => Container(
        margin: const EdgeInsets.only(bottom: 12),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: couleur.withValues(alpha: 0.2),
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: couleur),
        ),
        child: Text(texte, style: Theme.of(context).textTheme.bodySmall),
      );
}
