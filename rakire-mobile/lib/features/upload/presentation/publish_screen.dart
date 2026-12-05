import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../core/network/connection_watcher.dart';
import '../../../core/providers.dart';
import '../application/publish_controller.dart';
import '../domain/hashtags.dart';
import '../domain/upload_ticket.dart';
import '../../../l10n/l10n.dart';

/// Publier une vidéo : choisir, légender, envoyer, attendre.
class PublishScreen extends ConsumerStatefulWidget {
  const PublishScreen({super.key});

  @override
  ConsumerState<PublishScreen> createState() => _PublishScreenState();
}

class _PublishScreenState extends ConsumerState<PublishScreen> {
  final _legende = TextEditingController();
  final _selecteur = ImagePicker();

  @override
  void dispose() {
    _legende.dispose();
    super.dispose();
  }

  Future<void> _choisir(ImageSource source) async {
    final choisie = await _selecteur.pickVideo(
      source: source,
      maxDuration: VideoUploadRules.dureeMax,
    );
    if (choisie == null || !mounted) return;
    await ref
        .read(publishControllerProvider.notifier)
        .choisir(File(choisie.path));
  }

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(publishControllerProvider);
    final controleur = ref.read(publishControllerProvider.notifier);
    final connexion =
        ref.watch(connectionProvider).value ?? ConnectionKind.payante;

    return Scaffold(
      appBar: AppBar(
        title: Text(context.t.publishTitle),
        leading: IconButton(
          icon: const Icon(Icons.close),
          onPressed: etat.occupe ? null : () => Navigator.of(context).pop(),
        ),
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(24),
          children: [
            switch (etat.etape) {
              PublishStep.repos => _choixDeLaSource(etat.erreur),
              PublishStep.publiee => _resultat(
                  icone: Icons.check_circle_outline,
                  titre: context.t.publishOnline,
                  detail: context.t.publishOnlineDetail,
                ),
              PublishStep.refusee => _resultat(
                  icone: Icons.block,
                  titre: context.t.publishRejected,
                  detail: VideoUploadRules.motifDeRefus(etat.motifDeRefus),
                ),
              PublishStep.enPreparation => _resultat(
                  icone: Icons.hourglass_top,
                  titre: context.t.publishProcessing,
                  detail: context.t.publishProcessingDetail,
                ),
              _ => _formulaire(etat, controleur, connexion),
            },
          ],
        ),
      ),
    );
  }

  Widget _choixDeLaSource(String? erreur) {
    return Column(
      children: [
        const SizedBox(height: 32),
        const Icon(Icons.videocam_outlined, size: 64),
        const SizedBox(height: 16),
        Text(
          context.t.publishPickHint(VideoUploadRules.duree(VideoUploadRules.dureeMax)),
          textAlign: TextAlign.center,
        ),
        if (erreur != null) ...[
          const SizedBox(height: 16),
          Text(erreur,
              textAlign: TextAlign.center,
              style: TextStyle(color: Theme.of(context).colorScheme.error)),
        ],
        const SizedBox(height: 32),
        FilledButton.icon(
          onPressed: () => _choisir(ImageSource.camera),
          icon: const Icon(Icons.videocam),
          label: Text(context.t.publishFilm),
        ),
        const SizedBox(height: 12),
        OutlinedButton.icon(
          onPressed: () => _choisir(ImageSource.gallery),
          icon: const Icon(Icons.photo_library_outlined),
          label: Text(context.t.publishGallery),
          style:
              OutlinedButton.styleFrom(minimumSize: const Size.fromHeight(52)),
        ),
      ],
    );
  }

  Widget _formulaire(
    PublishState etat,
    PublishController controleur,
    ConnectionKind connexion,
  ) {
    final mo = (etat.tailleOctets / (1024 * 1024)).toStringAsFixed(1);
    final maxMo = VideoUploadRules.maxSizeBytes ~/ (1024 * 1024);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            const Icon(Icons.movie_outlined),
            const SizedBox(width: 12),
            Expanded(child: Text(context.t.publishSize(mo, maxMo))),
            if (!etat.occupe)
              TextButton(
                onPressed: controleur.annuler,
                child: Text(context.t.publishChange),
              ),
          ],
        ),
        if (etat.seraCompresse) ...[
          const SizedBox(height: 12),
          Row(
            children: [
              const Icon(Icons.compress, size: 16),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  context.t.publishWillCompress(maxMo),
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ),
            ],
          ),
        ],
        const SizedBox(height: 24),
        Text(context.t.publishCaption),
        const SizedBox(height: 8),
        TextField(
          controller: _legende,
          enabled: !etat.occupe,
          maxLength: 300,
          maxLines: 3,
          decoration: InputDecoration(
            hintText: context.t.publishCaptionHint,
          ),
        ),
        // Le coût de l'envoi se dit avant, pas après : sur des données mobiles, ces
        // mégaoctets sont payés par l'utilisateur.
        if (connexion == ConnectionKind.payante) ...[
          const SizedBox(height: 4),
          Row(
            children: [
              const Icon(Icons.data_saver_on, size: 16),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  etat.seraCompresse
                      ? context.t.publishMobileDataAtMost(maxMo)
                      : context.t.publishMobileData(mo),
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ),
            ],
          ),
        ],
        if (etat.erreur != null) ...[
          const SizedBox(height: 16),
          Text(etat.erreur!,
              style: TextStyle(color: Theme.of(context).colorScheme.error)),
        ],
        const SizedBox(height: 24),
        if (etat.etape == PublishStep.compression) ...[
          LinearProgressIndicator(
              value: etat.progression == 0 ? null : etat.progression),
          const SizedBox(height: 8),
          Text(context.t.publishCompressing),
        ] else if (etat.etape == PublishStep.envoi) ...[
          LinearProgressIndicator(value: etat.progression),
          const SizedBox(height: 8),
          Text(context.t.publishSending((etat.progression * 100).round())),
        ] else if (etat.etape == PublishStep.creation) ...[
          const LinearProgressIndicator(),
          const SizedBox(height: 8),
          Text(context.t.publishSaving),
        ] else if (etat.etape == PublishStep.traitement) ...[
          const LinearProgressIndicator(),
          const SizedBox(height: 8),
          Text(context.t.publishProcessingLeave),
        ] else
          FilledButton(
            onPressed: () => controleur.publier(
              legende: _legende.text.trim(),
              hashtags: Hashtags.extraire(_legende.text),
            ),
            child: Text(context.t.publishTitle),
          ),
      ],
    );
  }

  Widget _resultat({
    required IconData icone,
    required String titre,
    required String detail,
  }) {
    return Column(
      children: [
        const SizedBox(height: 48),
        Icon(icone, size: 64),
        const SizedBox(height: 16),
        Text(titre, style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 8),
        Text(detail, textAlign: TextAlign.center),
        const SizedBox(height: 32),
        FilledButton(
          onPressed: () {
            ref.read(publishControllerProvider.notifier).annuler();
            Navigator.of(context).pop();
          },
          child: Text(context.t.publishDone),
        ),
      ],
    );
  }
}
