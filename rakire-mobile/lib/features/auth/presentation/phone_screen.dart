import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/config/app_config.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/theme/rakire_logo.dart';
import '../application/auth_controller.dart';
import 'otp_screen.dart';
import '../../../l10n/l10n.dart';

/// Première étape : le numéro de téléphone.
///
/// L'indicatif du Burkina est préréglé et affiché séparément du champ : l'utilisateur tape
/// son numéro comme il le dit, et l'application le met au format E.164 attendu par le
/// serveur. Une erreur de format ici coûterait un SMS pour rien.
class PhoneScreen extends ConsumerStatefulWidget {
  const PhoneScreen({super.key});

  @override
  ConsumerState<PhoneScreen> createState() => _PhoneScreenState();
}

class _PhoneScreenState extends ConsumerState<PhoneScreen> {
  static const String _indicatif = '+226';

  final _controleur = TextEditingController();
  bool _envoiEnCours = false;
  String? _erreur;

  @override
  void dispose() {
    _controleur.dispose();
    super.dispose();
  }

  /// Le numéro au format attendu par le serveur, ou `null` s'il est inutilisable.
  String? get _numeroComplet {
    final chiffres = _controleur.text.replaceAll(RegExp(r'\D'), '');
    if (chiffres.length < 8) {
      return null;
    }
    return '$_indicatif$chiffres';
  }

  Future<void> _envoyer() async {
    final numero = _numeroComplet;
    if (numero == null) {
      setState(() => _erreur = context.t.phoneIncomplete);
      return;
    }

    setState(() {
      _envoiEnCours = true;
      _erreur = null;
    });

    try {
      final demande =
          await ref.read(authControllerProvider.notifier).demanderCode(numero);
      if (!mounted) return;
      Navigator.of(context).push(MaterialPageRoute(
        builder: (_) => OtpScreen(
          telephone: numero,
          secondesAvantNouvelEnvoi: demande.retryAfterSeconds,
        ),
      ));
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    } finally {
      if (mounted) setState(() => _envoiEnCours = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    // Fond indigo : c'est celui de l'écran d'ouverture et celui que le guide prévoit pour
    // le logo sur fond sombre. Le logo s'y fond sans cadre, et l'on passe de l'ouverture à
    // la connexion sans changement de couleur.
    return Scaffold(
      backgroundColor: RakireColors.indigo,
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Spacer(),
              const Center(child: RakireLogo.complet(largeur: 220)),
              const SizedBox(height: 8),
              Center(
                child: Text(context.t.phoneTagline, textAlign: TextAlign.center),
              ),
              const SizedBox(height: 40),
              Text(context.t.phoneLabel),
              const SizedBox(height: 8),
              Row(
                children: [
                  Container(
                    padding:
                        const EdgeInsets.symmetric(horizontal: 16, vertical: 18),
                    decoration: BoxDecoration(
                      color: Theme.of(context).colorScheme.surface,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const Text(_indicatif),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: TextField(
                      controller: _controleur,
                      keyboardType: TextInputType.phone,
                      autofocus: true,
                      inputFormatters: [
                        FilteringTextInputFormatter.digitsOnly,
                        LengthLimitingTextInputFormatter(12),
                      ],
                      decoration: const InputDecoration(hintText: '70 00 00 00'),
                      onSubmitted: (_) => _envoyer(),
                    ),
                  ),
                ],
              ),
              if (_erreur != null) ...[
                const SizedBox(height: 12),
                Text(_erreur!,
                    style: TextStyle(color: Theme.of(context).colorScheme.error)),
              ],
              const SizedBox(height: 24),
              FilledButton(
                onPressed: _envoiEnCours ? null : _envoyer,
                child: _envoiEnCours
                    ? const SizedBox(
                        height: 20,
                        width: 20,
                        child: CircularProgressIndicator(strokeWidth: 2))
                    : Text(context.t.phoneSendCode),
              ),
              const SizedBox(height: 16),
              Text(
                context.t.phoneNotice,
                style: Theme.of(context).textTheme.bodySmall,
              ),
              // En debug seulement : sans cela, une adresse de serveur erronee se
              // manifeste par un simple « pas de connexion », impossible a distinguer
              // d'un reseau coupe. Jamais affichee en release.
              if (kDebugMode) ...[
                const SizedBox(height: 12),
                Text(
                  'Serveur : ${AppConfig.apiBase}',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
                // Une adresse locale sur un telephone passe forcement par un tunnel USB,
                // qui tombe au moindre debranchement. « Pas de connexion » ne distingue
                // pas ce cas d'un vrai probleme de reseau : autant le dire ici.
                if (AppConfig.apiBase.contains('localhost'))
                  Text(
                    'via adb reverse — si rien ne passe : adb reverse tcp:8080 tcp:8080',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
              ],
              const Spacer(flex: 2),
            ],
          ),
        ),
      ),
    );
  }
}
