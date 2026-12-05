import 'package:flutter/material.dart';

import '../../../core/theme/app_theme.dart';
import '../domain/gift.dart';

/// L'icône d'un cadeau : l'emoji embarqué, ou l'image du serveur pour un cadeau inconnu.
class IconeDeCadeau extends StatelessWidget {
  const IconeDeCadeau(this.cadeau, {super.key, this.taille = 32});

  final Cadeau cadeau;
  final double taille;

  @override
  Widget build(BuildContext context) {
    final emoji = cadeau.emoji;
    if (emoji != null) return Text(emoji, style: TextStyle(fontSize: taille, height: 1.1));
    return Image.network(
      cadeau.iconUrl,
      width: taille,
      height: taille,
      errorBuilder: (_, _, _) =>
          Icon(Icons.card_giftcard, size: taille, color: RakireColors.soleil),
    );
  }
}

/// Joue l'animation d'un cadeau par-dessus l'écran : il grandit, monte, puis s'efface.
///
/// Rien à télécharger : un emoji et deux animations. Utilisée après un envoi, et pendant un
/// direct pour chaque cadeau annoncé ([legende] : « @awa a offert un Balafon »).
void jouerLeCadeau(BuildContext context, Cadeau cadeau, {String? legende}) {
  final overlay = Overlay.maybeOf(context, rootOverlay: true);
  if (overlay == null) return;
  late final OverlayEntry entree;
  entree = OverlayEntry(
    builder: (_) => _Envol(cadeau: cadeau, legende: legende, fini: () => entree.remove()),
  );
  overlay.insert(entree);
}

class _Envol extends StatefulWidget {
  const _Envol({required this.cadeau, required this.fini, this.legende});

  final Cadeau cadeau;
  final String? legende;
  final VoidCallback fini;

  @override
  State<_Envol> createState() => _EnvolState();
}

class _EnvolState extends State<_Envol> with SingleTickerProviderStateMixin {
  late final AnimationController _c = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1800),
  )..forward().whenComplete(widget.fini);

  @override
  void dispose() {
    _c.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    // Apparition élastique, montée régulière, disparition sur le dernier tiers.
    final taille = CurvedAnimation(parent: _c, curve: const Interval(0, 0.35, curve: Curves.elasticOut));
    final montee = CurvedAnimation(parent: _c, curve: Curves.easeOut);
    final fondu = CurvedAnimation(parent: _c, curve: const Interval(0.65, 1));
    return IgnorePointer(
      child: AnimatedBuilder(
        animation: _c,
        builder: (context, _) => Align(
          alignment: Alignment(0, 0.3 - 0.6 * montee.value),
          child: Opacity(
            opacity: 1 - fondu.value,
            child: Transform.scale(
              scale: 0.3 + 1.2 * taille.value,
              child: Column(mainAxisSize: MainAxisSize.min, children: [
                IconeDeCadeau(widget.cadeau, taille: 72),
                if (widget.legende != null)
                  Container(
                    margin: const EdgeInsets.only(top: 8),
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                    decoration: BoxDecoration(
                      color: RakireColors.fond.withValues(alpha: 0.8),
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(widget.legende!,
                        style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600,
                            decoration: TextDecoration.none, color: RakireColors.coton)),
                  ),
              ]),
            ),
          ),
        ),
      ),
    );
  }
}
