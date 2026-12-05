import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/nombres.dart';
import '../../../l10n/l10n.dart';
import '../../auth/application/auth_controller.dart';
import '../application/wallet_controllers.dart';
import '../domain/wallet.dart';

/// Ouvre la demande de retrait des gains.
Future<void> retirerDesGains(BuildContext context, int gainsXof) => showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (_) => RetraitSheet(gainsXof: gainsXof),
    );

/// Retirer ses gains vers Mobile Money.
///
/// Le seul endroit de l'application où de l'argent **quitte** la plateforme : la somme est
/// débitée des gains dès la demande (le serveur la rend si le versement échoue), et l'on
/// confirme le numéro avant d'envoyer — une erreur de numéro ne se rattrape pas.
class RetraitSheet extends ConsumerStatefulWidget {
  const RetraitSheet({super.key, required this.gainsXof});

  final int gainsXof;

  @override
  ConsumerState<RetraitSheet> createState() => _RetraitSheetState();
}

class _RetraitSheetState extends ConsumerState<RetraitSheet> {
  late final TextEditingController _montant =
      TextEditingController(text: '${widget.gainsXof}');
  late final TextEditingController _telephone = TextEditingController(
      text: ref.read(authControllerProvider).value?.phone ?? '+226');
  Operateur _operateur = Operateur.orangeMoney;
  bool _envoi = false;
  String? _erreur;

  @override
  void dispose() {
    _montant.dispose();
    _telephone.dispose();
    super.dispose();
  }

  int? get _somme => int.tryParse(_montant.text.trim());

  String? _probleme(AppLocalizations t) {
    final s = _somme;
    if (s == null || s < RetraitRules.montantMinimumXof) {
      return t.walletWithdrawMinimum(montantXof(RetraitRules.montantMinimumXof));
    }
    if (s > widget.gainsXof) return t.errorInsufficientEarnings;
    if (!RegExp(r'^\+\d{8,15}$').hasMatch(_telephone.text.trim())) return t.walletPhoneInvalid;
    return null;
  }

  Future<void> _envoyer() async {
    final t = context.t;
    final somme = _somme!;
    final telephone = _telephone.text.trim();
    final confirme = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(t.walletWithdrawConfirmTitle),
        content: Text(t.walletWithdrawConfirm(montantXof(somme), _operateur.nom, telephone)),
        actions: [
          TextButton(onPressed: () => Navigator.of(c).pop(false), child: Text(t.commonCancel)),
          FilledButton(onPressed: () => Navigator.of(c).pop(true), child: Text(t.commonConfirm)),
        ],
      ),
    );
    if (confirme != true || !mounted) return;

    setState(() {
      _envoi = true;
      _erreur = null;
    });
    final messager = ScaffoldMessenger.of(context);
    final navigateur = Navigator.of(context);
    try {
      await ref.read(walletApiProvider).retirer(somme, _operateur, telephone);
      ref.invalidate(portefeuilleProvider);
      ref.invalidate(retraitsProvider);
      ref.invalidate(mouvementsProvider);
      navigateur.pop();
      messager.showSnackBar(SnackBar(content: Text(t.walletWithdrawSent)));
    } on ApiError catch (e) {
      if (!mounted) return;
      setState(() {
        _envoi = false;
        // Refus d'âge : le code générique ne dirait pas pourquoi.
        _erreur = e.code == 'FORBIDDEN' ? t.walletWithdrawForbidden : e.message;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final probleme = _probleme(t);
    return SafeArea(
      child: Padding(
        padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + MediaQuery.viewInsetsOf(context).bottom),
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(t.walletWithdraw, style: Theme.of(context).textTheme.titleLarge),
              const SizedBox(height: 4),
              Text(t.walletWithdrawAvailable(montantXof(widget.gainsXof))),
              const SizedBox(height: 16),
              TextField(
                controller: _montant,
                enabled: !_envoi,
                keyboardType: TextInputType.number,
                inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                onChanged: (_) => setState(() {}),
                decoration: InputDecoration(labelText: t.walletAmount, suffixText: 'F CFA'),
              ),
              const SizedBox(height: 12),
              SegmentedButton<Operateur>(
                segments: [
                  for (final o in Operateur.values) ButtonSegment(value: o, label: Text(o.nom)),
                ],
                selected: {_operateur},
                onSelectionChanged: _envoi ? null : (s) => setState(() => _operateur = s.first),
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _telephone,
                enabled: !_envoi,
                keyboardType: TextInputType.phone,
                inputFormatters: [FilteringTextInputFormatter.allow(RegExp(r'[+\d]'))],
                onChanged: (_) => setState(() {}),
                decoration: InputDecoration(
                  labelText: t.walletPayoutPhone,
                  helperText: t.walletPayoutPhoneHelp,
                  helperMaxLines: 2,
                ),
              ),
              if ((_erreur ?? (_montant.text.isEmpty ? null : probleme)) case final String m) ...[
                const SizedBox(height: 8),
                Text(m, style: TextStyle(color: Theme.of(context).colorScheme.error)),
              ],
              const SizedBox(height: 16),
              FilledButton(
                onPressed: probleme != null || _envoi ? null : _envoyer,
                child: _envoi
                    ? const SizedBox(
                        height: 20, width: 20, child: CircularProgressIndicator(strokeWidth: 2))
                    : Text(t.walletWithdraw),
              ),
            ]),
      ),
    );
  }
}
