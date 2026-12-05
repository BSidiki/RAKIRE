import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/dates.dart';
import '../../../core/format/nombres.dart';
import '../../../core/theme/app_theme.dart';
import '../../../l10n/l10n.dart';
import '../application/wallet_controllers.dart';
import '../domain/wallet.dart';
import 'achat_sheet.dart';
import 'retrait_sheet.dart';

/// Le portefeuille : pièces pour offrir, gains à retirer, et l'historique.
class WalletScreen extends ConsumerStatefulWidget {
  const WalletScreen({super.key});

  @override
  ConsumerState<WalletScreen> createState() => _WalletScreenState();
}

class _WalletScreenState extends ConsumerState<WalletScreen> {
  final _defilement = ScrollController();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(mouvementsProvider.notifier).demarrer();
    });
    _defilement.addListener(() {
      if (_defilement.position.extentAfter < 400) {
        ref.read(mouvementsProvider.notifier).chargerLaSuite();
      }
    });
  }

  @override
  void dispose() {
    _defilement.dispose();
    super.dispose();
  }

  Future<void> _rafraichir() async {
    ref.invalidate(portefeuilleProvider);
    ref.invalidate(retraitsProvider);
    await ref.read(mouvementsProvider.notifier).rafraichir();
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final soldes = ref.watch(portefeuilleProvider);
    final mouvements = ref.watch(mouvementsProvider);
    final retraits = ref.watch(retraitsProvider).value ?? const <Retrait>[];
    final enCours = retraits.where((r) => r.statut == 'REQUESTED' || r.statut == 'PROCESSING');

    return Scaffold(
      appBar: AppBar(title: Text(t.walletTitle)),
      body: RefreshIndicator(
        onRefresh: _rafraichir,
        child: ListView(
          controller: _defilement,
          padding: const EdgeInsets.all(16),
          children: [
            soldes.when(
              loading: () => const Padding(
                  padding: EdgeInsets.all(32), child: Center(child: CircularProgressIndicator())),
              error: (e, _) => _Erreur(
                  message: e is ApiError ? e.message : t.errorFallback,
                  reessayer: _rafraichir),
              data: (p) => _Soldes(portefeuille: p),
            ),
            for (final r in enCours)
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: Text(t.walletPayoutPending(montantXof(r.montantXof), r.libelleStatut),
                    style: Theme.of(context).textTheme.bodySmall),
              ),
            const SizedBox(height: 24),
            Text(t.walletHistory, style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 8),
            if (mouvements.charge && mouvements.items.isEmpty)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 24),
                child: Text(t.walletHistoryEmpty, textAlign: TextAlign.center),
              ),
            for (final m in mouvements.items) _LigneDeMouvement(m),
            if (mouvements.chargement)
              const Padding(
                  padding: EdgeInsets.all(16), child: Center(child: CircularProgressIndicator())),
            if (mouvements.erreur != null)
              _Erreur(message: mouvements.erreur!, reessayer: _rafraichir),
          ],
        ),
      ),
    );
  }
}

class _Soldes extends StatelessWidget {
  const _Soldes({required this.portefeuille});

  final Portefeuille portefeuille;

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final texte = Theme.of(context).textTheme;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      _Carte(
        couleur: RakireColors.soleil,
        titre: t.walletCoins,
        valeur: t.walletCoinCount(portefeuille.pieces, entierLisible(portefeuille.pieces)),
        detail: t.walletCoinsDetail,
        action: FilledButton.icon(
          icon: const Icon(Icons.add),
          label: Text(t.walletBuyCoins),
          onPressed: () => acheterDesPieces(context),
        ),
      ),
      const SizedBox(height: 12),
      _Carte(
        couleur: RakireColors.laterite,
        titre: t.walletEarnings,
        valeur: montantXof(portefeuille.gainsXof),
        detail: t.walletEarningsDetail(montantXof(RetraitRules.montantMinimumXof)),
        action: OutlinedButton.icon(
          icon: const Icon(Icons.account_balance_wallet_outlined),
          label: Text(t.walletWithdraw),
          onPressed: portefeuille.gainsXof >= RetraitRules.montantMinimumXof
              ? () => retirerDesGains(context, portefeuille.gainsXof)
              : null,
        ),
      ),
      if (portefeuille.pieces == 0 && portefeuille.gainsXof == 0) ...[
        const SizedBox(height: 8),
        Text(t.walletEmptyHint, style: texte.bodySmall),
      ],
    ]);
  }
}

class _Carte extends StatelessWidget {
  const _Carte({
    required this.couleur,
    required this.titre,
    required this.valeur,
    required this.detail,
    required this.action,
  });

  final Color couleur;
  final String titre;
  final String valeur;
  final String detail;
  final Widget action;

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: RakireColors.surface,
        borderRadius: BorderRadius.circular(16),
        border: Border(left: BorderSide(color: couleur, width: 4)),
      ),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(titre, style: texte.titleSmall),
        const SizedBox(height: 4),
        Text(valeur, style: texte.headlineMedium),
        const SizedBox(height: 4),
        Text(detail, style: texte.bodySmall),
        const SizedBox(height: 12),
        action,
      ]),
    );
  }
}

class _LigneDeMouvement extends StatelessWidget {
  const _LigneDeMouvement(this.m);

  final Mouvement m;

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    // Un mouvement de pièces se lit en pièces ; les autres en francs.
    final String montant;
    final bool positif;
    if (m.piecesDelta != 0) {
      positif = m.piecesDelta > 0;
      montant = t.walletCoinCount(m.piecesDelta.abs(), entierLisible(m.piecesDelta.abs()));
    } else {
      positif = m.xofDelta > 0;
      montant = montantXof(m.xofDelta.abs());
    }
    return ListTile(
      contentPadding: EdgeInsets.zero,
      title: Text(m.libelle),
      subtitle: Text(dateEtHeure(m.date)),
      trailing: Text(
        '${positif ? '+' : '−'} $montant',
        style: TextStyle(
          fontWeight: FontWeight.w600,
          color: positif ? RakireColors.soleil : RakireColors.coton,
        ),
      ),
    );
  }
}

class _Erreur extends StatelessWidget {
  const _Erreur({required this.message, required this.reessayer});

  final String message;
  final Future<void> Function() reessayer;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.all(16),
        child: Column(children: [
          Text(message, textAlign: TextAlign.center),
          TextButton(onPressed: reessayer, child: Text(context.t.commonRetry)),
        ]),
      );
}
