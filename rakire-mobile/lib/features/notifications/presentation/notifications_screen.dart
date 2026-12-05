import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/format/dates.dart';
import '../../../core/theme/app_theme.dart';
import '../../messaging/presentation/chat_screen.dart';
import '../../profile/presentation/profile_screen.dart';
import '../../rakire/presentation/duel_screen.dart';
import '../application/notifications_controller.dart';
import '../domain/app_notification.dart';
import '../../../l10n/l10n.dart';

/// L'onglet « Alertes » : nouveaux abonnés, j'aime, commentaires, réponses…
class NotificationsScreen extends ConsumerStatefulWidget {
  const NotificationsScreen({super.key, this.enTete = true});

  /// Faux quand l'écran est un volet de la boîte de réception, qui porte le titre.
  final bool enTete;

  @override
  ConsumerState<NotificationsScreen> createState() => _NotificationsScreenState();
}

class _NotificationsScreenState extends ConsumerState<NotificationsScreen> {
  final _defilement = ScrollController();

  @override
  void initState() {
    super.initState();
    _defilement.addListener(() {
      final p = _defilement.position;
      if (p.maxScrollExtent - p.pixels < 400) {
        ref.read(notificationsControllerProvider.notifier).chargerLaSuite();
      }
    });
  }

  @override
  void dispose() {
    _defilement.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(notificationsControllerProvider);
    final controleur = ref.read(notificationsControllerProvider.notifier);

    final liste = RefreshIndicator(
      onRefresh: controleur.rafraichir,
      child: _corps(etat),
    );
    if (!widget.enTete) return liste;
    return Scaffold(
      appBar: AppBar(automaticallyImplyLeading: false, title: Text(context.t.tabAlerts)),
      body: liste,
    );
  }

  Widget _corps(NotificationsState etat) {
    if (!etat.charge && etat.chargement) {
      return const Center(child: CircularProgressIndicator());
    }
    if (etat.items.isEmpty) {
      // ListView pour que le geste « tirer pour actualiser » fonctionne aussi à vide.
      return ListView(
        controller: _defilement,
        physics: const AlwaysScrollableScrollPhysics(),
        children: [
          const SizedBox(height: 120),
          const Icon(Icons.notifications_none, size: 48),
          const SizedBox(height: 16),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 32),
            child: Text(
              etat.erreur ?? context.t.notificationEmpty,
              textAlign: TextAlign.center,
            ),
          ),
        ],
      );
    }
    return ListView.separated(
      controller: _defilement,
      physics: const AlwaysScrollableScrollPhysics(),
      itemCount: etat.items.length + (etat.hasMore ? 1 : 0),
      separatorBuilder: (_, __) => const Divider(height: 1),
      itemBuilder: (context, index) {
        if (index >= etat.items.length) {
          return const Padding(
            padding: EdgeInsets.all(16),
            child: Center(child: CircularProgressIndicator()),
          );
        }
        return _ligne(etat.items[index]);
      },
    );
  }

  Widget _ligne(AppNotification n) {
    return Material(
      // Surlignage des non-lues, conservé le temps de cette consultation.
      color: n.read ? Colors.transparent : RakireColors.surface,
      child: ListTile(
        onTap: _destination(context, n),
        leading: _vignette(n),
        title: Text(n.text, style: Theme.of(context).textTheme.bodyMedium),
        subtitle: Text(ilYa(n.createdAt),
            style: Theme.of(context).textTheme.bodySmall),
        trailing: n.read
            ? null
            : const CircleAvatar(radius: 4, backgroundColor: RakireColors.soleil),
      ),
    );
  }

  /// Où mène une notification : le duel pour un duel, sinon le profil de son auteur.
  VoidCallback? _destination(BuildContext context, AppNotification n) {
    final cible = n.targetId;
    if (n.targetType == 'DUEL' && cible != null) {
      return () => Navigator.of(context).push(
          MaterialPageRoute(builder: (_) => DuelScreen(duelId: cible)));
    }
    final acteur = n.actor;
    if (acteur == null) return null;
    // « … vous a écrit » : on ouvre la conversation plutôt que le profil.
    if (n.type == 'MESSAGE') return () => ouvrirConversation(context, acteur);
    return () => Navigator.of(context).push(MaterialPageRoute(
          builder: (_) => ProfileScreen(username: acteur.username),
        ));
  }

  /// L'avatar de l'acteur, marqué d'une petite icône qui dit ce qu'il a fait.
  Widget _vignette(AppNotification n) {
    final acteur = n.actor;
    return SizedBox(
      width: 44,
      height: 44,
      child: Stack(
        children: [
          CircleAvatar(
            radius: 20,
            backgroundColor: RakireColors.indigo,
            backgroundImage:
                acteur?.avatarUrl == null ? null : NetworkImage(acteur!.avatarUrl!),
            child: acteur == null
                ? const Icon(Icons.campaign, color: RakireColors.soleil)
                : acteur.avatarUrl != null
                    ? null
                    : Text(acteur.displayName.characters.take(1).toString(),
                        style: const TextStyle(
                            fontFamily: AppTheme.policeTitres,
                            fontWeight: FontWeight.w800,
                            color: RakireColors.soleil)),
          ),
          Positioned(
            right: 0,
            bottom: 0,
            child: Container(
              padding: const EdgeInsets.all(2),
              decoration: const BoxDecoration(
                  color: RakireColors.fond, shape: BoxShape.circle),
              child: Icon(_iconeDe(n.type), size: 14, color: _couleurDe(n.type)),
            ),
          ),
        ],
      ),
    );
  }

  static IconData _iconeDe(String type) => switch (type) {
        'NEW_FOLLOWER' => Icons.person_add,
        'LIKE' => Icons.favorite,
        'COMMENT' || 'REPLY' => Icons.mode_comment,
        'MENTION' => Icons.alternate_email,
        'GIFT' => Icons.card_giftcard,
        'LIVE_STARTED' => Icons.live_tv,
        'DUEL_INVITE' || 'DUEL_ACCEPTED' || 'DUEL_RESULT' => Icons.forum,
        'MESSAGE' => Icons.mail,
        _ => Icons.notifications,
      };

  static Color _couleurDe(String type) => switch (type) {
        'LIKE' => RakireColors.laterite,
        'NEW_FOLLOWER' => RakireColors.soleil,
        _ => RakireColors.coton,
      };
}
