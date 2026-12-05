import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/format/dates.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/theme/rakire_logo.dart';
import '../application/rakire_controllers.dart';
import '../domain/duel.dart';
import 'duel_screen.dart';
import 'invitation_actions.dart';
import '../../../l10n/l10n.dart';

/// L'onglet « Rakiré » : les défis reçus, puis les duels ouverts au vote.
class RakireTab extends ConsumerStatefulWidget {
  const RakireTab({super.key});

  @override
  ConsumerState<RakireTab> createState() => _RakireTabState();
}

class _RakireTabState extends ConsumerState<RakireTab> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(rakireHubProvider.notifier).rafraichir();
    });
  }

  void _ouvrir(Duel duel) => Navigator.of(context).push(MaterialPageRoute(
      builder: (_) => DuelScreen(duelId: duel.id, connu: duel)));

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(rakireHubProvider);
    final controleur = ref.read(rakireHubProvider.notifier);
    final texte = Theme.of(context).textTheme;

    final Widget corps;
    if (!etat.charge && etat.erreur != null) {
      corps = _Centre(children: [
        Text(etat.erreur!, textAlign: TextAlign.center),
        const SizedBox(height: 12),
        OutlinedButton(onPressed: controleur.rafraichir, child: Text(context.t.commonRetry)),
      ]);
    } else if (!etat.charge) {
      corps = const Center(child: CircularProgressIndicator());
    } else if (etat.invitations.isEmpty && etat.enCours.isEmpty) {
      corps = RefreshIndicator(
        onRefresh: controleur.rafraichir,
        child: ListView(children: [
          const SizedBox(height: 96),
          const RakireLogo.symbole(largeur: 72),
          const SizedBox(height: 16),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 32),
            child: Text(
              context.t.rakireEmpty,
              textAlign: TextAlign.center,
              style: texte.bodyMedium,
            ),
          ),
        ]),
      );
    } else {
      corps = RefreshIndicator(
        onRefresh: controleur.rafraichir,
        child: NotificationListener<ScrollNotification>(
          onNotification: (n) {
            if (n.metrics.extentAfter < 300) controleur.chargerLaSuite();
            return false;
          },
          child: ListView(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
            children: [
              if (etat.invitations.isNotEmpty) ...[
                _Titre(context.t.rakireReceivedChallenges),
                for (final d in etat.invitations)
                  _CarteInvitation(duel: d, onOuvrir: () => _ouvrir(d)),
                const SizedBox(height: 16),
              ],
              _Titre(context.t.rakireActiveDuels),
              if (etat.enCours.isEmpty)
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  child: Text(context.t.rakireNoOpenDuel,
                      style: texte.bodyMedium),
                ),
              for (final d in etat.enCours)
                _CarteDuel(duel: d, onOuvrir: () => _ouvrir(d)),
              if (etat.chargement && etat.charge)
                const Padding(
                  padding: EdgeInsets.all(16),
                  child: Center(child: CircularProgressIndicator()),
                ),
            ],
          ),
        ),
      );
    }

    return Scaffold(
      appBar: AppBar(
        automaticallyImplyLeading: false,
        title: const Text('Rakiré'),
      ),
      body: corps,
    );
  }
}

class _Titre extends StatelessWidget {
  const _Titre(this.texte);

  final String texte;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(bottom: 8),
        child: Text(texte, style: Theme.of(context).textTheme.titleMedium),
      );
}

class _Centre extends StatelessWidget {
  const _Centre({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(mainAxisSize: MainAxisSize.min, children: children),
        ),
      );
}

class _CarteInvitation extends StatelessWidget {
  const _CarteInvitation({required this.duel, required this.onOuvrir});

  final Duel duel;
  final VoidCallback onOuvrir;

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    return Card(
      color: RakireColors.surface,
      margin: const EdgeInsets.only(bottom: 10),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            InkWell(
              onTap: onOuvrir,
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text(context.t.duelChallengesYou(duel.defieur.username), style: texte.titleSmall),
                const SizedBox(height: 2),
                Text(duel.alliance.titre, style: texte.bodyMedium),
                const SizedBox(height: 2),
                Text(context.t.duelExpiresIn(tempsRestant(duel.expireLe)),
                    style: texte.bodySmall),
              ]),
            ),
            const SizedBox(height: 12),
            ActionsInvitation(
              duel: duel,
              apresAcceptation: (accepte) => Navigator.of(context).push(
                  MaterialPageRoute(
                      builder: (_) => DuelScreen(duelId: accepte.id, connu: accepte))),
            ),
          ],
        ),
      ),
    );
  }
}

class _CarteDuel extends StatelessWidget {
  const _CarteDuel({required this.duel, required this.onOuvrir});

  final Duel duel;
  final VoidCallback onOuvrir;

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final a = duel.pourcentDefieur;
    final fin = duel.finDuVote;
    return Card(
      color: RakireColors.surface,
      margin: const EdgeInsets.only(bottom: 10),
      child: InkWell(
        onTap: onOuvrir,
        borderRadius: BorderRadius.circular(12),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Text(duel.alliance.titre,
                style: const TextStyle(
                    fontFamily: AppTheme.policeTitres,
                    fontWeight: FontWeight.w800,
                    fontSize: 17)),
            const SizedBox(height: 4),
            Text(context.t.duelVersus(duel.defieur.username, duel.adversaire.username),
                style: texte.bodyMedium, overflow: TextOverflow.ellipsis),
            const SizedBox(height: 8),
            ClipRRect(
              borderRadius: BorderRadius.circular(999),
              child: SizedBox(
                height: 8,
                child: a == null
                    ? const ColoredBox(color: RakireColors.trait)
                    : Row(children: [
                        if (a > 0)
                          Expanded(
                              flex: a,
                              child: const ColoredBox(color: RakireColors.laterite)),
                        if (a < 100)
                          Expanded(
                              flex: 100 - a,
                              child: const ColoredBox(color: RakireColors.soleil)),
                      ]),
              ),
            ),
            const SizedBox(height: 6),
            Text(
              [
                context.t.duelVoteCount(duel.totalVotes),
                if (fin != null) context.t.duelEndsIn(tempsRestant(fin)),
              ].join(' · '),
              style: texte.bodySmall,
            ),
          ]),
        ),
      ),
    );
  }
}
