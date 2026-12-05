import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/nombres.dart';
import '../../../core/theme/app_theme.dart';
import '../../../l10n/l10n.dart';
import '../../auth/application/auth_controller.dart';
import '../application/wallet_controllers.dart';
import '../domain/wallet.dart';

/// Ouvre l'achat de pièces.
Future<void> acheterDesPieces(BuildContext context) => showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (_) => const AchatSheet(),
    );

/// Choisir un lot, un opérateur, un numéro ; puis attendre la validation sur le téléphone.
class AchatSheet extends ConsumerStatefulWidget {
  const AchatSheet({super.key});

  @override
  ConsumerState<AchatSheet> createState() => _AchatSheetState();
}

class _AchatSheetState extends ConsumerState<AchatSheet> {
  LotDePieces? _lot;
  Operateur _operateur = Operateur.orangeMoney;
  late final TextEditingController _telephone = TextEditingController(
      text: ref.read(authControllerProvider).value?.phone ?? '+226');

  @override
  void dispose() {
    _telephone.dispose();
    super.dispose();
  }

  bool get _numeroValide => RegExp(r'^\+\d{8,15}$').hasMatch(_telephone.text.trim());

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final etat = ref.watch(achatProvider);
    final texte = Theme.of(context).textTheme;

    final Widget contenu = switch (etat.etape) {
      EtapeAchat.attente || EtapeAchat.envoi => _Attente(etat: etat),
      EtapeAchat.reussi => _Resultat(
          icone: Icons.check_circle,
          couleur: RakireColors.soleil,
          titre: t.walletPurchaseSuccess,
          detail: _lot == null
              ? null
              : t.walletCoinCount(_lot!.pieces, entierLisible(_lot!.pieces)),
        ),
      EtapeAchat.echoue => _Resultat(
          icone: Icons.cancel,
          couleur: RakireColors.laterite,
          titre: t.walletPurchaseFailed,
          detail: t.walletPurchaseFailedDetail,
          reessayer: () => ref.read(achatProvider.notifier).recommencer(),
        ),
      EtapeAchat.choix => _formulaire(context, etat),
    };

    return SafeArea(
      child: Padding(
        padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + MediaQuery.viewInsetsOf(context).bottom),
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(t.walletBuyCoins, style: texte.titleLarge),
              const SizedBox(height: 12),
              contenu,
            ]),
      ),
    );
  }

  Widget _formulaire(BuildContext context, AchatState etat) {
    final t = context.t;
    final lots = ref.watch(lotsDePiecesProvider);
    return Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          lots.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (e, _) => Text(e is ApiError ? e.message : t.errorFallback),
            data: (liste) => liste.isEmpty
                ? Text(t.walletNoPackages)
                : Wrap(spacing: 8, runSpacing: 8, children: [
                    for (final lot in liste)
                      ChoiceChip(
                        selected: _lot?.id == lot.id,
                        onSelected: (_) => setState(() => _lot = lot),
                        label: Column(mainAxisSize: MainAxisSize.min, children: [
                          Text(t.walletCoinCount(lot.pieces, entierLisible(lot.pieces)),
                              style: const TextStyle(fontWeight: FontWeight.w600)),
                          Text(montantXof(lot.prixXof)),
                          if (lot.bonus > 0)
                            Text(t.walletBonus(entierLisible(lot.bonus)),
                                style: const TextStyle(color: RakireColors.soleil, fontSize: 12)),
                        ]),
                      ),
                  ]),
          ),
          const SizedBox(height: 16),
          SegmentedButton<Operateur>(
            segments: [
              for (final o in Operateur.values) ButtonSegment(value: o, label: Text(o.nom)),
            ],
            selected: {_operateur},
            onSelectionChanged: (s) => setState(() => _operateur = s.first),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _telephone,
            keyboardType: TextInputType.phone,
            inputFormatters: [FilteringTextInputFormatter.allow(RegExp(r'[+\d]'))],
            onChanged: (_) => setState(() {}),
            decoration: InputDecoration(
              labelText: t.walletPayerPhone,
              helperText: t.walletPayerPhoneHelp,
            ),
          ),
          if (etat.erreur != null) ...[
            const SizedBox(height: 8),
            Text(etat.erreur!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ],
          const SizedBox(height: 16),
          FilledButton(
            onPressed: _lot == null || !_numeroValide
                ? null
                : () => ref
                    .read(achatProvider.notifier)
                    .acheter(_lot!, _operateur, _telephone.text.trim()),
            child: Text(_lot == null
                ? t.walletChoosePackage
                : t.walletPay(montantXof(_lot!.prixXof))),
          ),
        ]);
  }
}

class _Attente extends StatelessWidget {
  const _Attente({required this.etat});

  final AchatState etat;

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    return Column(mainAxisSize: MainAxisSize.min, children: [
      const SizedBox(height: 8),
      const CircularProgressIndicator(),
      const SizedBox(height: 16),
      Text(t.walletWaitingValidation, textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.titleMedium),
      const SizedBox(height: 8),
      // La consigne de l'opérateur lui-même : c'est lui qui sait quoi faire sur le téléphone.
      if (etat.paiement?.instructions case final String consigne)
        Text(consigne, textAlign: TextAlign.center),
      const SizedBox(height: 8),
      Text(t.walletWaitingDetail, textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.bodySmall),
      const SizedBox(height: 16),
    ]);
  }
}

class _Resultat extends StatelessWidget {
  const _Resultat({
    required this.icone,
    required this.couleur,
    required this.titre,
    this.detail,
    this.reessayer,
  });

  final IconData icone;
  final Color couleur;
  final String titre;
  final String? detail;
  final VoidCallback? reessayer;

  @override
  Widget build(BuildContext context) => Column(mainAxisSize: MainAxisSize.min, children: [
        Icon(icone, size: 56, color: couleur),
        const SizedBox(height: 12),
        Text(titre, style: Theme.of(context).textTheme.titleMedium, textAlign: TextAlign.center),
        if (detail != null) ...[
          const SizedBox(height: 4),
          Text(detail!, textAlign: TextAlign.center),
        ],
        const SizedBox(height: 16),
        if (reessayer != null)
          OutlinedButton(onPressed: reessayer, child: Text(context.t.commonRetry)),
        TextButton(
            onPressed: () => Navigator.of(context).pop(), child: Text(context.t.commonClose)),
      ]);
}
