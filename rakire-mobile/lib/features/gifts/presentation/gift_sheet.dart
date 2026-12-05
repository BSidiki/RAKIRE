import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/nombres.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../../l10n/l10n.dart';
import '../../wallet/application/wallet_controllers.dart';
import '../../wallet/presentation/achat_sheet.dart';
import '../data/gifts_api.dart';
import '../domain/gift.dart';
import 'gift_animation.dart';

final giftsApiProvider =
    Provider<GiftsApi>((ref) => GiftsApi(ref.watch(graphQlClientProvider)));

/// Le catalogue, entier ou d'une seule catégorie.
final catalogueProvider = FutureProvider.autoDispose.family<List<Cadeau>, String?>(
    (ref, categorie) => ref.watch(giftsApiProvider).catalogue(categorie: categorie));

/// Ouvre le choix d'un cadeau pour [destinataire], et joue l'animation une fois offert.
///
/// [reconciliation] ne propose que les cadeaux « de réconciliation », ceux d'après un duel.
/// [animer] à faux dans un direct : l'annonce du serveur y joue l'animation pour tous,
/// l'expéditeur compris — la jouer ici la montrerait deux fois.
Future<Cadeau?> offrirUnCadeau(
  BuildContext context, {
  required ContexteDuCadeau contexte,
  required String destinataire,
  bool reconciliation = false,
  bool animer = true,
}) async {
  final offert = await showModalBottomSheet<Cadeau>(
    context: context,
    isScrollControlled: true,
    builder: (_) => GiftSheet(
      contexte: contexte,
      destinataire: destinataire,
      categorie: reconciliation ? 'RAKIRE' : null,
    ),
  );
  if (offert != null && animer && context.mounted) jouerLeCadeau(context, offert);
  return offert;
}

class GiftSheet extends ConsumerStatefulWidget {
  const GiftSheet({
    super.key,
    required this.contexte,
    required this.destinataire,
    this.categorie,
  });

  final ContexteDuCadeau contexte;

  /// Le @pseudo du destinataire, pour le titre.
  final String destinataire;
  final String? categorie;

  @override
  ConsumerState<GiftSheet> createState() => _GiftSheetState();
}

class _GiftSheetState extends ConsumerState<GiftSheet> {
  Cadeau? _choisi;
  bool _envoi = false;
  String? _erreur;

  Future<void> _offrir(Cadeau cadeau) async {
    setState(() {
      _envoi = true;
      _erreur = null;
    });
    final navigateur = Navigator.of(context);
    try {
      await ref.read(giftsApiProvider).offrir(cadeau, widget.contexte);
      ref.invalidate(portefeuilleProvider);
      ref.invalidate(mouvementsProvider);
      navigateur.pop(cadeau);
    } on ApiError catch (e) {
      if (!mounted) return;
      setState(() {
        _envoi = false;
        _erreur = e.message;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final catalogue = ref.watch(catalogueProvider(widget.categorie));
    final pieces = ref.watch(portefeuilleProvider).value?.pieces;
    final choisi = _choisi;
    final manque = choisi != null && pieces != null && pieces < choisi.prix;

    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                widget.categorie == 'RAKIRE'
                    ? t.giftReconcileTitle(widget.destinataire)
                    : t.giftTitle(widget.destinataire),
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 4),
              Row(children: [
                Expanded(
                  child: Text(pieces == null
                      ? ' '
                      : t.giftBalance(t.walletCoinCount(pieces, entierLisible(pieces)))),
                ),
                TextButton(
                  onPressed: _envoi ? null : () => acheterDesPieces(context),
                  child: Text(t.giftTopUp),
                ),
              ]),
              const SizedBox(height: 8),
              catalogue.when(
                loading: () => const Padding(
                    padding: EdgeInsets.all(24), child: Center(child: CircularProgressIndicator())),
                error: (e, _) => Text(e is ApiError ? e.message : t.errorFallback),
                data: (cadeaux) => cadeaux.isEmpty
                    ? Text(t.giftCatalogEmpty)
                    : GridView.count(
                        crossAxisCount: 4,
                        shrinkWrap: true,
                        physics: const NeverScrollableScrollPhysics(),
                        mainAxisSpacing: 8,
                        crossAxisSpacing: 8,
                        childAspectRatio: 0.8,
                        children: [
                          for (final c in cadeaux)
                            _Case(
                              cadeau: c,
                              choisi: c.id == choisi?.id,
                              onTap: _envoi ? null : () => setState(() => _choisi = c),
                            ),
                        ],
                      ),
              ),
              if (_erreur != null || manque) ...[
                const SizedBox(height: 8),
                Text(_erreur ?? t.errorInsufficientCoins,
                    style: TextStyle(color: Theme.of(context).colorScheme.error)),
              ],
              const SizedBox(height: 12),
              FilledButton(
                onPressed: choisi == null || manque || _envoi ? null : () => _offrir(choisi),
                child: _envoi
                    ? const SizedBox(
                        height: 20, width: 20, child: CircularProgressIndicator(strokeWidth: 2))
                    : Text(choisi == null
                        ? t.giftChoose
                        : t.giftSend(choisi.libelle,
                            t.walletCoinCount(choisi.prix, entierLisible(choisi.prix)))),
              ),
            ]),
      ),
    );
  }
}

class _Case extends StatelessWidget {
  const _Case({required this.cadeau, required this.choisi, this.onTap});

  final Cadeau cadeau;
  final bool choisi;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Container(
          decoration: BoxDecoration(
            color: choisi ? RakireColors.laterite.withValues(alpha: 0.25) : RakireColors.surface,
            borderRadius: BorderRadius.circular(12),
            border: Border.all(color: choisi ? RakireColors.laterite : Colors.transparent, width: 2),
          ),
          padding: const EdgeInsets.all(4),
          child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
            IconeDeCadeau(cadeau, taille: 32),
            const SizedBox(height: 4),
            Text(cadeau.libelle,
                maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 11)),
            Text('${entierLisible(cadeau.prix)} 🪙',
                style: const TextStyle(fontSize: 11, color: RakireColors.soleil)),
          ]),
        ),
      );
}
