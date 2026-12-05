import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/format/dates.dart';
import '../../../core/format/nombres.dart';
import '../../../core/network/connection_watcher.dart';
import '../../../core/providers.dart';
import '../application/offline_controller.dart';
import 'offline_screen.dart';
import '../../../l10n/l10n.dart';

/// Les réglages du préchargement : un budget, l'état, « Mettre à jour » et « Vider ».
///
/// Ces choix s'appliquent **tout de suite**, sans le bouton « Enregistrer » du profil :
/// ils ne concernent que ce téléphone, pas le compte.
class OfflineSettings extends ConsumerWidget {
  const OfflineSettings({super.key});

  static String libelle(int octets) => octets == 0 ? textes.offlineDisabled : tailleLisible(octets);

  /// « mis à jour il y a 3 h », « mis à jour à l'instant », « mis à jour le 21/09/2026 ».
  static String _misAJour(DateTime quand) {
    final ecart = DateTime.now().difference(quand);
    if (ecart.inMinutes < 1) return textes.offlineUpdatedJustNow;
    // Au-delà d'une semaine, ilYa donne une date et non plus un âge.
    if (ecart.inDays >= 7) return textes.offlineUpdatedOn(ilYa(quand));
    return textes.offlineUpdatedAgo(ilYa(quand));
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final etat = ref.watch(offlineControllerProvider);
    final controleur = ref.read(offlineControllerProvider.notifier);
    final wifi = ref.watch(connectionProvider).value == ConnectionKind.gratuite;
    final texte = Theme.of(context).textTheme;
    final budget = etat.reglages.budgetOctets;

    String etatTexte;
    if (etat.enCours) {
      etatTexte = etat.total == 0
          ? context.t.offlinePreparing
          : context.t.offlineDownloading(etat.faites, etat.total);
    } else if (etat.videos.isNotEmpty) {
      final quand = etat.reglages.dernierRenouvellement;
      etatTexte = [
        context.t.offlineVideoCount(etat.videos.length),
        tailleLisible(etat.tailleOctets),
        if (quand != null) _misAJour(quand),
      ].join(' · ');
    } else if (etat.reglages.actif && !wifi) {
      etatTexte = context.t.offlineWaitingWifi;
    } else if (etat.reglages.actif) {
      etatTexte = context.t.offlineNothingYet;
    } else {
      etatTexte = context.t.offlineNothingDownloaded;
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(context.t.feedOfflineVideos, style: texte.titleMedium),
        const SizedBox(height: 4),
        Text(
          context.t.offlineSettingsDetail,
          style: texte.bodySmall,
        ),
        const SizedBox(height: 8),
        DropdownButtonFormField<int>(
          // Recréé quand le budget change ailleurs (l'invitation), sinon il garderait
          // sa valeur initiale.
          key: ValueKey(budget),
          value: budgetsProposes.contains(budget) ? budget : null,
          decoration: InputDecoration(labelText: context.t.offlineBudget),
          items: [
            for (final b in budgetsProposes)
              DropdownMenuItem(value: b, child: Text(libelle(b))),
          ],
          onChanged: etat.enCours
              ? null
              : (b) {
                  if (b != null) controleur.choisirBudget(b);
                },
        ),
        const SizedBox(height: 8),
        Text(etatTexte, style: texte.bodySmall),
        if (etat.enCours && etat.total > 0) ...[
          const SizedBox(height: 6),
          LinearProgressIndicator(value: etat.faites / etat.total),
        ],
        Wrap(spacing: 8, children: [
          if (etat.videos.isNotEmpty)
            TextButton(
              onPressed: () => ouvrirHorsLigne(context),
              child: Text(context.t.offlineWatch),
            ),
          TextButton(
            onPressed: etat.reglages.actif && wifi && !etat.enCours
                ? () => controleur.renouveler(force: true)
                : null,
            child: Text(context.t.offlineUpdate),
          ),
          if (etat.videos.isNotEmpty)
            TextButton(
              onPressed: etat.enCours ? null : controleur.viderLesVideos,
              child: Text(context.t.offlineClear),
            ),
        ]),
      ],
    );
  }
}
