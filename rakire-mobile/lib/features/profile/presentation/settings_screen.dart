import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/providers.dart';
import '../../auth/application/auth_controller.dart';
import '../../../l10n/l10n.dart';
import '../../offline/presentation/offline_settings.dart';
import '../domain/profile.dart';

/// Réglages du compte : ce que l'on montre, et combien de données on accepte de dépenser.
class SettingsScreen extends ConsumerStatefulWidget {
  const SettingsScreen({super.key});

  @override
  ConsumerState<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends ConsumerState<SettingsScreen> {
  final _nomAffiche = TextEditingController();
  String _quiPeutMEcrire = 'MUTUAL';
  Langue _langue = Langue.francais;
  final _bio = TextEditingController();
  final _selecteur = ImagePicker();

  List<City> _villes = const [];
  String? _villeId;
  bool _modeEconomie = false;
  bool _enregistrement = false;
  bool _initialise = false;
  String? _erreur;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _charger());
  }

  @override
  void dispose() {
    _nomAffiche.dispose();
    _bio.dispose();
    super.dispose();
  }

  Future<void> _charger() async {
    final me = ref.read(authControllerProvider).value;
    if (me == null || !mounted) return;

    _nomAffiche.text = me.user.displayName;
    _bio.text = me.user.bio ?? '';
    _modeEconomie = me.dataSaver;
    _quiPeutMEcrire = me.dmPolicy;
    _langue = Langue.depuis(me.language);

    try {
      // Le pays est celui du compte ; le Burkina pour l'instant, seul pays ouvert.
      final villes = await ref.read(profileApiProvider).villes('BF');
      if (!mounted) return;
      setState(() {
        _villes = villes;
        _initialise = true;
      });
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    }
  }

  Future<void> _enregistrer() async {
    setState(() {
      _enregistrement = true;
      _erreur = null;
    });
    try {
      final me = await ref.read(profileApiProvider).modifier({
        'displayName': _nomAffiche.text.trim(),
        'bio': _bio.text.trim(),
        if (_villeId != null) 'cityId': _villeId,
        'dataSaver': _modeEconomie,
        'dmPolicy': _quiPeutMEcrire,
        'language': _langue.code,
      });
      if (!mounted) return;
      // La session porte le compte : sans cette mise à jour, le fil continuerait
      // d'appliquer l'ancien mode économie.
      ref.read(authControllerProvider.notifier).remplacer(me);
      Navigator.of(context).pop();
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    } finally {
      if (mounted) setState(() => _enregistrement = false);
    }
  }

  /// Change la photo de profil : lien signé, envoi direct, puis la clé au serveur.
  Future<void> _changerLAvatar() async {
    final choisie = await _selecteur.pickImage(
      source: ImageSource.gallery,
      // Redimensionné et recompressé à la sélection : un avatar n'a pas besoin de plus,
      // et cela évite d'envoyer plusieurs mégaoctets pour une vignette ronde.
      maxWidth: 512,
      maxHeight: 512,
      imageQuality: 85,
    );
    if (choisie == null || !mounted) return;

    setState(() {
      _enregistrement = true;
      _erreur = null;
    });

    try {
      final fichier = File(choisie.path);
      final taille = await fichier.length();
      final api = ref.read(profileApiProvider);

      final ticket = await api.lienAvatar(
        contentType: _typeDe(choisie.path),
        sizeBytes: taille,
      );
      await ref.read(fileUploaderProvider).envoyer(
            fichier: fichier,
            url: ticket.uploadUrl,
            contentType: _typeDe(choisie.path),
          );
      final me = await api.modifier({'avatarKey': ticket.objectKey});
      if (!mounted) return;
      ref.read(authControllerProvider.notifier).remplacer(me);
      setState(() {});
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    } finally {
      if (mounted) setState(() => _enregistrement = false);
    }
  }

  /// Le type déclaré au serveur, déduit de l'extension.
  ///
  /// `image_picker` réencode en JPEG dès qu'on lui donne une taille maximale, mais le
  /// fichier peut garder son extension d'origine : on se fie à l'extension, et le serveur
  /// revérifie le format réel de son côté.
  static String _typeDe(String chemin) {
    final minuscule = chemin.toLowerCase();
    if (minuscule.endsWith('.png')) return 'image/png';
    if (minuscule.endsWith('.webp')) return 'image/webp';
    return 'image/jpeg';
  }

  @override
  Widget build(BuildContext context) {
    final me = ref.watch(authControllerProvider).value;

    return Scaffold(
      appBar: AppBar(title: Text(context.t.profileSettings)),
      body: !_initialise || me == null
          ? const Center(child: CircularProgressIndicator())
          : SafeArea(
              child: ListView(
                padding: const EdgeInsets.all(24),
                children: [
                  Center(
                    child: Column(
                      children: [
                        CircleAvatar(
                          radius: 44,
                          backgroundImage: me.user.avatarUrl == null
                              ? null
                              : NetworkImage(me.user.avatarUrl!),
                          child: me.user.avatarUrl == null
                              ? const Icon(Icons.person, size: 40)
                              : null,
                        ),
                        TextButton(
                          onPressed:
                              _enregistrement ? null : _changerLAvatar,
                          child: Text(context.t.settingsChangePhoto),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(context.t.registrationDisplayName),
                  const SizedBox(height: 8),
                  TextField(
                      controller: _nomAffiche,
                      enabled: !_enregistrement,
                      maxLength: 60),
                  const SizedBox(height: 12),
                  Text(context.t.settingsBio),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _bio,
                    enabled: !_enregistrement,
                    maxLength: 200,
                    maxLines: 3,
                  ),
                  const SizedBox(height: 12),
                  Text(context.t.settingsCity),
                  const SizedBox(height: 8),
                  DropdownButtonFormField<String>(
                    value: _villeId,
                    items: _villes
                        .map((v) => DropdownMenuItem(
                            value: v.id, child: Text(v.name)))
                        .toList(),
                    onChanged: _enregistrement
                        ? null
                        : (valeur) => setState(() => _villeId = valeur),
                    hint: Text(me.user.cityName ?? context.t.settingsChooseCity),
                  ),
                  const SizedBox(height: 20),
                  SwitchListTile(
                    value: _modeEconomie,
                    onChanged: _enregistrement
                        ? null
                        : (valeur) => setState(() => _modeEconomie = valeur),
                    title: Text(context.t.settingsDataSaver),
                    subtitle: Text(context.t.settingsDataSaverDetail),
                    contentPadding: EdgeInsets.zero,
                  ),
                  const SizedBox(height: 12),
                  DropdownButtonFormField<String>(
                    value: _quiPeutMEcrire,
                    decoration: InputDecoration(labelText: context.t.settingsWhoCanMessage),
                    items: [
                      DropdownMenuItem(value: 'MUTUAL', child: Text(context.t.settingsDmMutual)),
                      DropdownMenuItem(
                          value: 'FOLLOWERS', child: Text(context.t.settingsDmFollowers)),
                      DropdownMenuItem(value: 'NOBODY', child: Text(context.t.settingsDmNobody)),
                    ],
                    onChanged: _enregistrement
                        ? null
                        : (v) => setState(() => _quiPeutMEcrire = v ?? _quiPeutMEcrire),
                  ),
                  const SizedBox(height: 12),
                  DropdownButtonFormField<Langue>(
                    value: _langue,
                    decoration: InputDecoration(
                      labelText: context.t.settingsLanguage,
                      helperText: context.t.settingsLanguageHelp,
                      helperMaxLines: 2,
                    ),
                    items: [
                      for (final l in Langue.values)
                        DropdownMenuItem(value: l, child: Text(l.nom)),
                    ],
                    onChanged: _enregistrement
                        ? null
                        : (l) => setState(() => _langue = l ?? _langue),
                  ),
                  const SizedBox(height: 20),
                  const OfflineSettings(),
                  if (_erreur != null) ...[
                    const SizedBox(height: 16),
                    Text(_erreur!,
                        style: TextStyle(
                            color: Theme.of(context).colorScheme.error)),
                  ],
                  const SizedBox(height: 24),
                  FilledButton(
                    onPressed: _enregistrement ? null : _enregistrer,
                    child: _enregistrement
                        ? const SizedBox(
                            height: 20,
                            width: 20,
                            child: CircularProgressIndicator(strokeWidth: 2))
                        : Text(context.t.commonSave),
                  ),
                  const SizedBox(height: 12),
                  TextButton(
                    onPressed: _enregistrement
                        ? null
                        : () =>
                            ref.read(authControllerProvider.notifier).deconnecter(),
                    child: Text(context.t.settingsLogout),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    context.t.settingsPrivacy(me.phone),
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ],
              ),
            ),
    );
  }
}
