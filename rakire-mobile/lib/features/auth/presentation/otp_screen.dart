import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../application/auth_controller.dart';
import 'registration_screen.dart';
import '../../../l10n/l10n.dart';

/// Deuxième étape : le code reçu par SMS.
class OtpScreen extends ConsumerStatefulWidget {
  const OtpScreen({
    super.key,
    required this.telephone,
    required this.secondesAvantNouvelEnvoi,
  });

  final String telephone;
  final int secondesAvantNouvelEnvoi;

  @override
  ConsumerState<OtpScreen> createState() => _OtpScreenState();
}

class _OtpScreenState extends ConsumerState<OtpScreen> {
  final _controleur = TextEditingController();
  Timer? _compteARebours;
  late int _secondesRestantes;
  bool _verificationEnCours = false;
  String? _erreur;

  @override
  void initState() {
    super.initState();
    _demarrerLeCompteARebours(widget.secondesAvantNouvelEnvoi);
  }

  @override
  void dispose() {
    _compteARebours?.cancel();
    _controleur.dispose();
    super.dispose();
  }

  /// Le serveur limite les demandes de code. Afficher le délai restant évite à
  /// l'utilisateur d'insister et de se faire bloquer pour excès de tentatives.
  void _demarrerLeCompteARebours(int secondes) {
    _compteARebours?.cancel();
    setState(() => _secondesRestantes = secondes);
    if (secondes <= 0) return;
    _compteARebours = Timer.periodic(const Duration(seconds: 1), (minuterie) {
      if (!mounted) {
        minuterie.cancel();
        return;
      }
      setState(() => _secondesRestantes--);
      if (_secondesRestantes <= 0) minuterie.cancel();
    });
  }

  Future<void> _verifier() async {
    // La touche « Entrée » du clavier et le bouton mènent ici tous les deux : une seule
    // vérification à la fois, sinon la seconde renvoie un code déjà consommé.
    if (_verificationEnCours) return;
    final code = _controleur.text.trim();
    if (code.length < 4) {
      setState(() => _erreur = context.t.otpMissing);
      return;
    }

    setState(() {
      _verificationEnCours = true;
      _erreur = null;
    });

    try {
      await ref
          .read(authControllerProvider.notifier)
          .verifier(widget.telephone, code);
      // La session est ouverte : la racine de l'application bascule seule sur le fil.
    } on ApiError catch (e) {
      if (!mounted) return;
      if (e.code == 'REGISTRATION_REQUIRED') {
        // Numéro inconnu : le code était bon, il manque seulement le profil.
        Navigator.of(context).push(MaterialPageRoute(
          builder: (_) =>
              RegistrationScreen(telephone: widget.telephone, code: code),
        ));
      } else {
        setState(() => _erreur = e.message);
      }
    } finally {
      if (mounted) setState(() => _verificationEnCours = false);
    }
  }

  Future<void> _redemander() async {
    try {
      final demande = await ref
          .read(authControllerProvider.notifier)
          .demanderCode(widget.telephone);
      _demarrerLeCompteARebours(demande.retryAfterSeconds);
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(context.t.otpTitle,
                  style: Theme.of(context).textTheme.headlineMedium),
              const SizedBox(height: 8),
              Text(context.t.otpSentTo(widget.telephone)),
              const SizedBox(height: 32),
              TextField(
                controller: _controleur,
                keyboardType: TextInputType.number,
                autofocus: true,
                textAlign: TextAlign.center,
                style: const TextStyle(fontSize: 28, letterSpacing: 12),
                inputFormatters: [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(6),
                ],
                onSubmitted: (_) => _verifier(),
              ),
              if (_erreur != null) ...[
                const SizedBox(height: 12),
                Text(_erreur!,
                    style: TextStyle(color: Theme.of(context).colorScheme.error)),
              ],
              const SizedBox(height: 24),
              FilledButton(
                onPressed: _verificationEnCours ? null : _verifier,
                child: _verificationEnCours
                    ? const SizedBox(
                        height: 20,
                        width: 20,
                        child: CircularProgressIndicator(strokeWidth: 2))
                    : Text(context.t.commonContinue),
              ),
              const SizedBox(height: 16),
              Center(
                child: TextButton(
                  onPressed: _secondesRestantes > 0 ? null : _redemander,
                  child: Text(_secondesRestantes > 0
                      ? context.t.otpResendIn(_secondesRestantes)
                      : context.t.otpResend),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
