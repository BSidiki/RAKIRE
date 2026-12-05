import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/domain/video.dart';
import '../domain/duel.dart';
import '../../../l10n/l10n.dart';

/// Choisir une de mes vidéos à engager dans un duel.
///
/// Seules les vidéos **publiques et publiées** sont proposées : un duel se regarde et se
/// vote en public, et le serveur refuse les autres. Les montrer grisées ne ferait
/// qu'inviter à un essai voué à l'échec ; on dit plutôt pourquoi elles manquent.
Future<FeedVideo?> choisirMaVideo(BuildContext context, {required String titre}) {
  return showModalBottomSheet<FeedVideo>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (_) => FractionallySizedBox(
      heightFactor: 0.75,
      child: _ChoixVideo(titre: titre),
    ),
  );
}

class _ChoixVideo extends ConsumerStatefulWidget {
  const _ChoixVideo({required this.titre});

  final String titre;

  @override
  ConsumerState<_ChoixVideo> createState() => _ChoixVideoState();
}

class _ChoixVideoState extends ConsumerState<_ChoixVideo> {
  List<MaVideo>? _videos;
  String? _erreur;

  @override
  void initState() {
    super.initState();
    _charger();
  }

  Future<void> _charger() async {
    final moi = ref.read(authControllerProvider).value?.user.username;
    if (moi == null) return;
    setState(() => _erreur = null);
    try {
      final videos = await ref.read(rakireApiProvider).mesVideos(moi);
      if (mounted) setState(() => _videos = videos);
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final videos = _videos;
    final engageables = videos?.where((v) => v.engageable).toList() ?? const [];
    final ecartees = (videos?.length ?? 0) - engageables.length;

    Widget contenu;
    if (_erreur != null) {
      contenu = Center(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Text(_erreur!, textAlign: TextAlign.center),
          const SizedBox(height: 12),
          OutlinedButton(onPressed: _charger, child: Text(context.t.commonRetry)),
        ]),
      );
    } else if (videos == null) {
      contenu = const Center(child: CircularProgressIndicator());
    } else if (engageables.isEmpty) {
      contenu = Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            context.t.duelNoEligibleVideo,
            textAlign: TextAlign.center,
            style: texte.bodyMedium,
          ),
        ),
      );
    } else {
      contenu = GridView.builder(
        padding: const EdgeInsets.all(12),
        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: 3,
          childAspectRatio: 9 / 16,
          crossAxisSpacing: 6,
          mainAxisSpacing: 6,
        ),
        itemCount: engageables.length,
        itemBuilder: (context, i) {
          final video = engageables[i].video;
          return Semantics(
            button: true,
            label: video.caption ?? context.t.duelVideoNumber(i + 1),
            child: InkWell(
              onTap: () => Navigator.of(context).pop(video),
              borderRadius: BorderRadius.circular(8),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(8),
                child: Stack(fit: StackFit.expand, children: [
                  Container(color: RakireColors.surface),
                  if (video.thumbnailUrl != null)
                    Image.network(video.thumbnailUrl!,
                        fit: BoxFit.cover,
                        errorBuilder: (_, _, _) => const SizedBox.shrink()),
                  if (video.caption != null)
                    Positioned(
                      left: 6,
                      right: 6,
                      bottom: 6,
                      child: Text(video.caption!,
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(fontSize: 11, shadows: [
                            Shadow(blurRadius: 3, color: Colors.black),
                          ])),
                    ),
                ]),
              ),
            ),
          );
        },
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 20),
          child: Text(widget.titre, style: texte.titleLarge),
        ),
        if (ecartees > 0)
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 4, 20, 0),
            child: Text(
              context.t.duelHiddenVideos(ecartees),
              style: texte.bodySmall,
            ),
          ),
        Expanded(child: contenu),
      ],
    );
  }
}
