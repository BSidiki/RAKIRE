import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../application/auth_controller.dart';
import '../../../l10n/l10n.dart';

/// Troisième étape, pour un numéro inconnu : le profil.
///
/// Le code SMS n'est **pas consommé** par le refus précédent — le serveur le garde valide
/// justement pour cet écran. On le renvoie donc tel quel avec le profil.
///
/// Aucune question sur l'origine, la langue maternelle ou l'appartenance n'est posée ici,
/// et il n'y en aura jamais : la règle 4.1 du projet l'interdit, et l'alliance rakiré
/// qualifie des groupes, jamais des personnes.
class RegistrationScreen extends ConsumerStatefulWidget {
  const RegistrationScreen({
    super.key,
    required this.telephone,
    required this.code,
  });

  final String telephone;
  final String code;

  @override
  ConsumerState<RegistrationScreen> createState() => _RegistrationScreenState();
}

class _RegistrationScreenState extends ConsumerState<RegistrationScreen> {
  /// Âge minimum, identique à `app.auth.min-age` côté serveur.
  static const int ageMinimum = 13;

  final _nomUtilisateur = TextEditingController();
  final _nomAffiche = TextEditingController();
  DateTime? _naissance;
  bool _envoiEnCours = false;
  String? _erreur;

  @override
  void dispose() {
    _nomUtilisateur.dispose();
    _nomAffiche.dispose();
    super.dispose();
  }

  /// Mêmes règles que le serveur, pour répondre sans aller-retour réseau.
  static final RegExp _formatNomUtilisateur = RegExp(r'^[a-z0-9._]{3,30}$');

  Future<void> _choisirLaDate() async {
    final aujourdhui = DateTime.now();
    final choisie = await showDatePicker(
      context: context,
      initialDate: DateTime(aujourdhui.year - 18, aujourdhui.month, aujourdhui.day),
      firstDate: DateTime(aujourdhui.year - 100),
      lastDate: aujourdhui,
      helpText: context.t.registrationBirthDateHelp,
    );
    if (choisie != null) setState(() => _naissance = choisie);
  }

  int? get _age {
    final naissance = _naissance;
    if (naissance == null) return null;
    final aujourdhui = DateTime.now();
    var age = aujourdhui.year - naissance.year;
    final anniversairePasse = aujourdhui.month > naissance.month ||
        (aujourdhui.month == naissance.month && aujourdhui.day >= naissance.day);
    if (!anniversairePasse) age--;
    return age;
  }

  String? _valider() {
    if (!_formatNomUtilisateur.hasMatch(_nomUtilisateur.text.trim())) {
      return context.t.registrationUsernameInvalid;
    }
    final affiche = _nomAffiche.text.trim();
    if (affiche.isEmpty || affiche.length > 60) {
      return context.t.registrationDisplayNameInvalid;
    }
    final age = _age;
    if (age == null) {
      return context.t.registrationBirthDateMissing;
    }
    if (age < ageMinimum) {
      return context.t.registrationTooYoung(ageMinimum);
    }
    return null;
  }

  Future<void> _creer() async {
    final probleme = _valider();
    if (probleme != null) {
      setState(() => _erreur = probleme);
      return;
    }

    setState(() {
      _envoiEnCours = true;
      _erreur = null;
    });

    final naissance = _naissance!;
    final date = '${naissance.year.toString().padLeft(4, '0')}-'
        '${naissance.month.toString().padLeft(2, '0')}-'
        '${naissance.day.toString().padLeft(2, '0')}';

    try {
      await ref.read(authControllerProvider.notifier).verifier(
        widget.telephone,
        widget.code,
        inscription: {
          'username': _nomUtilisateur.text.trim(),
          'displayName': _nomAffiche.text.trim(),
          'birthDate': date,
          'countryCode': 'BF',
          // La langue dans laquelle l'application est affichée à l'inscription.
          'language': Localizations.localeOf(context).languageCode,
        },
      );
      // Session ouverte : la racine de l'application bascule seule sur le fil.
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    } finally {
      if (mounted) setState(() => _envoiEnCours = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final age = _age;
    return Scaffold(
      appBar: AppBar(title: Text(context.t.registrationTitle)),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(24),
          children: [
            Text(context.t.registrationUsername),
            const SizedBox(height: 8),
            TextField(
              controller: _nomUtilisateur,
              autofocus: true,
              inputFormatters: [
                FilteringTextInputFormatter.allow(RegExp(r'[a-z0-9._]')),
                LengthLimitingTextInputFormatter(30),
              ],
              decoration: InputDecoration(hintText: context.t.registrationUsernameHint),
            ),
            const SizedBox(height: 20),
            Text(context.t.registrationDisplayName),
            const SizedBox(height: 8),
            TextField(
              controller: _nomAffiche,
              inputFormatters: [LengthLimitingTextInputFormatter(60)],
              decoration: InputDecoration(hintText: context.t.registrationDisplayNameHint),
            ),
            const SizedBox(height: 20),
            Text(context.t.registrationBirthDate),
            const SizedBox(height: 8),
            OutlinedButton(
              onPressed: _choisirLaDate,
              style: OutlinedButton.styleFrom(
                  minimumSize: const Size.fromHeight(52)),
              child: Text(_naissance == null
                  ? context.t.registrationChooseDate
                  : '${_naissance!.day}/${_naissance!.month}/${_naissance!.year}'
                      '${age == null ? '' : '  (${context.t.registrationAge(age)})'}'),
            ),
            const SizedBox(height: 8),
            Text(
              context.t.registrationBirthDatePrivate,
              style: Theme.of(context).textTheme.bodySmall,
            ),
            if (_erreur != null) ...[
              const SizedBox(height: 16),
              Text(_erreur!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
            const SizedBox(height: 28),
            FilledButton(
              onPressed: _envoiEnCours ? null : _creer,
              child: _envoiEnCours
                  ? const SizedBox(
                      height: 20,
                      width: 20,
                      child: CircularProgressIndicator(strokeWidth: 2))
                  : Text(context.t.registrationSubmit),
            ),
          ],
        ),
      ),
    );
  }
}
