import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/errors/api_error.dart';
import '../../../core/format/dates.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/widgets/demande_de_texte.dart';
import '../data/governance_api.dart';
import '../../../l10n/l10n.dart';

final catalogueProvider = FutureProvider.autoDispose<List<AllianceDuCatalogue>>(
    (ref) => ref.watch(governanceApiProvider).catalogue());

final propositionsProvider = FutureProvider.autoDispose<List<Proposition>>(
    (ref) => ref.watch(governanceApiProvider).propositions());

/// Les types de groupe, codes du serveur (`RakireGroupType`) : seul leur libellé se traduit.
const List<String> _types = ['ETHNIE', 'PATRONYME', 'LOCALITE'];

String _libelleDuType(BuildContext context, String type) => switch (type) {
      'ETHNIE' => context.t.allianceGroupTypeEthnic,
      'PATRONYME' => context.t.allianceGroupTypeSurname,
      'LOCALITE' => context.t.allianceGroupTypeLocality,
      _ => type,
    };

/// Le catalogue des alliances, tenu par le comité (R31).
///
/// Une alliance naît **inactive** et le reste jusqu'à validation. Aucune liste n'est
/// écrite dans le code : tout ce qui figure ici a été saisi par un modérateur, sources à
/// l'appui. Le catalogue qualifie des groupes, jamais des personnes.
class AlliancesPanel extends ConsumerWidget {
  const AlliancesPanel({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final catalogue = ref.watch(catalogueProvider);
    final propositions = ref.watch(propositionsProvider).value ?? const [];

    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        backgroundColor: RakireColors.laterite,
        foregroundColor: RakireColors.coton,
        onPressed: () => Navigator.of(context)
            .push(MaterialPageRoute(builder: (_) => const _NouvelleAlliance())),
        icon: const Icon(Icons.add),
        label: Text(context.t.allianceNew),
      ),
      body: RefreshIndicator(
        onRefresh: () async {
          ref.invalidate(catalogueProvider);
          ref.invalidate(propositionsProvider);
        },
        child: switch (catalogue) {
          AsyncData(value: final liste) => ListView(
              padding: const EdgeInsets.only(bottom: 96),
              children: [
                if (propositions.isNotEmpty)
                  ListTile(
                    leading: const Icon(Icons.inbox_outlined, color: RakireColors.soleil),
                    title: Text(context.t.allianceSuggestionCount(propositions.length)),
                    subtitle: Text(context.t.allianceSuggestionHint),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () => Navigator.of(context).push(
                        MaterialPageRoute(builder: (_) => const _Propositions())),
                  ),
                if (liste.isEmpty)
                  Padding(
                    padding: const EdgeInsets.all(32),
                    child: Text(
                      context.t.allianceCatalogEmpty,
                      textAlign: TextAlign.center,
                    ),
                  ),
                // Les alliances en attente de validation d'abord : c'est le travail à faire.
                for (final a in [
                  ...liste.where((a) => !a.active),
                  ...liste.where((a) => a.active),
                ])
                  ListTile(
                    title: Text(a.titre),
                    subtitle: Text('${_libelleDuType(context, a.typeA)} · '
                        '${_libelleDuType(context, a.typeB)}'),
                    trailing: _Badge(a.active),
                    onTap: () => Navigator.of(context).push(
                        MaterialPageRoute(builder: (_) => _FicheAlliance(alliance: a))),
                  ),
              ],
            ),
          AsyncError(:final error) => ListView(children: [
              const SizedBox(height: 80),
              Center(child: Text(error is ApiError ? error.message : ApiError.reseau.message)),
            ]),
          _ => const Center(child: CircularProgressIndicator()),
        },
      ),
    );
  }
}

class _Badge extends StatelessWidget {
  const _Badge(this.active);

  final bool active;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
        decoration: BoxDecoration(
          color: active ? RakireColors.laterite : RakireColors.indigo,
          borderRadius: BorderRadius.circular(6),
        ),
        child: Text(active ? context.t.allianceActive : context.t.alliancePending,
            style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600)),
      );
}

/// Une alliance : ses sources, son journal, et l'activer ou la suspendre.
class _FicheAlliance extends ConsumerStatefulWidget {
  const _FicheAlliance({required this.alliance});

  final AllianceDuCatalogue alliance;

  @override
  ConsumerState<_FicheAlliance> createState() => _FicheAllianceState();
}

class _FicheAllianceState extends ConsumerState<_FicheAlliance> {
  late AllianceDuCatalogue _a = widget.alliance;
  List<DecisionDAlliance>? _journal;
  bool _enCours = false;

  @override
  void initState() {
    super.initState();
    _chargerLeJournal();
  }

  Future<void> _chargerLeJournal() async {
    try {
      final j = await ref.read(governanceApiProvider).journal(_a.id);
      if (mounted) setState(() => _journal = j);
    } on ApiError {
      if (mounted) setState(() => _journal = const []);
    }
  }

  Future<String?> _demanderUnMotif({
    required String titre,
    required String explication,
    required bool obligatoire,
  }) =>
      demanderUnTexte(
        context,
        titre: titre,
        explication: explication,
        libelle: obligatoire
            ? context.t.moderationReasonRequiredLabel
            : context.t.moderationNoteOptionalLabel,
        obligatoire: obligatoire,
      );

  Future<void> _agir(Future<AllianceDuCatalogue> Function() action) async {
    setState(() => _enCours = true);
    final messager = ScaffoldMessenger.of(context);
    try {
      final maj = await action();
      ref.invalidate(catalogueProvider);
      if (!mounted) return;
      setState(() => _a = maj);
      await _chargerLeJournal();
    } on ApiError catch (e) {
      messager.showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _enCours = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final api = ref.read(governanceApiProvider);
    return Scaffold(
      appBar: AppBar(title: Text(_a.titre)),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        Row(children: [_Badge(_a.active), const SizedBox(width: 8), Text(
            '${_libelleDuType(context, _a.typeA)} · ${_libelleDuType(context, _a.typeB)}',
            style: texte.bodySmall)]),
        if (_a.valideeLe != null)
          Text(context.t.allianceValidatedOn(dateEtHeure(_a.valideeLe!)),
              style: texte.bodySmall),
        const SizedBox(height: 12),
        _Bloc(context.t.allianceSources, _a.sources ?? '—'),
        if (_a.description?.isNotEmpty == true)
          _Bloc(context.t.allianceDescription, _a.description!),
        _Bloc(context.t.allianceForbiddenTopics,
            _a.sujetsInterdits ?? context.t.allianceNoneGiven),
        const SizedBox(height: 8),
        if (!_a.active)
          FilledButton(
            onPressed: _enCours
                ? null
                : () async {
                    final note = await _demanderUnMotif(
                      titre: context.t.allianceActivateTitle,
                      explication: context.t.allianceActivateExplanation,
                      obligatoire: false,
                    );
                    if (note != null) await _agir(() => api.activer(_a.id, note: note));
                  },
            child: Text(context.t.allianceActivate),
          )
        else
          FilledButton(
            style: FilledButton.styleFrom(
                backgroundColor: RakireColors.laterite, foregroundColor: RakireColors.coton),
            onPressed: _enCours
                ? null
                : () async {
                    final motif = await _demanderUnMotif(
                      titre: context.t.allianceSuspendTitle,
                      explication: context.t.allianceSuspendExplanation,
                      obligatoire: true,
                    );
                    if (motif != null) await _agir(() => api.suspendre(_a.id, motif));
                  },
            child: Text(context.t.allianceSuspend),
          ),
        const SizedBox(height: 20),
        Text(context.t.allianceHistory, style: texte.titleSmall),
        if (_journal == null)
          const Padding(
              padding: EdgeInsets.all(16), child: Center(child: CircularProgressIndicator()))
        else
          for (final d in _journal!)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(switch (d.action) {
                'CREATED' => context.t.allianceHistoryCreated,
                'ACTIVATED' => context.t.allianceHistoryActivated,
                'SUSPENDED' => context.t.allianceHistorySuspended,
                'UPDATED' => context.t.allianceHistoryUpdated,
                _ => d.action,
              }),
              subtitle: Text([
                dateEtHeure(d.quand),
                if (d.moderateur != null) '@${d.moderateur}',
                if (d.motif?.isNotEmpty == true) d.motif!,
              ].join(' · ')),
            ),
      ]),
    );
  }
}

class _Bloc extends StatelessWidget {
  const _Bloc(this.titre, this.texte);

  final String titre;
  final String texte;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(bottom: 12),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(titre, style: Theme.of(context).textTheme.titleSmall),
          const SizedBox(height: 4),
          Text(texte),
        ]),
      );
}

/// Saisir une alliance. Elle naît **inactive** : la saisir n'est pas la valider.
class _NouvelleAlliance extends ConsumerStatefulWidget {
  const _NouvelleAlliance();

  @override
  ConsumerState<_NouvelleAlliance> createState() => _NouvelleAllianceState();
}

class _NouvelleAllianceState extends ConsumerState<_NouvelleAlliance> {
  final _a = TextEditingController();
  final _b = TextEditingController();
  final _sources = TextEditingController();
  final _description = TextEditingController();
  final _interdits = TextEditingController();
  String _typeA = 'ETHNIE';
  String _typeB = 'ETHNIE';
  bool _envoi = false;
  String? _erreur;

  @override
  void dispose() {
    for (final c in [_a, _b, _sources, _description, _interdits]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _creer() async {
    if (_a.text.trim().isEmpty || _b.text.trim().isEmpty) {
      setState(() => _erreur = context.t.allianceErrorGroups);
      return;
    }
    if (_sources.text.trim().isEmpty) {
      setState(() => _erreur = context.t.allianceErrorSources);
      return;
    }
    setState(() {
      _envoi = true;
      _erreur = null;
    });
    try {
      await ref.read(governanceApiProvider).creer(
            groupeA: _a.text,
            typeA: _typeA,
            groupeB: _b.text,
            typeB: _typeB,
            sources: _sources.text,
            description: _description.text,
            sujetsInterdits: _interdits.text,
          );
      ref.invalidate(catalogueProvider);
      if (mounted) Navigator.of(context).pop();
    } on ApiError catch (e) {
      if (mounted) setState(() => _erreur = e.message);
    } finally {
      if (mounted) setState(() => _envoi = false);
    }
  }

  Widget _groupe(String libelle, TextEditingController champ, String type,
      ValueChanged<String> changer) {
    return Row(children: [
      Expanded(
        flex: 3,
        child: TextField(controller: champ, decoration: InputDecoration(labelText: libelle)),
      ),
      const SizedBox(width: 8),
      Expanded(
        flex: 2,
        child: DropdownButtonFormField<String>(
          value: type,
          decoration: InputDecoration(labelText: context.t.allianceGroupType),
          items: [
            for (final code in _types)
              DropdownMenuItem(value: code, child: Text(_libelleDuType(context, code))),
          ],
          onChanged: _envoi ? null : (v) => changer(v ?? type),
        ),
      ),
    ]);
  }

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(title: Text(context.t.allianceNew)),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        Text(
          context.t.allianceIntro,
          style: texte.bodySmall,
        ),
        const SizedBox(height: 12),
        _groupe(context.t.allianceFirstGroup, _a, _typeA, (v) => setState(() => _typeA = v)),
        const SizedBox(height: 8),
        _groupe(context.t.allianceSecondGroup, _b, _typeB, (v) => setState(() => _typeB = v)),
        const SizedBox(height: 8),
        TextField(
          controller: _sources,
          maxLines: 3,
          decoration: InputDecoration(
            labelText: context.t.allianceSourcesRequired,
            hintText: context.t.allianceSourcesHint,
          ),
        ),
        TextField(
          controller: _description,
          maxLines: 3,
          decoration: InputDecoration(labelText: context.t.allianceDescriptionOptional),
        ),
        TextField(
          controller: _interdits,
          maxLines: 3,
          decoration: InputDecoration(
            labelText: context.t.allianceForbiddenTopics,
            hintText: context.t.allianceForbiddenTopicsHint,
          ),
        ),
        if (_erreur != null) ...[
          const SizedBox(height: 8),
          Text(_erreur!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
        ],
        const SizedBox(height: 16),
        FilledButton(
          onPressed: _envoi ? null : _creer,
          child: _envoi
              ? const SizedBox(
                  width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
              : Text(context.t.allianceCreateInactive),
        ),
      ]),
    );
  }
}

/// Les propositions de la communauté. Retenir ne publie rien : le comité saisit ensuite
/// l'alliance lui-même, sources vérifiées.
class _Propositions extends ConsumerWidget {
  const _Propositions();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final propositions = ref.watch(propositionsProvider);
    return Scaffold(
      appBar: AppBar(title: Text(context.t.allianceSuggestions)),
      body: switch (propositions) {
        AsyncData(value: final liste) when liste.isEmpty =>
          Center(child: Text(context.t.allianceNoSuggestions)),
        AsyncData(value: final liste) => ListView(children: [
            for (final p in liste)
              Card(
                margin: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text('${p.groupeA} – ${p.groupeB}',
                        style: Theme.of(context).textTheme.titleMedium),
                    Text(ilYa(p.creee), style: Theme.of(context).textTheme.bodySmall),
                    if (p.description?.isNotEmpty == true) Text(p.description!),
                    if (p.sources?.isNotEmpty == true)
                      Text(context.t.allianceSourcesValue(p.sources!)),
                    Row(mainAxisAlignment: MainAxisAlignment.end, children: [
                      TextButton(
                        onPressed: () => _statuer(context, ref, p, false),
                        child: Text(context.t.allianceDismiss),
                      ),
                      FilledButton(
                        onPressed: () => _statuer(context, ref, p, true),
                        child: Text(context.t.allianceKeep),
                      ),
                    ]),
                  ]),
                ),
              ),
          ]),
        AsyncError(:final error) =>
          Center(child: Text(error is ApiError ? error.message : ApiError.reseau.message)),
        _ => const Center(child: CircularProgressIndicator()),
      },
    );
  }

  Future<void> _statuer(BuildContext context, WidgetRef ref, Proposition p, bool retenue) async {
    final messager = ScaffoldMessenger.of(context);
    final t = context.t;
    try {
      await ref.read(governanceApiProvider).statuer(p.id, retenue: retenue);
      ref.invalidate(propositionsProvider);
      messager.showSnackBar(SnackBar(
          content: Text(
              retenue ? t.allianceSuggestionKept : t.allianceSuggestionDismissed)));
    } on ApiError catch (e) {
      messager.showSnackBar(SnackBar(content: Text(e.message)));
    }
  }
}
