import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/dates.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../../messaging/application/messaging_controllers.dart' show typeDePhoto;
import '../application/events_providers.dart';
import '../domain/event.dart';
import 'event_detail_screen.dart';
import 'events_screen.dart';
import '../../../l10n/l10n.dart';

/// Créer un événement, toujours en **brouillon** : l'organisateur relit ses tarifs sur la
/// fiche avant de publier. Rien n'est visible des autres avant cela.
class CreateEventScreen extends ConsumerStatefulWidget {
  const CreateEventScreen({super.key});

  @override
  ConsumerState<CreateEventScreen> createState() => _CreateEventScreenState();
}

class _LigneDeTarif {
  final nom = TextEditingController();
  final prix = TextEditingController();
  final quantite = TextEditingController();

  void dispose() {
    nom.dispose();
    prix.dispose();
    quantite.dispose();
  }

  TarifSaisi get valeur => TarifSaisi(
        nom: nom.text,
        prixXof: int.tryParse(prix.text.replaceAll(' ', '')) ?? -1,
        quantite: int.tryParse(quantite.text) ?? 0,
      );
}

class _CreateEventScreenState extends ConsumerState<CreateEventScreen> {
  final _titre = TextEditingController();
  final _description = TextEditingController();
  final _lieu = TextEditingController();
  final List<_LigneDeTarif> _tarifs = [_LigneDeTarif()..nom.text = textes.eventDefaultTicketName];
  String? _villeId;
  DateTime? _debut;
  DateTime? _fin;
  File? _affiche;
  bool _envoi = false;
  String? _erreur;

  @override
  void initState() {
    super.initState();
    _villeId = ref.read(authControllerProvider).value?.user.cityId;
  }

  @override
  void dispose() {
    _titre.dispose();
    _description.dispose();
    _lieu.dispose();
    for (final t in _tarifs) {
      t.dispose();
    }
    super.dispose();
  }

  Future<DateTime?> _choisirDateEtHeure(DateTime? actuelle) async {
    final maintenant = DateTime.now();
    final jour = await showDatePicker(
      context: context,
      initialDate: actuelle ?? maintenant.add(const Duration(days: 7)),
      firstDate: maintenant,
      lastDate: maintenant.add(const Duration(days: 730)),
    );
    if (jour == null || !mounted) return null;
    final heure = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(actuelle ?? DateTime(0, 1, 1, 20)),
    );
    if (heure == null) return null;
    return DateTime(jour.year, jour.month, jour.day, heure.hour, heure.minute);
  }

  Future<void> _choisirAffiche() async {
    // Réduite à la sélection : une affiche s'affiche en 16/9 sur un téléphone.
    final choisie = await ImagePicker().pickImage(
        source: ImageSource.gallery, maxWidth: 1600, maxHeight: 1600, imageQuality: 85);
    if (choisie != null && mounted) setState(() => _affiche = File(choisie.path));
  }

  Future<void> _creer() async {
    final tarifs = [for (final t in _tarifs) t.valeur];
    final probleme = verifierBrouillon(
      titre: _titre.text,
      lieu: _lieu.text,
      villeId: _villeId,
      debut: _debut,
      fin: _fin,
      tarifs: tarifs,
    );
    if (probleme != null) {
      setState(() => _erreur = probleme);
      return;
    }
    setState(() {
      _envoi = true;
      _erreur = null;
    });
    final api = ref.read(eventsApiProvider);
    try {
      String? cle;
      final affiche = _affiche;
      if (affiche != null) {
        final type = typeDePhoto(affiche.path);
        if (type == null) throw ApiError('UPLOAD_TYPE_NOT_ALLOWED');
        final ticket = await api.lienAffiche(contentType: type, taille: await affiche.length());
        await ref
            .read(fileUploaderProvider)
            .envoyer(fichier: affiche, url: ticket.uploadUrl, contentType: type);
        cle = ticket.objectKey;
      }
      final cree = await api.creer(
        titre: _titre.text,
        description: _description.text,
        lieu: _lieu.text,
        villeId: _villeId!,
        debut: _debut!,
        fin: _fin,
        cleAffiche: cle,
        tarifs: tarifs,
      );
      if (ref.exists(mesEvenementsProvider)) {
        ref.read(mesEvenementsProvider.notifier).rafraichir();
      }
      if (!mounted) return;
      Navigator.of(context).pushReplacement(MaterialPageRoute(
          builder: (_) => EventDetailScreen(evenementId: cree.id)));
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    } finally {
      if (mounted) setState(() => _envoi = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final villes = ref.watch(villesProvider).value ?? const [];

    return Scaffold(
      appBar: AppBar(title: Text(context.t.eventCreateTitle)),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            GestureDetector(
              onTap: _envoi ? null : _choisirAffiche,
              child: AspectRatio(
                aspectRatio: 16 / 9,
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(12),
                  child: _affiche == null
                      ? Container(
                          color: RakireColors.surface,
                          alignment: Alignment.center,
                          child: Column(mainAxisSize: MainAxisSize.min, children: [
                            const Icon(Icons.add_photo_alternate_outlined, size: 40),
                            const SizedBox(height: 6),
                            Text(context.t.eventAddCover),
                          ]),
                        )
                      : Image.file(_affiche!, fit: BoxFit.cover),
                ),
              ),
            ),
            const SizedBox(height: 16),
            TextField(
              controller: _titre,
              maxLength: ReglesEvenement.titreMax,
              decoration: InputDecoration(labelText: context.t.eventFieldTitle),
            ),
            TextField(
              controller: _description,
              maxLines: 4,
              maxLength: 2000,
              decoration: InputDecoration(labelText: context.t.eventFieldDescription),
            ),
            TextField(
              controller: _lieu,
              maxLength: ReglesEvenement.lieuMax,
              decoration: InputDecoration(
                  labelText: context.t.eventFieldVenue, hintText: context.t.eventFieldVenueHint),
            ),
            DropdownButtonFormField<String>(
              value: villes.any((v) => v.id == _villeId) ? _villeId : null,
              decoration: InputDecoration(labelText: context.t.eventFieldCity),
              items: [for (final v in villes) DropdownMenuItem(value: v.id, child: Text(v.name))],
              onChanged: _envoi ? null : (v) => setState(() => _villeId = v),
            ),
            const SizedBox(height: 12),
            _ChoixDeDate(
              libelle: context.t.eventFieldStart,
              valeur: _debut,
              onTap: _envoi
                  ? null
                  : () async {
                      final d = await _choisirDateEtHeure(_debut);
                      if (d != null) setState(() => _debut = d);
                    },
            ),
            _ChoixDeDate(
              libelle: context.t.eventFieldEnd,
              valeur: _fin,
              onTap: _envoi
                  ? null
                  : () async {
                      final d = await _choisirDateEtHeure(_fin ?? _debut);
                      if (d != null) setState(() => _fin = d);
                    },
              onEffacer: _fin == null ? null : () => setState(() => _fin = null),
            ),
            const SizedBox(height: 16),
            Text(context.t.eventTickets, style: texte.titleMedium),
            Text(context.t.eventTicketsHint, style: texte.bodySmall),
            for (var i = 0; i < _tarifs.length; i++) _ligneDeTarif(i),
            if (_tarifs.length < ReglesEvenement.tarifsMax)
              TextButton.icon(
                onPressed: _envoi ? null : () => setState(() => _tarifs.add(_LigneDeTarif())),
                icon: const Icon(Icons.add),
                label: Text(context.t.eventAddTicket),
              ),
            if (_erreur != null) ...[
              const SizedBox(height: 8),
              Text(_erreur!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
            const SizedBox(height: 16),
            Text(
              context.t.eventDraftNotice,
              style: texte.bodySmall,
            ),
            const SizedBox(height: 8),
            FilledButton(
              onPressed: _envoi ? null : _creer,
              child: _envoi
                  ? const SizedBox(
                      width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
                  : Text(context.t.eventCreateDraft),
            ),
          ],
        ),
      ),
    );
  }

  Widget _ligneDeTarif(int i) {
    final t = _tarifs[i];
    return Padding(
      padding: const EdgeInsets.only(top: 8),
      child: Row(children: [
        Expanded(
          flex: 4,
          child: TextField(
              controller: t.nom,
              decoration: InputDecoration(labelText: context.t.eventTicketName)),
        ),
        const SizedBox(width: 8),
        Expanded(
          flex: 3,
          child: TextField(
            controller: t.prix,
            keyboardType: TextInputType.number,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            decoration: InputDecoration(labelText: context.t.eventTicketPrice, suffixText: 'F'),
          ),
        ),
        const SizedBox(width: 8),
        Expanded(
          flex: 2,
          child: TextField(
            controller: t.quantite,
            keyboardType: TextInputType.number,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            decoration: InputDecoration(labelText: context.t.eventTicketQuantity),
          ),
        ),
        if (_tarifs.length > 1)
          IconButton(
            tooltip: context.t.eventRemoveTicket,
            onPressed: _envoi
                ? null
                : () => setState(() {
                      _tarifs.removeAt(i).dispose();
                    }),
            icon: const Icon(Icons.close),
          ),
      ]),
    );
  }
}

class _ChoixDeDate extends StatelessWidget {
  const _ChoixDeDate({required this.libelle, required this.valeur, this.onTap, this.onEffacer});

  final String libelle;
  final DateTime? valeur;
  final VoidCallback? onTap;
  final VoidCallback? onEffacer;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: const Icon(Icons.event),
      title: Text(libelle),
      subtitle: Text(valeur == null ? context.t.eventPickDate : dateEtHeure(valeur!)),
      onTap: onTap,
      trailing: onEffacer == null
          ? null
          : IconButton(onPressed: onEffacer, icon: const Icon(Icons.close)),
    );
  }
}
