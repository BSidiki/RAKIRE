import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

/// Ce que le module natif rapporte pendant une diffusion.
enum EvenementDeDiffusion { connecte, reconnexion, echec, deconnecte, debit }

class SignalDeDiffusion {
  const SignalDeDiffusion(this.type, [this.valeur]);

  final EvenementDeDiffusion type;

  /// La raison d'un échec, ou le débit en bit/s.
  final Object? valeur;
}

/// Réglages d'envoi : 480p à 900 kbit/s. Le serveur relaie le flux tel quel, sans le
/// décliner en plusieurs qualités (R33) : c'est donc aussi ce que paieront les
/// spectateurs, environ 7 Mo par minute. Le débit baisse de lui-même quand le réseau de
/// l'hôte faiblit.
class ReglagesDeDiffusion {
  const ReglagesDeDiffusion._();

  static const int largeur = 854;
  static const int hauteur = 480;
  static const int debitVideo = 900000;
  static const int debitAudio = 64000;
  static const int images = 25;
}

/// La diffusion depuis la caméra, par le module natif `Diffusion` (RootEncoder, en
/// Kotlin, dans l'application). Android seulement pour l'instant.
class Diffusion {
  Diffusion() : _canal = const MethodChannel('bf.rakire/diffusion');

  final MethodChannel _canal;
  static const _evenements = EventChannel('bf.rakire/diffusion/evenements');

  static bool get disponible => defaultTargetPlatform == TargetPlatform.android;

  /// Les événements du module, tant qu'on les écoute.
  Stream<SignalDeDiffusion> get signaux => _evenements.receiveBroadcastStream().map((e) {
        final m = Map<String, Object?>.from(e as Map);
        final type = EvenementDeDiffusion.values
            .firstWhere((t) => t.name == m['type'], orElse: () => EvenementDeDiffusion.echec);
        return SignalDeDiffusion(type, m['valeur']);
      });

  /// Demande caméra et micro si besoin, puis prépare les encodeurs.
  ///
  /// Lève une [PlatformException] de code `PERMISSION` si l'utilisateur refuse.
  Future<bool> preparer({bool cameraAvant = true}) async =>
      await _canal.invokeMethod<bool>('preparer', {
        'largeur': ReglagesDeDiffusion.largeur,
        'hauteur': ReglagesDeDiffusion.hauteur,
        'debitVideo': ReglagesDeDiffusion.debitVideo,
        'debitAudio': ReglagesDeDiffusion.debitAudio,
        'images': ReglagesDeDiffusion.images,
        'cameraAvant': cameraAvant,
      }) ??
      false;

  /// Commence à envoyer vers [url], l'adresse complète `rtmp://…/live/{id}?key={clé}`.
  Future<void> demarrer(String url) => _canal.invokeMethod('demarrer', {'url': url});

  Future<void> arreter() => _canal.invokeMethod('arreter');

  Future<void> changerDeCamera() => _canal.invokeMethod('changerDeCamera');

  Future<void> liberer() => _canal.invokeMethod('liberer');
}

/// L'aperçu de la caméra, rendu par le module natif.
class ApercuDeDiffusion extends StatelessWidget {
  const ApercuDeDiffusion({super.key});

  @override
  Widget build(BuildContext context) => const AndroidView(
        viewType: 'bf.rakire/apercu',
        creationParamsCodec: StandardMessageCodec(),
      );
}
