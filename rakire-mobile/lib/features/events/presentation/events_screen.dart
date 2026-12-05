import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/application/liste_paginee.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/format/dates.dart';
import '../../../core/format/nombres.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../../profile/domain/profile.dart';
import '../application/events_providers.dart';
import '../domain/event.dart';
import 'create_event_screen.dart';
import 'event_detail_screen.dart';
import '../../../l10n/l10n.dart';

/// Les villes proposées, lues une fois par écran.
final villesProvider = FutureProvider.autoDispose<List<City>>(
    (ref) => ref.watch(profileApiProvider).villes('BF'));

/// « Sortir » : les événements à venir d'une ville, le plus proche d'abord.
class EventsScreen extends ConsumerStatefulWidget {
  const EventsScreen({super.key});

  @override
  ConsumerState<EventsScreen> createState() => _EventsScreenState();
}

class _EventsScreenState extends ConsumerState<EventsScreen> {
  String? _villeId;

  @override
  Widget build(BuildContext context) {
    final villes = ref.watch(villesProvider);
    // Par défaut, sa ville ; sinon la première de la liste.
    final villeParDefaut = ref.watch(authControllerProvider).value?.user.cityId;

    return Scaffold(
      appBar: AppBar(
        title: Text(context.t.feedEvents),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context)
                .push(MaterialPageRoute(builder: (_) => const MesEvenementsScreen())),
            child: Text(context.t.eventMine),
          ),
        ],
      ),
      floatingActionButton: FloatingActionButton.extended(
        backgroundColor: RakireColors.laterite,
        foregroundColor: RakireColors.coton,
        onPressed: () => Navigator.of(context)
            .push(MaterialPageRoute(builder: (_) => const CreateEventScreen())),
        icon: const Icon(Icons.add),
        label: Text(context.t.eventCreate),
      ),
      body: switch (villes) {
        AsyncData(value: final liste) when liste.isEmpty =>
          _Message(context.t.eventNoCity),
        AsyncData(value: final liste) => () {
            final ville = _villeId ??
                (liste.any((v) => v.id == villeParDefaut) ? villeParDefaut! : liste.first.id);
            return Column(children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                child: DropdownButtonFormField<String>(
                  key: ValueKey(ville),
                  value: ville,
                  decoration: InputDecoration(labelText: context.t.eventFieldCity),
                  items: [
                    for (final v in liste) DropdownMenuItem(value: v.id, child: Text(v.name)),
                  ],
                  onChanged: (v) => setState(() => _villeId = v),
                ),
              ),
              Expanded(
                child: ListeDEvenements(
                  key: ValueKey('liste-$ville'),
                  provider: evenementsDeLaVilleProvider(ville),
                  vide: context.t.eventNoneInCity,
                ),
              ),
            ]);
          }(),
        AsyncError(:final error) => _Message(
            error is ApiError ? error.message : ApiError.reseau.message,
            action: () async => ref.invalidate(villesProvider),
          ),
        _ => const Center(child: CircularProgressIndicator()),
      },
    );
  }
}

/// Mes événements : brouillons, publiés, annulés.
class MesEvenementsScreen extends StatelessWidget {
  const MesEvenementsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(context.t.eventMine)),
      body: ListeDEvenements(
        provider: mesEvenementsProvider,
        vide: context.t.eventNoneMine,
        montrerLeStatut: true,
      ),
    );
  }
}

/// Une liste d'événements paginée, avec « tirer pour actualiser ».
class ListeDEvenements extends ConsumerStatefulWidget {
  const ListeDEvenements({
    super.key,
    required this.provider,
    required this.vide,
    this.montrerLeStatut = false,
  });

  final NotifierProvider<ListeController<Evenement>, ListeState<Evenement>> provider;
  final String vide;
  final bool montrerLeStatut;

  @override
  ConsumerState<ListeDEvenements> createState() => _ListeDEvenementsState();
}

class _ListeDEvenementsState extends ConsumerState<ListeDEvenements> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(widget.provider.notifier).demarrer();
    });
  }

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(widget.provider);
    final controleur = ref.read(widget.provider.notifier);

    if (!etat.charge) {
      return etat.erreur != null
          ? _Message(etat.erreur!, action: controleur.rafraichir)
          : const Center(child: CircularProgressIndicator());
    }
    return RefreshIndicator(
      onRefresh: controleur.rafraichir,
      child: etat.items.isEmpty
          ? ListView(children: [const SizedBox(height: 80), _Message(widget.vide)])
          : NotificationListener<ScrollNotification>(
              onNotification: (n) {
                if (n.metrics.extentAfter < 300) controleur.chargerLaSuite();
                return false;
              },
              child: ListView.builder(
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 96),
                itemCount: etat.items.length,
                itemBuilder: (context, i) => CarteEvenement(
                  evenement: etat.items[i],
                  montrerLeStatut: widget.montrerLeStatut,
                ),
              ),
            ),
    );
  }
}

/// Un événement dans une liste : affiche, titre, date, lieu, prix.
class CarteEvenement extends StatelessWidget {
  const CarteEvenement({super.key, required this.evenement, this.montrerLeStatut = false});

  final Evenement evenement;
  final bool montrerLeStatut;

  @override
  Widget build(BuildContext context) {
    final e = evenement;
    final texte = Theme.of(context).textTheme;
    final prix = e.prixMinimum;
    return Card(
      color: RakireColors.surface,
      margin: const EdgeInsets.only(bottom: 12),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => Navigator.of(context).push(MaterialPageRoute(
            builder: (_) => EventDetailScreen(evenementId: e.id))),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          AspectRatio(aspectRatio: 16 / 9, child: Affiche(e)),
          Padding(
            padding: const EdgeInsets.all(12),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              if (montrerLeStatut) ...[
                PastilleDeStatut(e.statut),
                const SizedBox(height: 6),
              ],
              Text(e.titre,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                      fontFamily: AppTheme.policeTitres,
                      fontWeight: FontWeight.w800,
                      fontSize: 18)),
              const SizedBox(height: 4),
              Text(dateEtHeure(e.debut),
                  style: texte.bodyMedium?.copyWith(color: RakireColors.soleil)),
              Text('${e.lieu} · ${e.ville}',
                  maxLines: 1, overflow: TextOverflow.ellipsis, style: texte.bodySmall),
              if (prix != null) ...[
                const SizedBox(height: 6),
                Text(
                  e.complet
                      ? context.t.eventSoldOut
                      : prix == 0
                          ? context.t.eventFreeEntry
                          : context.t.eventFromPrice(montantXof(prix)),
                  style: texte.bodyMedium?.copyWith(fontWeight: FontWeight.w600),
                ),
              ],
            ]),
          ),
        ]),
      ),
    );
  }
}

/// L'affiche, ou à défaut un fond à la couleur de la marque.
class Affiche extends StatelessWidget {
  const Affiche(this.evenement, {super.key});

  final Evenement evenement;

  @override
  Widget build(BuildContext context) {
    final url = evenement.affiche;
    final repli = Container(
      color: RakireColors.indigo,
      alignment: Alignment.center,
      child: const Icon(Icons.event, size: 48, color: RakireColors.soleil),
    );
    if (url == null) return repli;
    return Image.network(url, fit: BoxFit.cover, errorBuilder: (_, _, _) => repli);
  }
}

class PastilleDeStatut extends StatelessWidget {
  const PastilleDeStatut(this.statut, {super.key});

  final StatutEvenement statut;

  @override
  Widget build(BuildContext context) {
    final (texte, couleur) = switch (statut) {
      StatutEvenement.brouillon => (context.t.eventStatusDraft, RakireColors.indigo),
      StatutEvenement.publie => (context.t.eventStatusPublished, RakireColors.laterite),
      StatutEvenement.annule => (context.t.eventStatusCancelled, RakireColors.trait),
      StatutEvenement.termine => (context.t.eventStatusEnded, RakireColors.trait),
      StatutEvenement.inconnu => ('—', RakireColors.trait),
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
      decoration: BoxDecoration(color: couleur, borderRadius: BorderRadius.circular(6)),
      child: Text(texte, style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600)),
    );
  }
}

class _Message extends StatelessWidget {
  const _Message(this.texte, {this.action});

  final String texte;
  final Future<void> Function()? action;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.all(32),
      child: Column(mainAxisSize: MainAxisSize.min, children: [
        const Icon(Icons.event_outlined, size: 48),
        const SizedBox(height: 12),
        Text(texte, textAlign: TextAlign.center),
        if (action != null) ...[
          const SizedBox(height: 12),
          OutlinedButton(onPressed: action, child: Text(context.t.commonRetry)),
        ],
      ]),
    );
  }
}
