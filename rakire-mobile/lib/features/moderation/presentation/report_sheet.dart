import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../domain/report.dart';
import '../../../l10n/l10n.dart';

/// Signale un contenu : choix du motif, précisions facultatives, puis confirmation.
///
/// Tout contenu doit pouvoir être signalé (règle 4.6). La feuille dit deux choses avant
/// l'envoi, parce qu'elles décident souvent de signaler ou non : la personne visée ne
/// saura pas qui l'a signalée, et un humain examinera le cas.
Future<void> signaler(BuildContext context, CibleSignalement cible) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (_) => _FeuilleDeSignalement(cible: cible),
  );
}

class _FeuilleDeSignalement extends ConsumerStatefulWidget {
  const _FeuilleDeSignalement({required this.cible});

  final CibleSignalement cible;

  @override
  ConsumerState<_FeuilleDeSignalement> createState() => _FeuilleDeSignalementState();
}

class _FeuilleDeSignalementState extends ConsumerState<_FeuilleDeSignalement> {
  final _precisions = TextEditingController();
  MotifSignalement? _motif;
  bool _envoi = false;
  bool _envoye = false;
  String? _erreur;

  @override
  void dispose() {
    _precisions.dispose();
    super.dispose();
  }

  Future<void> _envoyer() async {
    final motif = _motif;
    if (motif == null) return;
    setState(() {
      _envoi = true;
      _erreur = null;
    });
    try {
      await ref
          .read(reportApiProvider)
          .signaler(widget.cible, motif, details: _precisions.text);
      if (mounted) setState(() => _envoye = true);
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    } finally {
      if (mounted) setState(() => _envoi = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    return SafeArea(
      child: Padding(
        padding: EdgeInsets.fromLTRB(
            20, 0, 20, 20 + MediaQuery.viewInsetsOf(context).bottom),
        child: _envoye ? _merci(texte) : _formulaire(texte),
      ),
    );
  }

  Widget _merci(TextTheme texte) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        const Icon(Icons.verified_user_outlined, size: 48, color: RakireColors.soleil),
        const SizedBox(height: 12),
        Text(context.t.reportThanks, style: texte.titleLarge),
        const SizedBox(height: 8),
        Text(
          context.t.reportThanksDetail,
          textAlign: TextAlign.center,
          style: texte.bodyMedium,
        ),
        if (widget.cible.type == TypeDeCible.compte) ...[
          const SizedBox(height: 8),
          Text(
            context.t.reportBlockHint,
            textAlign: TextAlign.center,
            style: texte.bodySmall,
          ),
        ],
        const SizedBox(height: 16),
        FilledButton(
            onPressed: () => Navigator.of(context).pop(), child: Text(context.t.reportClose)),
      ],
    );
  }

  Widget _formulaire(TextTheme texte) {
    return ConstrainedBox(
      constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * 0.8),
      child: SingleChildScrollView(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(widget.cible.type.titre, style: texte.titleLarge),
            const SizedBox(height: 4),
            Text(context.t.reportQuestion, style: texte.bodyMedium),
            const SizedBox(height: 8),
            for (final m in MotifSignalement.values)
              RadioListTile<MotifSignalement>(
                value: m,
                groupValue: _motif,
                onChanged: _envoi ? null : (v) => setState(() => _motif = v),
                contentPadding: EdgeInsets.zero,
                title: Text(m.libelle),
                subtitle: Text(m.explication, style: texte.bodySmall),
              ),
            if (_motif == MotifSignalement.miseEnDangerDUnEnfant)
              Container(
                margin: const EdgeInsets.only(top: 4, bottom: 8),
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: RakireColors.surface,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: RakireColors.laterite),
                ),
                child: Text(
                  context.t.reportChildSafetyWarning,
                  style: texte.bodySmall,
                ),
              ),
            const SizedBox(height: 8),
            TextField(
              controller: _precisions,
              enabled: !_envoi,
              maxLines: 3,
              maxLength: precisionsMax,
              maxLengthEnforcement: MaxLengthEnforcement.enforced,
              decoration: InputDecoration(
                labelText: context.t.reportDetailsLabel,
                hintText: context.t.reportDetailsHint,
              ),
            ),
            Text(
              context.t.reportAnonymous,
              style: texte.bodySmall,
            ),
            if (_erreur != null) ...[
              const SizedBox(height: 8),
              Text(_erreur!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
            const SizedBox(height: 12),
            FilledButton(
              onPressed: _motif == null || _envoi ? null : _envoyer,
              child: _envoi
                  ? const SizedBox(
                      width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
                  : Text(context.t.reportSend),
            ),
          ],
        ),
      ),
    );
  }
}
