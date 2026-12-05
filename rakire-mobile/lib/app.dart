import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/errors/api_error.dart';
import 'core/theme/app_theme.dart';
import 'features/auth/application/auth_controller.dart';
import 'features/auth/domain/me.dart';
import 'features/auth/presentation/phone_screen.dart';
import 'features/home/presentation/home_shell.dart';
import 'features/push/application/push_controller.dart';
import 'l10n/l10n.dart';

class RakireApp extends ConsumerWidget {
  const RakireApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    // La langue est celle du compte, tenue par le serveur : elle suit l'utilisateur d'un
    // téléphone à l'autre. Avant la connexion, le français.
    final langue = Langue.depuis(
        ref.watch(authControllerProvider.select((s) => s.value?.language)));
    // Tenu en vie avec l'application : il suit chaque connexion et chaque déconnexion.
    ref.listen(pushControllerProvider, (_, _) {});
    return MaterialApp(
      title: 'Rakiré',
      debugShowCheckedModeBanner: false,
      theme: AppTheme.sombre,
      locale: langue.locale,
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: delegues,
      builder: (context, enfant) {
        retenirLesTextes(context.t);
        return enfant!;
      },
      home: const RevenirALaRacine(child: _Racine()),
    );
  }
}

/// Ferme tous les écrans empilés quand **l'identité** change : connexion, déconnexion,
/// session expirée.
///
/// La racine choisit entre connexion et fil, mais les écrans poussés par-dessus — le code
/// SMS, l'inscription, les réglages — ne dépendent pas d'elle et restaient affichés. Après
/// un code accepté, l'écran du code restait donc visible ; un second appui sur
/// « Continuer » renvoyait le code, déjà consommé, et le serveur répondait « code
/// expiré » à quelqu'un de connecté. Dans l'autre sens, se déconnecter depuis les réglages
/// laissait les réglages du compte précédent à l'écran.
///
/// Seul un changement de **compte** compte : modifier son profil remplace l'objet `Me`
/// sans rien fermer.
class RevenirALaRacine extends ConsumerWidget {
  const RevenirALaRacine({super.key, required this.child});

  final Widget child;

  /// Vrai si le compte connecté a changé entre deux états connus.
  static bool identiteChangee(AsyncValue<Me?>? avant, AsyncValue<Me?> apres) {
    if (avant == null || !avant.hasValue || !apres.hasValue) return false;
    return avant.value?.user.id != apres.value?.user.id;
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    ref.listen(authControllerProvider, (avant, apres) {
      if (!identiteChangee(avant, apres)) return;
      // Après l'image en cours : la racine doit d'abord avoir basculé.
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (context.mounted) Navigator.of(context).popUntil((r) => r.isFirst);
      });
    });
    return child;
  }
}

/// Décide de l'écran d'accueil selon l'état de la session.
///
/// Tant que les jetons sont en cours de relecture, on ne montre **ni** le fil **ni** la
/// connexion : afficher l'écran de connexion à quelqu'un qui est déjà connecté, même une
/// demi-seconde, donne l'impression d'avoir été déconnecté.
class _Racine extends ConsumerWidget {
  const _Racine();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(authControllerProvider);

    return session.when(
      loading: () => const _Demarrage(),
      error: (erreur, _) => _Panne(
        message: erreur is ApiError
            ? erreur.message
            : context.t.appServerUnreachable,
        reessayer: () => ref.invalidate(authControllerProvider),
      ),
      data: (me) => me == null ? const PhoneScreen() : const HomeShell(),
    );
  }
}

class _Demarrage extends StatelessWidget {
  const _Demarrage();

  @override
  Widget build(BuildContext context) {
    return const Scaffold(
      body: Center(child: CircularProgressIndicator()),
    );
  }
}

/// Le serveur est injoignable au démarrage.
///
/// Écran distinct de la connexion : les jetons n'ont pas été effacés, il n'y a rien à
/// refaire d'autre que réessayer quand le réseau revient.
class _Panne extends StatelessWidget {
  const _Panne({required this.message, required this.reessayer});

  final String message;
  final VoidCallback reessayer;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.wifi_off, size: 48),
              const SizedBox(height: 16),
              Text(message, textAlign: TextAlign.center),
              const SizedBox(height: 24),
              FilledButton(
                  onPressed: reessayer, child: Text(context.t.commonRetry)),
            ],
          ),
        ),
      ),
    );
  }
}
