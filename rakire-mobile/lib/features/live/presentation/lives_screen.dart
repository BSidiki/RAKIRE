import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/format/nombres.dart';
import '../../../core/theme/app_theme.dart';
import '../../../l10n/l10n.dart';
import '../../auth/application/auth_controller.dart';
import '../../messaging/presentation/inbox_screen.dart' show Avatar;
import '../application/live_controllers.dart';
import '../domain/live.dart';
import 'live_host_screen.dart';
import 'live_viewer_screen.dart';
import 'live_widgets.dart';

/// Les directs en cours, et, pour qui en a le droit, de quoi passer en direct.
class LivesScreen extends ConsumerStatefulWidget {
  const LivesScreen({super.key});

  @override
  ConsumerState<LivesScreen> createState() => _LivesScreenState();
}

class _LivesScreenState extends ConsumerState<LivesScreen> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(directsProvider.notifier).demarrer();
    });
  }

  Future<void> _ouvrir(Widget ecran) async {
    await Navigator.of(context).push(MaterialPageRoute(builder: (_) => ecran));
    if (mounted) await ref.read(directsProvider.notifier).rafraichir();
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final etat = ref.watch(directsProvider);
    // Le serveur revérifie droit et âge ; le bouton n'est que la porte visible.
    final peutDiffuser = ref.watch(authControllerProvider).value?.user.liveEnabled ?? false;

    return Scaffold(
      appBar: AppBar(title: Text(t.livesTitle)),
      floatingActionButton: peutDiffuser
          ? FloatingActionButton.extended(
              icon: const Icon(Icons.sensors),
              label: Text(t.liveGoLive),
              onPressed: () => _ouvrir(const LiveHostScreen()),
            )
          : null,
      body: RefreshIndicator(
        onRefresh: ref.read(directsProvider.notifier).rafraichir,
        child: ListView(padding: const EdgeInsets.all(16), children: [
          Text(t.liveDataNoticeViewer, style: Theme.of(context).textTheme.bodySmall),
          const SizedBox(height: 12),
          if (etat.charge && etat.items.isEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 48),
              child: Column(children: [
                const Icon(Icons.sensors_off, size: 48),
                const SizedBox(height: 12),
                Text(t.livesEmpty, textAlign: TextAlign.center),
              ]),
            ),
          for (final d in etat.items)
            _CarteDeDirect(direct: d, onTap: () => _ouvrir(LiveViewerScreen(liveId: d.id))),
          if (etat.chargement)
            const Padding(padding: EdgeInsets.all(24), child: Center(child: CircularProgressIndicator())),
          if (etat.erreur != null)
            Center(
              child: TextButton(
                  onPressed: ref.read(directsProvider.notifier).rafraichir,
                  child: Text(t.commonRetry)),
            ),
        ]),
      ),
    );
  }
}

class _CarteDeDirect extends StatelessWidget {
  const _CarteDeDirect({required this.direct, required this.onTap});

  final Direct direct;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Card(
        color: RakireColors.surface,
        margin: const EdgeInsets.only(bottom: 10),
        child: ListTile(
          onTap: onTap,
          leading: Avatar(direct.hote, rayon: 22),
          title: Text(direct.titre ?? '@${direct.hote.username}',
              maxLines: 2, overflow: TextOverflow.ellipsis),
          subtitle: Text('@${direct.hote.username}'),
          trailing: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
            const PastilleEnDirect(),
            const SizedBox(height: 4),
            Text(context.t.liveViewersShort(nombreCourt(direct.spectateurs)),
                style: Theme.of(context).textTheme.bodySmall),
          ]),
        ),
      );
}
