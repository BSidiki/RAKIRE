import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/theme/app_theme.dart';
import '../../../l10n/l10n.dart';
import '../application/live_controllers.dart';
import '../data/diffusion.dart';
import '../domain/live.dart';
import 'live_widgets.dart';

enum EtapeDeDiffusion { preparation, ouverture, enDirect, reconnexion, termine }

/// Diffuser en direct depuis le téléphone.
class LiveHostScreen extends ConsumerStatefulWidget {
  const LiveHostScreen({super.key});

  @override
  ConsumerState<LiveHostScreen> createState() => _LiveHostScreenState();
}

class _LiveHostScreenState extends ConsumerState<LiveHostScreen> with WidgetsBindingObserver {
  final _diffusion = Diffusion();
  StreamSubscription<SignalDeDiffusion>? _signaux;

  final _titre = TextEditingController();
  EtapeDeDiffusion _etape = EtapeDeDiffusion.preparation;
  OuvertureDeDirect? _ouverture;
  bool _cameraPrete = false;
  String? _erreur;

  /// La dernière raison donnée par le module, montrée en mode debug pour diagnostiquer.
  String? _raison;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _signaux = _diffusion.signaux.listen(_signal);
    _diffusion.preparer().then((pret) {
      if (!mounted) return;
      setState(() {
        _cameraPrete = pret;
        if (!pret) _erreur = context.t.liveCameraUnavailable;
      });
    }).catchError((Object e) {
      if (!mounted) return;
      setState(() {
        _erreur = context.t.liveCameraUnavailable;
        // Hors refus d'autorisation, la raison technique aide à diagnostiquer (debug).
        if (e is PlatformException && e.code != 'PERMISSION') _raison = e.message;
      });
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _signaux?.cancel();
    _titre.dispose();
    // Quitter l'écran termine le direct : un direct sans hôte à l'écran n'a plus personne
    // pour le modérer.
    unawaited(_arreter().whenComplete(_diffusion.liberer));
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState etat) {
    // En arrière-plan, Android coupe la caméra ; l'aperçu reprend seul avec sa surface.
    // Le direct, lui, survit à une courte absence : le serveur attend son retour.
  }

  void _signal(SignalDeDiffusion s) {
    if (!mounted || _etape == EtapeDeDiffusion.termine) return;
    switch (s.type) {
      case EvenementDeDiffusion.connecte:
        setState(() => _etape = EtapeDeDiffusion.enDirect);
      case EvenementDeDiffusion.reconnexion:
        setState(() {
          _etape = EtapeDeDiffusion.reconnexion;
          _raison = s.valeur?.toString();
        });
      case EvenementDeDiffusion.echec:
        // Les tentatives du module sont épuisées : le serveur clora le direct de
        // lui-même, on le dit à l'hôte.
        setState(() {
          _raison = s.valeur?.toString();
          _erreur = context.t.liveConnectionLost;
          _etape = EtapeDeDiffusion.termine;
        });
        unawaited(_terminerCoteServeur());
      case EvenementDeDiffusion.deconnecte:
      case EvenementDeDiffusion.debit:
        break;
    }
  }

  Future<void> _demarrer() async {
    setState(() {
      _etape = EtapeDeDiffusion.ouverture;
      _erreur = null;
    });
    try {
      final ouverture = await ref.read(liveApiProvider).ouvrir(_titre.text.trim());
      _ouverture = ouverture;
      await _pousser();
    } on ApiError catch (e) {
      if (mounted) {
        setState(() {
          _etape = EtapeDeDiffusion.preparation;
          _erreur = e.code == 'FORBIDDEN' ? context.t.liveNotAllowed : e.message;
        });
      }
    }
  }

  Future<void> _pousser() async {
    try {
      await _diffusion.demarrer(_ouverture!.adresseDePublication);
    } on PlatformException catch (e) {
      if (!mounted) return;
      setState(() {
        _raison = e.message;
        _erreur = context.t.liveConnectionLost;
        _etape = EtapeDeDiffusion.termine;
      });
      unawaited(_terminerCoteServeur());
    }
  }

  Future<void> _terminerCoteServeur() async {
    final ouverture = _ouverture;
    if (ouverture == null) return;
    try {
      await ref.read(liveApiProvider).terminer(ouverture.direct.id);
    } catch (_) {
      // Le serveur clora de lui-même, faute de signal.
    }
  }

  Future<void> _arreter() async {
    final ouverture = _ouverture;
    if (ouverture == null || _etape == EtapeDeDiffusion.termine) return;
    _etape = EtapeDeDiffusion.termine;
    try {
      await _diffusion.arreter();
    } catch (_) {}
    await _terminerCoteServeur();
  }

  Future<void> _terminer() async {
    final confirme = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(c.t.liveEndConfirm),
        actions: [
          TextButton(onPressed: () => Navigator.of(c).pop(false), child: Text(c.t.commonCancel)),
          FilledButton(onPressed: () => Navigator.of(c).pop(true), child: Text(c.t.liveEnd)),
        ],
      ),
    );
    if (confirme != true) return;
    await _arreter();
    if (mounted) Navigator.of(context).pop();
  }

  Future<void> _bannir(MessageDuChat m) async {
    final ouverture = _ouverture;
    if (ouverture == null) return;
    final confirme = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text(c.t.liveBanConfirm(m.auteur.username)),
        content: Text(c.t.liveBanDetail),
        actions: [
          TextButton(onPressed: () => Navigator.of(c).pop(false), child: Text(c.t.commonCancel)),
          FilledButton(onPressed: () => Navigator.of(c).pop(true), child: Text(c.t.liveBan)),
        ],
      ),
    );
    if (confirme != true || !mounted) return;
    final messager = ScaffoldMessenger.of(context);
    final erreur = await ref.read(directProvider(ouverture.direct.id).notifier).bannir(m.auteur.id);
    if (erreur != null) messager.showSnackBar(SnackBar(content: Text(erreur)));
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    final ouverture = _ouverture;
    final enCours = _etape == EtapeDeDiffusion.enDirect || _etape == EtapeDeDiffusion.reconnexion;

    Widget corps = Stack(fit: StackFit.expand, children: [
      if (_cameraPrete) const ApercuDeDiffusion(),
      SafeArea(
        child: Column(children: [
          if (ouverture != null && enCours)
            Consumer(builder: (context, ref, _) {
              final spectateurs =
                  ref.watch(directProvider(ouverture.direct.id).select((s) => s.spectateurs));
              return EnteteDuDirect(
                hote: ouverture.direct.hote,
                spectateurs: spectateurs,
                onFermer: _terminer,
                actions: [
                  IconButton(
                    tooltip: t.liveSwitchCamera,
                    icon: const Icon(Icons.cameraswitch_outlined),
                    onPressed: _diffusion.changerDeCamera,
                  ),
                ],
              );
            })
          else
            Align(
              alignment: Alignment.topRight,
              child: IconButton(
                tooltip: t.commonClose,
                icon: const Icon(Icons.close),
                onPressed: () => Navigator.of(context).pop(),
              ),
            ),
          if (_etape == EtapeDeDiffusion.reconnexion)
            Container(
              margin: const EdgeInsets.all(12),
              padding: const EdgeInsets.all(8),
              color: RakireColors.laterite,
              child: Text(t.liveReconnecting),
            ),
          // En debug seulement : la raison exacte donnée par le module, pour diagnostiquer.
          if (kDebugMode && _raison != null)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12),
              child: Text(_raison!, style: const TextStyle(fontSize: 11)),
            ),
          const Spacer(),
          if (_etape == EtapeDeDiffusion.preparation || _etape == EtapeDeDiffusion.ouverture)
            _Preparation(
              titre: _titre,
              erreur: _erreur,
              occupe: _etape == EtapeDeDiffusion.ouverture || !_cameraPrete,
              onDemarrer: _demarrer,
            ),
          if (ouverture != null && enCours) ...[
            ChatDuDirect(liveId: ouverture.direct.id, onAppuiLong: _bannir),
            Padding(
              padding: const EdgeInsets.fromLTRB(12, 0, 12, 12),
              child: SizedBox(
                width: double.infinity,
                child: FilledButton.icon(
                  icon: const Icon(Icons.stop_circle_outlined),
                  label: Text(t.liveEnd),
                  onPressed: _terminer,
                ),
              ),
            ),
          ],
          if (_etape == EtapeDeDiffusion.termine)
            Padding(
              padding: const EdgeInsets.all(24),
              child: Column(children: [
                Text(_erreur ?? t.liveEndedHost, textAlign: TextAlign.center),
                const SizedBox(height: 12),
                FilledButton(
                    onPressed: () => Navigator.of(context).pop(), child: Text(t.commonClose)),
              ]),
            ),
        ]),
      ),
    ]);

    if (ouverture != null) {
      corps = AnimationDesCadeaux(liveId: ouverture.direct.id, child: corps);
    }
    return PopScope(
      canPop: !enCours,
      onPopInvokedWithResult: (sorti, _) {
        if (!sorti && enCours) _terminer();
      },
      child: Scaffold(backgroundColor: Colors.black, body: corps),
    );
  }
}

class _Preparation extends StatelessWidget {
  const _Preparation({
    required this.titre,
    required this.onDemarrer,
    required this.occupe,
    this.erreur,
  });

  final TextEditingController titre;
  final VoidCallback onDemarrer;
  final bool occupe;
  final String? erreur;

  @override
  Widget build(BuildContext context) {
    final t = context.t;
    return Container(
      margin: const EdgeInsets.all(12),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
          color: RakireColors.fond.withValues(alpha: 0.85), borderRadius: BorderRadius.circular(16)),
      child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            TextField(
              controller: titre,
              maxLength: 150,
              decoration: InputDecoration(labelText: t.liveTitle, hintText: t.liveTitleHint),
            ),
            Text(t.liveDataNotice, style: Theme.of(context).textTheme.bodySmall),
            if (erreur != null) ...[
              const SizedBox(height: 8),
              Text(erreur!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
            const SizedBox(height: 12),
            FilledButton.icon(
              icon: const Icon(Icons.sensors),
              label: Text(t.liveStart),
              onPressed: occupe ? null : onDemarrer,
            ),
          ]),
    );
  }
}
