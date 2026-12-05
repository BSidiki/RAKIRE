import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_svg/flutter_svg.dart';

import '../../../core/network/connection_watcher.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/presentation/feed_screen.dart';
import '../../notifications/application/notifications_controller.dart';
import '../../messaging/application/messaging_controllers.dart';
import '../../messaging/presentation/inbox_screen.dart';
import '../../offline/application/offline_controller.dart';
import '../../profile/presentation/profile_screen.dart';
import '../../push/application/push_controller.dart';
import '../../push/domain/push.dart';
import '../../profile/presentation/settings_screen.dart';
import '../../rakire/application/rakire_controllers.dart';
import '../../rakire/presentation/duel_screen.dart';
import '../../rakire/presentation/rakire_tab.dart';
import '../../upload/presentation/publish_screen.dart';
import '../../../l10n/l10n.dart';

/// Les onglets de la barre du bas. La création n'en est pas un : elle s'ouvre par-dessus.
enum HomeTab { accueil, rakire, alertes, profil }

/// L'application une fois connecté : les onglets et la barre du bas de la maquette.
class HomeShell extends ConsumerStatefulWidget {
  const HomeShell({super.key});

  @override
  ConsumerState<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends ConsumerState<HomeShell> {
  HomeTab _actif = HomeTab.accueil;

  /// Onglets déjà ouverts. Un onglet n'est construit qu'à sa première visite : le profil,
  /// par exemple, se chargerait sinon par le réseau au lancement, même jamais consulté.
  final Set<HomeTab> _visites = {HomeTab.accueil};

  final List<StreamSubscription<PushRecu>> _push = [];

  @override
  void dispose() {
    for (final a in _push) {
      a.cancel();
    }
    super.dispose();
  }

  /// Les notifications push : touchées, elles ouvrent leur cible ; reçues application
  /// ouverte, un bandeau les montre — le système ne le fait pas dans ce cas.
  Future<void> _ecouterLePush() async {
    final messagerie = ref.read(messagerieProvider);
    _push
      ..add(messagerie.ouvertes.listen(_ouvrir))
      ..add(messagerie.auPremierPlan.listen(_montrer));
    final initiale = await messagerie.ouvertureInitiale();
    if (initiale != null && mounted) _ouvrir(initiale);
  }

  void _montrer(PushRecu p) {
    final texte = p.corps ?? p.titre;
    if (texte == null || !mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
      content: Text(texte),
      action: SnackBarAction(label: context.t.pushOpen, onPressed: () => _ouvrir(p)),
    ));
  }

  void _ouvrir(PushRecu p) {
    if (!mounted) return;
    Navigator.of(context).popUntil((r) => r.isFirst);
    final duel = p.duelId;
    if (duel != null) {
      Navigator.of(context)
          .push(MaterialPageRoute(builder: (_) => DuelScreen(duelId: duel)));
    } else {
      _aller(HomeTab.alertes);
    }
  }

  @override
  void initState() {
    super.initState();
    // Le temps réel démarre avec la session, pour que la pastille vive même quand on ne
    // regarde pas les alertes. Après la première image : pas de provider modifié pendant
    // une construction.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      ref.read(notificationsControllerProvider.notifier).ecouter();
      ref.read(offlineControllerProvider.notifier).demarrer();
      // Seul l'abonnement démarre : la liste des conversations attend qu'on l'ouvre.
      ref.read(conversationsProvider.notifier).ecouter();
      _ecouterLePush();
    });
  }

  void _aller(HomeTab onglet) {
    setState(() {
      _actif = onglet;
      _visites.add(onglet);
    });
    if (onglet == HomeTab.alertes) {
      ref.read(notificationsControllerProvider.notifier).ouvrir();
    }
    // Revenir sur l'onglet Rakiré relit invitations et scores : ils changent sans nous.
    if (onglet == HomeTab.rakire && ref.exists(rakireHubProvider)) {
      ref.read(rakireHubProvider.notifier).rafraichir();
    }
  }

  /// Une fois, en Wi-Fi, si le préchargement n'a jamais été réglé : on le propose.
  ///
  /// Il est désactivé par défaut — occuper de l'espace sur le téléphone de quelqu'un se
  /// demande —, mais personne ne va fouiller les réglages pour une fonction qu'il ignore.
  void _peutEtreInviter() {
    final hl = ref.read(offlineControllerProvider);
    final wifi = ref.read(connectionProvider).value == ConnectionKind.gratuite;
    if (!hl.charge || hl.reglages.actif || hl.reglages.invitationVue || !wifi) return;
    ref.read(offlineControllerProvider.notifier).marquerInvitationVue();
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
      duration: const Duration(seconds: 12),
      content: Text(context.t.offlineInvitation),
      action: SnackBarAction(
        label: context.t.offlineInvitationAction,
        onPressed: () => Navigator.of(context)
            .push(MaterialPageRoute(builder: (_) => const SettingsScreen())),
      ),
    ));
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(offlineControllerProvider, (_, _) => _peutEtreInviter());
    ref.listen(connectionProvider, (_, _) => _peutEtreInviter());
    final moi = ref.watch(authControllerProvider).value?.user.username;
    // Observé ici : c'est ce qui tient le contrôleur, et son abonnement, en vie pendant
    // toute la session.
    final nonLues = ref.watch(notificationsControllerProvider).nonLues;
    // Tient la messagerie, et son abonnement, en vie pendant toute la session.
    ref.watch(conversationsProvider.select((_) => 0));

    Widget page(HomeTab onglet, Widget Function() construire) =>
        _visites.contains(onglet) ? construire() : const SizedBox.shrink();

    return Scaffold(
      body: IndexedStack(
        index: _actif.index,
        children: [
          // Le fil reste monté pour garder sa position, mais s'arrête quand on le quitte.
          FeedScreen(visible: _actif == HomeTab.accueil),
          page(HomeTab.rakire, () => const RakireTab()),
          page(HomeTab.alertes, () => const InboxScreen()),
          page(HomeTab.profil,
              () => moi == null ? const SizedBox.shrink() : ProfileScreen(username: moi)),
        ],
      ),
      bottomNavigationBar: _BarreDuBas(
        actif: _actif,
        nonLues: nonLues,
        onOnglet: _aller,
        onCreer: () => Navigator.of(context)
            .push(MaterialPageRoute(builder: (_) => const PublishScreen())),
      ),
    );
  }
}

/// La barre du bas de la maquette : Accueil, Rakiré, +, Alertes, Profil.
class _BarreDuBas extends StatelessWidget {
  const _BarreDuBas({
    required this.actif,
    required this.onOnglet,
    required this.onCreer,
    this.nonLues = 0,
  });

  final HomeTab actif;
  final int nonLues;
  final ValueChanged<HomeTab> onOnglet;
  final VoidCallback onCreer;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: const BoxDecoration(
        color: RakireColors.fond,
        border: Border(top: BorderSide(color: RakireColors.trait)),
      ),
      child: SafeArea(
        top: false,
        child: SizedBox(
          height: 72,
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceAround,
            children: [
              _entree(HomeTab.accueil, context.t.tabHome,
                  const Icon(Icons.home, size: 24, color: RakireColors.coton)),
              _entree(
                HomeTab.rakire,
                context.t.tabRakire,
                SvgPicture.asset('assets/brand/rakire-symbole.svg',
                    width: 28, height: 23),
              ),
              _boutonCreer(context),
              _entree(
                HomeTab.alertes,
                nonLues == 0 ? context.t.tabAlerts : context.t.tabAlertsUnread(nonLues),
                Badge(
                  isLabelVisible: nonLues > 0,
                  backgroundColor: RakireColors.laterite,
                  textColor: RakireColors.coton,
                  label: Text(nonLues > 9 ? '9+' : '$nonLues'),
                  child: const Icon(Icons.notifications_none,
                      size: 24, color: RakireColors.coton),
                ),
                texte: context.t.tabAlerts,
              ),
              _entree(
                HomeTab.profil,
                context.t.tabProfile,
                const Icon(Icons.person_outline, size: 24, color: RakireColors.coton),
              ),
            ],
          ),
        ),
      ),
    );
  }

  /// [libelle] est lu par le lecteur d'écran ; [texte], s'il est donné, est affiché.
  Widget _entree(HomeTab onglet, String libelle, Widget icone, {String? texte}) {
    final choisi = onglet == actif;
    return Semantics(
      button: true,
      selected: choisi,
      label: libelle,
      child: InkResponse(
        onTap: () => onOnglet(onglet),
        radius: 32,
        child: Opacity(
          opacity: choisi ? 1 : 0.72,
          child: SizedBox(
            width: 56,
            height: 48,
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                icone,
                const SizedBox(height: 4),
                Text(texte ?? libelle,
                    style: TextStyle(
                      fontSize: 11,
                      fontWeight: choisi ? FontWeight.w600 : FontWeight.w500,
                    )),
              ],
            ),
          ),
        ),
      ),
    );
  }

  /// Le « + » de création : rouge latérite, décalé d'une ombre jaune, les deux bulles du logo.
  Widget _boutonCreer(BuildContext context) {
    return Semantics(
      button: true,
      label: context.t.tabCreate,
      child: GestureDetector(
        onTap: onCreer,
        child: Container(
          width: 52,
          height: 36,
          decoration: BoxDecoration(
            color: RakireColors.laterite,
            borderRadius: BorderRadius.circular(12),
            boxShadow: const [
              BoxShadow(color: RakireColors.soleil, offset: Offset(-5, 0)),
            ],
          ),
          alignment: Alignment.center,
          child: const Icon(Icons.add, size: 26, color: RakireColors.coton),
        ),
      ),
    );
  }
}
