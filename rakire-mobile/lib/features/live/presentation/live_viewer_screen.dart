import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:video_player/video_player.dart';

import '../../../l10n/l10n.dart';
import '../../auth/application/auth_controller.dart';
import '../../gifts/domain/gift.dart';
import '../../gifts/presentation/gift_sheet.dart';
import '../../moderation/domain/report.dart';
import '../../moderation/presentation/report_sheet.dart';
import '../application/live_controllers.dart';
import 'live_widgets.dart';

/// Regarder un direct : l'image en HLS, le chat, les cadeaux.
class LiveViewerScreen extends ConsumerStatefulWidget {
  const LiveViewerScreen({super.key, required this.liveId});

  final String liveId;

  @override
  ConsumerState<LiveViewerScreen> createState() => _LiveViewerScreenState();
}

class _LiveViewerScreenState extends ConsumerState<LiveViewerScreen> {
  VideoPlayerController? _lecteur;
  String? _adresse;
  Timer? _reessai;
  bool _enAttenteDImage = false;

  @override
  void dispose() {
    _reessai?.cancel();
    _lecteur?.dispose();
    super.dispose();
  }

  /// Ouvre le lecteur sur l'adresse du direct. Le flux met parfois quelques secondes à
  /// être prêt, ou se coupe quand le réseau de l'hôte flanche : on réessaie calmement.
  Future<void> _lire(String adresse) async {
    if (_adresse == adresse && _lecteur != null) return;
    _adresse = adresse;
    final ancien = _lecteur;
    final lecteur = VideoPlayerController.networkUrl(Uri.parse(adresse));
    _lecteur = lecteur;
    await ancien?.dispose();
    try {
      await lecteur.initialize();
      if (!mounted || _lecteur != lecteur) return;
      await lecteur.play();
      lecteur.addListener(_surveiller);
      setState(() => _enAttenteDImage = false);
    } catch (_) {
      if (!mounted) return;
      setState(() => _enAttenteDImage = true);
      _reprendrePlusTard();
    }
  }

  void _surveiller() {
    final l = _lecteur;
    if (l != null && l.value.hasError && !_enAttenteDImage && mounted) {
      setState(() => _enAttenteDImage = true);
      _reprendrePlusTard();
    }
  }

  void _reprendrePlusTard() {
    _reessai?.cancel();
    _reessai = Timer(const Duration(seconds: 4), () {
      final adresse = _adresse;
      if (!mounted || adresse == null) return;
      _adresse = null;
      _lecteur?.removeListener(_surveiller);
      _lire(adresse);
    });
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final etat = ref.watch(directProvider(widget.liveId));
    final direct = etat.direct;
    final moi = ref.watch(authControllerProvider).value?.user.id;

    final adresse = direct?.adresseDeLecture;
    if (adresse != null && !etat.termine) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _lire(adresse);
      });
    }
    if (etat.termine && _lecteur != null) {
      _lecteur!.pause();
    }

    final lecteur = _lecteur;
    return Scaffold(
      backgroundColor: Colors.black,
      resizeToAvoidBottomInset: true,
      body: AnimationDesCadeaux(
        liveId: widget.liveId,
        child: Stack(fit: StackFit.expand, children: [
          if (lecteur != null && lecteur.value.isInitialized)
            Center(
              child: AspectRatio(
                aspectRatio: lecteur.value.aspectRatio,
                child: VideoPlayer(lecteur),
              ),
            ),
          if (etat.chargement || (!etat.termine && (lecteur == null || _enAttenteDImage)))
            Center(
              child: Column(mainAxisSize: MainAxisSize.min, children: [
                const CircularProgressIndicator(),
                if (!etat.chargement) ...[
                  const SizedBox(height: 12),
                  Text(t.liveWaitingForVideo),
                ],
              ]),
            ),
          if (etat.termine)
            Center(
              child: Padding(
                padding: const EdgeInsets.all(32),
                child: Column(mainAxisSize: MainAxisSize.min, children: [
                  const Icon(Icons.videocam_off, size: 48),
                  const SizedBox(height: 12),
                  Text(t.liveEnded, textAlign: TextAlign.center),
                  const SizedBox(height: 16),
                  FilledButton(
                      onPressed: () => Navigator.of(context).pop(), child: Text(t.commonClose)),
                ]),
              ),
            ),
          if (etat.erreur != null && direct == null)
            Center(child: Text(etat.erreur!, textAlign: TextAlign.center)),
          SafeArea(
            child: Column(children: [
              if (direct != null)
                EnteteDuDirect(
                  hote: direct.hote,
                  spectateurs: etat.spectateurs,
                  onFermer: () => Navigator.of(context).pop(),
                  actions: [
                    IconButton(
                      tooltip: t.reportTitleLive,
                      icon: const Icon(Icons.flag_outlined),
                      onPressed: () =>
                          signaler(context, CibleSignalement(TypeDeCible.live, widget.liveId)),
                    ),
                  ],
                ),
              const Spacer(),
              if (direct != null && !etat.termine)
                ChatDuDirect(
                  liveId: widget.liveId,
                  onCadeau: direct.hote.id == moi
                      ? null
                      : () => offrirUnCadeau(
                            context,
                            contexte: ContexteDuCadeau(
                                destinataireId: direct.hote.id, liveId: widget.liveId),
                            destinataire: direct.hote.username,
                            animer: false,
                          ),
                ),
            ]),
          ),
        ]),
      ),
    );
  }
}
