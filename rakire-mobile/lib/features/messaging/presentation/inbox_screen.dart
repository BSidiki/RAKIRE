import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../../core/format/dates.dart';
import '../../../core/theme/app_theme.dart';
import '../../notifications/presentation/notifications_screen.dart';
import '../application/messaging_controllers.dart';
import '../domain/messaging.dart';
import 'chat_screen.dart';
import '../../../l10n/l10n.dart';

/// L'onglet « Alertes » : une boîte de réception à deux volets, notifications et messages.
///
/// La messagerie n'a pas d'entrée à elle dans la barre du bas, déjà pleine : elle vit ici,
/// comme sur TikTok. Les conversations ne sont chargées qu'à l'ouverture du volet.
class InboxScreen extends ConsumerStatefulWidget {
  const InboxScreen({super.key});

  @override
  ConsumerState<InboxScreen> createState() => _InboxScreenState();
}

class _InboxScreenState extends ConsumerState<InboxScreen>
    with SingleTickerProviderStateMixin {
  late final TabController _onglets = TabController(length: 2, vsync: this)
    ..addListener(_changement);

  /// Les conversations ne se chargent qu'à l'ouverture du volet « Messages ».
  void _changement() {
    if (_onglets.index == 1) ref.read(conversationsProvider.notifier).ouvrir();
  }

  @override
  void dispose() {
    _onglets.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final nonLus = ref.watch(conversationsProvider.select((e) => e.nonLus));
    return Scaffold(
      appBar: AppBar(
        automaticallyImplyLeading: false,
        title: Text(context.t.inboxTitle),
        bottom: TabBar(
          controller: _onglets,
          indicatorColor: RakireColors.soleil,
          tabs: [
            Tab(text: context.t.inboxTabNotifications),
            Tab(
              child: Badge(
                isLabelVisible: nonLus > 0,
                backgroundColor: RakireColors.laterite,
                label: Text(nonLus > 9 ? '9+' : '$nonLus'),
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 8),
                  child: Text(context.t.inboxTabMessages),
                ),
              ),
            ),
          ],
        ),
      ),
      body: TabBarView(
        controller: _onglets,
        children: const [
          NotificationsScreen(enTete: false),
          _Conversations(),
        ],
      ),
    );
  }
}

class _Conversations extends ConsumerWidget {
  const _Conversations();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final etat = ref.watch(conversationsProvider);
    final controleur = ref.read(conversationsProvider.notifier);

    if (!etat.charge) {
      return etat.erreur != null
          ? _Vide(etat.erreur!, action: controleur.rafraichir)
          : const Center(child: CircularProgressIndicator());
    }
    return RefreshIndicator(
      onRefresh: controleur.rafraichir,
      child: etat.items.isEmpty
          ? ListView(children: [
              const SizedBox(height: 120),
              _Vide(context.t.inboxEmpty),
            ])
          : NotificationListener<ScrollNotification>(
              onNotification: (n) {
                if (n.metrics.extentAfter < 300) controleur.chargerLaSuite();
                return false;
              },
              child: ListView.builder(
                itemCount: etat.items.length,
                itemBuilder: (context, i) => _Ligne(etat.items[i]),
              ),
            ),
    );
  }
}

class _Ligne extends StatelessWidget {
  const _Ligne(this.conversation);

  final Conversation conversation;

  @override
  Widget build(BuildContext context) {
    final c = conversation;
    final texte = Theme.of(context).textTheme;
    final nonLu = c.nonLus > 0;
    return ListTile(
      onTap: () => ouvrirConversation(context, c.autre, conversationId: c.id),
      leading: Avatar(c.autre),
      title: Row(children: [
        Flexible(
          child: Text(c.autre.displayName,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(fontWeight: nonLu ? FontWeight.w700 : FontWeight.w500)),
        ),
        if (c.sourdine) ...[
          const SizedBox(width: 4),
          const Icon(Icons.notifications_off_outlined, size: 14),
        ],
      ]),
      subtitle: Text(c.dernier?.apercu ?? '@${c.autre.username}',
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: nonLu ? const TextStyle(color: RakireColors.coton) : null),
      trailing: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          if (c.dernierMessageLe != null) Text(ilYa(c.dernierMessageLe!), style: texte.bodySmall),
          if (nonLu) ...[
            const SizedBox(height: 4),
            CircleAvatar(
              radius: 9,
              backgroundColor: c.sourdine ? RakireColors.trait : RakireColors.laterite,
              child: Text(c.nonLus > 9 ? '9+' : '${c.nonLus}',
                  style: const TextStyle(fontSize: 10, color: RakireColors.coton)),
            ),
          ],
        ],
      ),
    );
  }
}

/// L'avatar d'une personne, ou son initiale.
class Avatar extends StatelessWidget {
  const Avatar(this.user, {super.key, this.rayon = 22});

  final AppUser user;
  final double rayon;

  @override
  Widget build(BuildContext context) {
    return CircleAvatar(
      radius: rayon,
      backgroundColor: RakireColors.indigo,
      backgroundImage: user.avatarUrl == null ? null : NetworkImage(user.avatarUrl!),
      child: user.avatarUrl != null
          ? null
          : Text(user.displayName.characters.take(1).toString(),
              style: const TextStyle(
                  fontFamily: AppTheme.policeTitres,
                  fontWeight: FontWeight.w800,
                  color: RakireColors.soleil)),
    );
  }
}

class _Vide extends StatelessWidget {
  const _Vide(this.texte, {this.action});

  final String texte;
  final Future<void> Function()? action;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.all(32),
      child: Column(mainAxisSize: MainAxisSize.min, children: [
        const Icon(Icons.chat_bubble_outline, size: 48),
        const SizedBox(height: 16),
        Text(texte, textAlign: TextAlign.center),
        if (action != null) ...[
          const SizedBox(height: 12),
          OutlinedButton(onPressed: action, child: Text(context.t.commonRetry)),
        ],
      ]),
    );
  }
}
