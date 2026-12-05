import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:video_player/video_player.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/nombres.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../feed/application/feed_controller.dart';
import '../../feed/presentation/video_grid.dart';
import '../../profile/presentation/profile_screen.dart';
import '../../moderation/domain/report.dart';
import '../../moderation/presentation/report_sheet.dart';
import '../domain/sound.dart';
import '../../../l10n/l10n.dart';

/// La fiche d'un son, relue à chaque ouverture : son compteur bouge.
final soundProvider = FutureProvider.autoDispose.family<Sound?, String>(
    (ref, id) => ref.watch(soundsApiProvider).son(id));

/// La page d'un son : son titre, son créateur, et les vidéos qui le reprennent.
class SoundScreen extends ConsumerWidget {
  const SoundScreen({super.key, required this.soundId});

  final String soundId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final son = ref.watch(soundProvider(soundId));
    return Scaffold(
      appBar: AppBar(title: Text(context.t.soundTitle), actions: [
        IconButton(
          tooltip: context.t.soundReport,
          icon: const Icon(Icons.flag_outlined),
          onPressed: () => signaler(context, CibleSignalement(TypeDeCible.son, soundId)),
        ),
      ]),
      body: switch (son) {
        AsyncData(value: null) => Center(
            child: Padding(
              padding: const EdgeInsets.all(32),
              child: Text(context.t.soundUnavailable, textAlign: TextAlign.center),
            ),
          ),
        AsyncData(value: final Sound s) => GrilleDeVideos(
            provider: soundFeedProvider(soundId),
            entete: _Entete(son: s),
            vide: context.t.soundNoVideos,
          ),
        AsyncError(:final error) => Center(
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              Text(error is ApiError ? error.message : ApiError.reseau.message,
                  textAlign: TextAlign.center),
              const SizedBox(height: 12),
              OutlinedButton(
                  onPressed: () => ref.invalidate(soundProvider(soundId)),
                  child: Text(context.t.commonRetry)),
            ]),
          ),
        _ => const Center(child: CircularProgressIndicator()),
      },
    );
  }
}

class _Entete extends StatelessWidget {
  const _Entete({required this.son});

  final Sound son;

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final proprietaire = son.owner;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 12),
      child: Row(children: [
        Container(
          width: 88,
          height: 88,
          decoration: BoxDecoration(
            color: RakireColors.indigo,
            borderRadius: BorderRadius.circular(12),
          ),
          child: const Icon(Icons.music_note, size: 44, color: RakireColors.soleil),
        ),
        const SizedBox(width: 16),
        Expanded(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(son.title,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(
                    fontFamily: AppTheme.policeTitres,
                    fontWeight: FontWeight.w800,
                    fontSize: 20)),
            if (son.auteur != null)
              GestureDetector(
                onTap: proprietaire == null
                    ? null
                    : () => Navigator.of(context).push(MaterialPageRoute(
                        builder: (_) => ProfileScreen(username: proprietaire.username))),
                child: Text(son.auteur!, style: texte.bodyMedium),
              ),
            Text(
              context.t.soundUseCount(son.useCount, nombreCourt(son.useCount)),
              style: texte.bodySmall,
            ),
            const SizedBox(height: 8),
            _Ecoute(url: son.audioUrl),
          ]),
        ),
      ]),
    );
  }
}

/// « Écouter » : l'extrait audio seul, plus léger que la vidéo qui le porte.
///
/// Rien ne se télécharge avant le premier appui, et le lecteur meurt avec la page.
class _Ecoute extends StatefulWidget {
  const _Ecoute({required this.url});

  final String url;

  @override
  State<_Ecoute> createState() => _EcouteState();
}

class _EcouteState extends State<_Ecoute> {
  VideoPlayerController? _lecteur;
  bool _preparation = false;
  bool _echec = false;

  @override
  void dispose() {
    _lecteur?.removeListener(_rafraichir);
    _lecteur?.dispose();
    super.dispose();
  }

  void _rafraichir() {
    if (mounted) setState(() {});
  }

  Future<void> _basculer() async {
    final lecteur = _lecteur;
    if (lecteur != null) {
      final fini = lecteur.value.position >= lecteur.value.duration;
      if (lecteur.value.isPlaying) {
        await lecteur.pause();
      } else {
        if (fini) await lecteur.seekTo(Duration.zero);
        await lecteur.play();
      }
      return;
    }
    setState(() {
      _preparation = true;
      _echec = false;
    });
    final nouveau = VideoPlayerController.networkUrl(Uri.parse(widget.url));
    try {
      await nouveau.initialize();
      if (!mounted) {
        await nouveau.dispose();
        return;
      }
      nouveau.addListener(_rafraichir);
      setState(() {
        _lecteur = nouveau;
        _preparation = false;
      });
      await nouveau.play();
    } catch (_) {
      await nouveau.dispose();
      if (mounted) {
        setState(() {
          _preparation = false;
          _echec = true;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final enLecture = _lecteur?.value.isPlaying ?? false;
    return Row(children: [
      FilledButton.icon(
        style: FilledButton.styleFrom(
          backgroundColor: RakireColors.laterite,
          foregroundColor: RakireColors.coton,
          visualDensity: VisualDensity.compact,
        ),
        onPressed: _preparation ? null : _basculer,
        icon: _preparation
            ? const SizedBox(
                width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
            : Icon(enLecture ? Icons.pause : Icons.play_arrow),
        label: Text(enLecture ? context.t.soundPause : context.t.soundListen),
      ),
      if (_echec) ...[
        const SizedBox(width: 8),
        Flexible(
          child: Text(context.t.soundListenFailed,
              style: Theme.of(context).textTheme.bodySmall),
        ),
      ],
    ]);
  }
}
