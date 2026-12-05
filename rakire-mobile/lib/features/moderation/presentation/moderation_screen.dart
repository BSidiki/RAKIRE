import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/application/liste_paginee.dart';
import '../../../core/format/dates.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../domain/queue.dart';
import 'alliances_screen.dart';
import 'report_detail_screen.dart';
import '../../../l10n/l10n.dart';

/// La file des signalements, dans l'ordre du serveur : la mise en danger d'un enfant
/// d'abord, puis le plus ancien.
final fileDeModerationProvider = NotifierProvider.autoDispose<
    ListeController<SignalementEnFile>, ListeState<SignalementEnFile>>(
  () => ListeController<SignalementEnFile>(
      (ref, apres) => ref.read(moderationApiProvider).file(apres: apres)),
);

/// L'espace des modérateurs : les signalements, et le catalogue des alliances.
///
/// L'entrée n'apparaît qu'aux modérateurs, mais ce n'est qu'un confort : le serveur
/// revérifie le rôle, en base, à chaque lecture de la file et à chaque décision.
class ModerationScreen extends StatelessWidget {
  const ModerationScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(context.t.moderationTitle),
          bottom: TabBar(
            indicatorColor: RakireColors.soleil,
            tabs: [
              Tab(text: context.t.moderationTabReports),
              Tab(text: context.t.moderationTabAlliances),
            ],
          ),
        ),
        body: const TabBarView(children: [_File(), AlliancesPanel()]),
      ),
    );
  }
}

class _File extends ConsumerStatefulWidget {
  const _File();

  @override
  ConsumerState<_File> createState() => _FileState();
}

class _FileState extends ConsumerState<_File> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(fileDeModerationProvider.notifier).demarrer();
    });
  }

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(fileDeModerationProvider);
    final controleur = ref.read(fileDeModerationProvider.notifier);

    if (!etat.charge) {
      return Center(
        child: etat.erreur == null
            ? const CircularProgressIndicator()
            : Column(mainAxisSize: MainAxisSize.min, children: [
                Text(etat.erreur!, textAlign: TextAlign.center),
                const SizedBox(height: 12),
                OutlinedButton(
                    onPressed: controleur.rafraichir, child: Text(context.t.commonRetry)),
              ]),
      );
    }
    return RefreshIndicator(
      onRefresh: controleur.rafraichir,
      child: etat.items.isEmpty
          ? ListView(children: [
              const SizedBox(height: 120),
              const Icon(Icons.verified_outlined, size: 48),
              const SizedBox(height: 12),
              Text(context.t.moderationQueueEmpty, textAlign: TextAlign.center),
            ])
          : NotificationListener<ScrollNotification>(
              onNotification: (n) {
                if (n.metrics.extentAfter < 300) controleur.chargerLaSuite();
                return false;
              },
              child: ListView.builder(
                itemCount: etat.items.length,
                itemBuilder: (context, i) => _Ligne(etat.items[i]),
              ),
            ),
    );
  }
}

class _Ligne extends StatelessWidget {
  const _Ligne(this.s);

  final SignalementEnFile s;

  static String typeLisible(String type) => switch (type) {
        'VIDEO' => textes.moderationTargetVideo,
        'COMMENT' => textes.moderationTargetComment,
        'USER' => textes.moderationTargetUser,
        'SOUND' => textes.moderationTargetSound,
        'MESSAGE' => textes.moderationTargetMessage,
        'DUEL' => textes.moderationTargetDuel,
        'EVENT' => textes.moderationTargetEvent,
        'LIVE' => textes.moderationTargetLive,
        _ => type,
      };

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    return Material(
      // Mise en danger d'un enfant : impossible à manquer, en tête et en rouge.
      color: s.urgent ? RakireColors.laterite.withValues(alpha: 0.25) : Colors.transparent,
      child: ListTile(
        onTap: () => Navigator.of(context).push(
            MaterialPageRoute(builder: (_) => ReportDetailScreen(signalement: s))),
        leading: Icon(
          s.urgent ? Icons.child_care : Icons.flag_outlined,
          color: s.urgent ? RakireColors.laterite : RakireColors.coton,
        ),
        title: Text(
            '${s.motif?.libelle ?? context.t.moderationReasonUnknown} · ${typeLisible(s.typeDeCible)}'),
        subtitle: Text(
          [
            if (s.automatique) context.t.moderationDetectedAutomatically,
            if (s.apercu.auteur != null) '@${s.apercu.auteur!.username}',
            if (s.nombre > 1) context.t.moderationReportCount(s.nombre),
            ilYa(s.cree),
          ].join(' · '),
          style: texte.bodySmall,
        ),
        trailing: s.preTri == null
            ? null
            : Container(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                decoration: BoxDecoration(
                  color: s.preTri == 'BLOCK' ? RakireColors.laterite : RakireColors.indigo,
                  borderRadius: BorderRadius.circular(6),
                ),
                child: Text(
                    s.preTri == 'BLOCK' ? context.t.moderationAiBlock : context.t.moderationAiReview,
                    style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w600)),
              ),
      ),
    );
  }
}
