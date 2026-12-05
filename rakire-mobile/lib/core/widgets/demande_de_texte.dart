import 'package:flutter/material.dart';
import '../../l10n/l10n.dart';

/// Une confirmation avec un texte à saisir (motif, note).
///
/// Rend le texte saisi, ou `null` si l'on renonce.
///
/// La fenêtre **possède son champ** et ne le libère qu'une fois réellement fermée. Le
/// libérer dès que la fenêtre répond — ce que faisaient les écrans de modération — laissait
/// le champ détruit pendant l'animation de fermeture : Flutter signalait « A
/// TextEditingController was used after being disposed », alors même que l'action avait
/// abouti.
Future<String?> demanderUnTexte(
  BuildContext context, {
  required String titre,
  required String explication,
  required String libelle,
  bool obligatoire = false,
  String? aide,
  String? confirmer,
}) {
  return showDialog<String>(
    context: context,
    builder: (_) => _DemandeDeTexte(
      titre: titre,
      explication: explication,
      libelle: libelle,
      obligatoire: obligatoire,
      aide: aide,
      confirmer: confirmer,
    ),
  );
}

class _DemandeDeTexte extends StatefulWidget {
  const _DemandeDeTexte({
    required this.titre,
    required this.explication,
    required this.libelle,
    required this.obligatoire,
    required this.confirmer,
    this.aide,
  });

  final String titre;
  final String explication;
  final String libelle;
  final bool obligatoire;
  final String? aide;

  /// Le libellé du bouton de validation ; « Confirmer » à défaut.
  final String? confirmer;

  @override
  State<_DemandeDeTexte> createState() => _DemandeDeTexteState();
}

class _DemandeDeTexteState extends State<_DemandeDeTexte> {
  final _champ = TextEditingController();

  @override
  void dispose() {
    // Ici, et seulement ici : la fenêtre a fini de se fermer.
    _champ.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final manquant = widget.obligatoire && _champ.text.trim().isEmpty;
    return AlertDialog(
      title: Text(widget.titre),
      content: Column(mainAxisSize: MainAxisSize.min, children: [
        Text(widget.explication),
        const SizedBox(height: 12),
        TextField(
          controller: _champ,
          maxLines: 3,
          onChanged: (_) => setState(() {}),
          decoration: InputDecoration(labelText: widget.libelle, helperText: widget.aide),
        ),
      ]),
      actions: [
        TextButton(
            onPressed: () => Navigator.of(context).pop(), child: Text(context.t.commonBack)),
        FilledButton(
          onPressed: manquant ? null : () => Navigator.of(context).pop(_champ.text),
          child: Text(widget.confirmer ?? context.t.commonConfirm),
        ),
      ],
    );
  }
}
