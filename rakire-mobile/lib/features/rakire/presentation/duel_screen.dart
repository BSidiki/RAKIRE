import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:video_player/video_player.dart';

import '../../../core/domain/user.dart';
import '../../../core/format/dates.dart';
import '../../../core/network/connection_watcher.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/theme/rakire_logo.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/domain/video.dart';
import '../application/rakire_controllers.dart';
import '../../moderation/domain/report.dart';
import '../../moderation/presentation/report_sheet.dart';
import '../domain/duel.dart';
import 'invitation_actions.dart';
import '../../gifts/domain/gift.dart';
import '../../gifts/presentation/gift_sheet.dart';
import '../../../l10n/l10n.dart';

/// Un duel à l'écran : les deux vidéos côte à côte, et le vote en bas.
///
/// D'après la maquette, avec deux écarts voulus :
/// - chaque côté porte le **@pseudo** de son auteur, jamais un nom de groupe ; l'alliance
///   est le titre du duel (CLAUDE.md, 4.1) ;
/// - **une seule vidéo joue à la fois** : deux lecteurs simultanés doubleraient les
///   données consommées et mêleraient deux bandes son.
class DuelScreen extends ConsumerStatefulWidget {
  const DuelScreen({super.key, required this.duelId, this.connu});

  final String duelId;

  /// Le duel tel qu'une liste le connaît déjà : affiché sans attendre le réseau.
  final Duel? connu;

  @override
  ConsumerState<DuelScreen> createState() => _DuelScreenState();
}

enum _Cote { defi, reponse }

class _DuelScreenState extends ConsumerState<DuelScreen> {
  /// Le côté qui joue ; `null` : aucun.
  _Cote? _enLecture;

  /// Côtés déjà lus en entier : après les deux, la lecture s'arrête au lieu de boucler et
  /// de consommer des données pour personne.
  final Set<_Cote> _lus = {};

  bool _lectureLancee = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      ref.read(duelControllerProvider(widget.duelId).notifier).ouvrir(connu: widget.connu);
    });
  }

  void _basculer(_Cote cote) =>
      setState(() => _enLecture = _enLecture == cote ? null : cote);

  /// Une vidéo finie passe la main à l'autre, une fois.
  void _termine(_Cote cote, Duel duel) {
    _lus.add(cote);
    final autre = cote == _Cote.defi ? _Cote.reponse : _Cote.defi;
    final autreVideo = autre == _Cote.defi ? duel.videoDefi : duel.videoReponse;
    setState(() => _enLecture =
        (!_lus.contains(autre) && autreVideo != null) ? autre : null);
  }

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(duelControllerProvider(widget.duelId));
    final duel = etat.duel;

    // La lecture démarre d'elle-même par la vidéo du défi, dès que le duel est connu.
    if (duel != null && !_lectureLancee && duel.videoDefi != null) {
      _lectureLancee = true;
      _enLecture = _Cote.defi;
    }

    return Scaffold(
      backgroundColor: RakireColors.fond,
      extendBodyBehindAppBar: true,
      appBar: AppBar(
        backgroundColor: Colors.transparent,
        elevation: 0,
        actions: [
          // Une taquinerie qui dérape se signale depuis le duel lui-même.
          IconButton(
            tooltip: context.t.duelReport,
            icon: const Icon(Icons.flag_outlined),
            onPressed: () => signaler(
                context, CibleSignalement(TypeDeCible.duel, widget.duelId)),
          ),
        ],
      ),
      body: switch ((duel, etat)) {
        (final Duel d, _) => _contenu(d, etat),
        (_, DuelState(introuvable: true)) => _Message(
            context.t.duelUnavailable),
        (_, DuelState(erreur: final String e)) => _Message(e,
            onReessayer: () => ref
                .read(duelControllerProvider(widget.duelId).notifier)
                .rafraichir()),
        _ => const Center(child: CircularProgressIndicator()),
      },
    );
  }

  Widget _contenu(Duel duel, DuelState etat) {
    final connexion = ref.watch(connectionProvider).value ?? ConnectionKind.payante;
    final modeEconomie = ref.watch(authControllerProvider).value?.dataSaver ?? false;

    Widget moitie(_Cote cote) {
      final defi = cote == _Cote.defi;
      return _Moitie(
        video: defi ? duel.videoDefi : duel.videoReponse,
        auteur: defi ? duel.defieur : duel.adversaire,
        fond: defi ? const Color(0xFF3A2A2E) : const Color(0xFF25304A),
        enLecture: _enLecture == cote,
        connexion: connexion,
        modeEconomie: modeEconomie,
        onTap: () => _basculer(cote),
        onTermine: () => _termine(cote, duel),
      );
    }

    return Column(
      children: [
        Expanded(
          child: Stack(
            children: [
              Row(children: [
                Expanded(child: moitie(_Cote.defi)),
                const SizedBox(width: 2),
                Expanded(child: moitie(_Cote.reponse)),
              ]),
              // Les @pseudos, en haut de chaque côté, aux couleurs de la maquette.
              Positioned(
                left: 12,
                top: MediaQuery.paddingOf(context).top + 56,
                child: _Pseudo(duel.defieur, fond: RakireColors.laterite,
                    texte: RakireColors.coton),
              ),
              Positioned(
                right: 12,
                top: MediaQuery.paddingOf(context).top + 56,
                child: _Pseudo(duel.adversaire, fond: RakireColors.soleil,
                    texte: RakireColors.indigo),
              ),
              Center(
                child: IgnorePointer(
                  child: Container(
                    width: 76,
                    height: 76,
                    decoration: const BoxDecoration(
                        color: RakireColors.coton, shape: BoxShape.circle),
                    alignment: Alignment.center,
                    child: const RakireLogo.symbole(largeur: 54),
                  ),
                ),
              ),
            ],
          ),
        ),
        _PanneauVote(duel: duel, etat: etat),
      ],
    );
  }
}

/// Un côté du duel : l'aperçu, ou la vidéo quand c'est son tour.
class _Moitie extends StatelessWidget {
  const _Moitie({
    required this.video,
    required this.auteur,
    required this.fond,
    required this.enLecture,
    required this.connexion,
    required this.modeEconomie,
    required this.onTap,
    required this.onTermine,
  });

  final FeedVideo? video;
  final AppUser auteur;
  final Color fond;
  final bool enLecture;
  final ConnectionKind connexion;
  final bool modeEconomie;
  final VoidCallback onTap;
  final VoidCallback onTermine;

  @override
  Widget build(BuildContext context) {
    final v = video;
    if (v == null) {
      return ColoredBox(
        color: fond,
        child: Center(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Text(context.t.duelWaitingFor(auteur.username),
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodySmall),
          ),
        ),
      );
    }
    return Semantics(
      button: true,
      label: enLecture
          ? context.t.duelStopVideoOf(auteur.username)
          : context.t.duelPlayVideoOf(auteur.username),
      child: GestureDetector(
        onTap: onTap,
        child: ColoredBox(
          color: fond,
          child: Stack(fit: StackFit.expand, children: [
            if (v.thumbnailUrl != null)
              Image.network(v.thumbnailUrl!,
                  fit: BoxFit.cover,
                  errorBuilder: (_, _, _) => const SizedBox.shrink()),
            if (enLecture)
              _Lecteur(
                  video: v,
                  connexion: connexion,
                  modeEconomie: modeEconomie,
                  onTermine: onTermine)
            else
              const Center(
                child: Icon(Icons.play_circle_fill,
                    size: 48, color: Color(0xCCFFF6E9)),
              ),
          ]),
        ),
      ),
    );
  }
}

/// Le lecteur d'un côté. Créé quand son tour vient, détruit dès qu'il passe.
class _Lecteur extends StatefulWidget {
  const _Lecteur({
    required this.video,
    required this.connexion,
    required this.modeEconomie,
    required this.onTermine,
  });

  final FeedVideo video;
  final ConnectionKind connexion;
  final bool modeEconomie;
  final VoidCallback onTermine;

  @override
  State<_Lecteur> createState() => _LecteurState();
}

class _LecteurState extends State<_Lecteur> {
  VideoPlayerController? _lecteur;
  bool _echec = false;
  bool _finSignalee = false;

  @override
  void initState() {
    super.initState();
    _preparer();
  }

  Future<void> _preparer() async {
    final url = widget.video.urlDeLecture(
        connexion: widget.connexion, modeEconomie: widget.modeEconomie);
    if (url == null) {
      setState(() => _echec = true);
      return;
    }
    final lecteur = VideoPlayerController.networkUrl(Uri.parse(url));
    try {
      await lecteur.initialize();
      if (!mounted) {
        await lecteur.dispose();
        return;
      }
      lecteur.addListener(_surveillerFin);
      setState(() => _lecteur = lecteur);
      await lecteur.play();
    } catch (_) {
      await lecteur.dispose();
      if (mounted) setState(() => _echec = true);
    }
  }

  void _surveillerFin() {
    final v = _lecteur?.value;
    if (v == null || _finSignalee || !v.isInitialized) return;
    if (v.duration > Duration.zero && v.position >= v.duration) {
      _finSignalee = true;
      widget.onTermine();
    }
  }

  @override
  void dispose() {
    _lecteur?.removeListener(_surveillerFin);
    _lecteur?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final lecteur = _lecteur;
    if (_echec) {
      return const Center(
          child: Icon(Icons.error_outline, color: RakireColors.coton));
    }
    if (lecteur == null) {
      return const Center(child: CircularProgressIndicator());
    }
    return FittedBox(
      fit: BoxFit.cover,
      clipBehavior: Clip.hardEdge,
      child: SizedBox(
        width: lecteur.value.size.width,
        height: lecteur.value.size.height,
        child: VideoPlayer(lecteur),
      ),
    );
  }
}

class _Pseudo extends StatelessWidget {
  const _Pseudo(this.user, {required this.fond, required this.texte});

  final AppUser user;
  final Color fond;
  final Color texte;

  @override
  Widget build(BuildContext context) {
    return ConstrainedBox(
      constraints: BoxConstraints(maxWidth: MediaQuery.sizeOf(context).width / 2 - 24),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 2),
        decoration: BoxDecoration(color: fond, borderRadius: BorderRadius.circular(10)),
        child: Text('@${user.username}',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              fontFamily: AppTheme.policeTitres,
              fontWeight: FontWeight.w800,
              fontSize: 18,
              color: texte,
            )),
      ),
    );
  }
}

/// Le bas de l'écran : titre, compte à rebours, scores, et le vote quand il est possible.
class _PanneauVote extends ConsumerWidget {
  const _PanneauVote({required this.duel, required this.etat});

  final Duel duel;
  final DuelState etat;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final moiId = ref.watch(authControllerProvider).value?.user.id;
    final texte = Theme.of(context).textTheme;

    return Container(
      decoration: const BoxDecoration(
        color: RakireColors.fond,
        borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
      ),
      padding: EdgeInsets.fromLTRB(16, 16, 16, 14 + MediaQuery.paddingOf(context).bottom),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(context.t.duelBadge,
              style: texte.labelSmall?.copyWith(
                  color: RakireColors.soleil, letterSpacing: 1.2)),
          Row(
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              Expanded(
                child: Text(duel.alliance.titre,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                        fontFamily: AppTheme.policeTitres,
                        fontWeight: FontWeight.w800,
                        fontSize: 20)),
              ),
              const SizedBox(width: 8),
              _Echeance(duel: duel),
            ],
          ),
          const SizedBox(height: 10),
          if (duel.statut != DuelStatut.enAttente) ...[
            _Scores(duel: duel),
            const SizedBox(height: 14),
          ],
          _Actions(duel: duel, etat: etat, moiId: moiId),
        ],
      ),
    );
  }
}

/// « Fin du vote dans 03:12:45 », qui s'égrène.
class _Echeance extends StatefulWidget {
  const _Echeance({required this.duel});

  final Duel duel;

  @override
  State<_Echeance> createState() => _EcheanceState();
}

class _EcheanceState extends State<_Echeance> {
  Timer? _tic;

  @override
  void initState() {
    super.initState();
    _tic = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() {});
    });
  }

  @override
  void dispose() {
    _tic?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final d = widget.duel;
    final maintenant = DateTime.now();
    final String libelle;
    if (d.statut == DuelStatut.enAttente) {
      libelle = context.t.duelInvitationCountdown(
          tempsRestant(d.expireLe, maintenant: maintenant));
    } else if (d.voteOuvert(maintenant)) {
      libelle = context.t.duelVoteEndsIn(
          tempsRestant(d.finDuVote!, maintenant: maintenant));
    } else {
      libelle = context.t.duelVoteOver;
    }
    return Text(libelle,
        style: Theme.of(context)
            .textTheme
            .bodySmall
            ?.copyWith(color: RakireColors.coton.withValues(alpha: 0.8)));
  }
}

class _Scores extends StatelessWidget {
  const _Scores({required this.duel});

  final Duel duel;

  @override
  Widget build(BuildContext context) {
    final a = duel.pourcentDefieur;
    final b = duel.pourcentAdversaire;
    final style = Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 13);
    final gras = style?.copyWith(fontWeight: FontWeight.w700);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(children: [
          Expanded(
            child: Text.rich(
                TextSpan(children: [
                  TextSpan(text: '@${duel.defieur.username} · '),
                  TextSpan(text: a == null ? '—' : context.t.duelPercent(a), style: gras),
                ]),
                style: style,
                overflow: TextOverflow.ellipsis),
          ),
          Expanded(
            child: Text.rich(
                TextSpan(children: [
                  TextSpan(text: b == null ? '—' : context.t.duelPercent(b), style: gras),
                  TextSpan(text: ' · @${duel.adversaire.username}'),
                ]),
                style: style,
                textAlign: TextAlign.end,
                overflow: TextOverflow.ellipsis),
          ),
        ]),
        const SizedBox(height: 8),
        Semantics(
          label: a == null
              ? context.t.duelNoVoteYet
              : context.t.duelScoresSemantics(
                  duel.defieur.username, a, duel.adversaire.username, b!),
          child: ClipRRect(
            borderRadius: BorderRadius.circular(999),
            child: SizedBox(
              height: 12,
              child: a == null
                  ? const ColoredBox(color: RakireColors.trait)
                  : Row(children: [
                      if (a > 0)
                        Expanded(flex: a, child: const ColoredBox(color: RakireColors.laterite)),
                      if (b! > 0)
                        Expanded(flex: b, child: const ColoredBox(color: RakireColors.soleil)),
                    ]),
            ),
          ),
        ),
      ],
    );
  }
}

/// Voter, ou dire pourquoi on ne vote pas.
class _Actions extends ConsumerWidget {
  const _Actions({required this.duel, required this.etat, required this.moiId});

  final Duel duel;
  final DuelState etat;
  final String? moiId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final texte = Theme.of(context).textTheme.bodyMedium;
    final maintenant = DateTime.now();

    switch (duel.statut) {
      case DuelStatut.enAttente:
        if (moiId == duel.adversaire.id) {
          return ActionsInvitation(
            duel: duel,
            apresAcceptation: (_) => ref
                .read(duelControllerProvider(duel.id).notifier)
                .rafraichir(),
            apresRefus: () => Navigator.of(context).maybePop(),
          );
        }
        return Text(context.t.duelWaitingForSentence(duel.adversaire.username),
            style: texte);
      case DuelStatut.refuse:
      case DuelStatut.expire:
      case DuelStatut.annule:
      case DuelStatut.inconnu:
        // Neutre à dessein : ni motif, ni nom de groupe (règle 4.1).
        return Text(context.t.duelDidNotHappen, style: texte);
      case DuelStatut.actif:
      case DuelStatut.termine:
        break;
    }

    final vote = _etatDuVote(context, ref, texte, maintenant);
    if (!duel.estParticipant(moiId)) return vote;
    // Entre participants, la rakiré se termine par un geste : le cadeau de réconciliation.
    final autre = moiId == duel.defieur.id ? duel.adversaire : duel.defieur;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      vote,
      const SizedBox(height: 12),
      OutlinedButton.icon(
        icon: const Text('🌰', style: TextStyle(fontSize: 18)),
        label: Text(context.t.giftReconcile(autre.username),
            maxLines: 2, textAlign: TextAlign.center),
        onPressed: () => offrirUnCadeau(
          context,
          contexte: ContexteDuCadeau(destinataireId: autre.id, duelId: duel.id),
          destinataire: autre.username,
          reconciliation: true,
        ),
      ),
    ]);
  }

  Widget _etatDuVote(BuildContext context, WidgetRef ref, TextStyle? texte, DateTime maintenant) {
    if (!duel.voteOuvert(maintenant)) {
      final gagnant = duel.gagnant;
      return Text(
        duel.statut != DuelStatut.termine
            ? context.t.duelResultPending
            : gagnant == null
                ? context.t.duelTie
                : context.t.duelWinner(gagnant.username),
        style: texte,
      );
    }
    if (duel.estParticipant(moiId)) {
      return Text(context.t.duelParticipantCannotVote,
          style: texte);
    }
    if (duel.monVoteId != null) {
      final choisi =
          duel.monVoteId == duel.defieur.id ? duel.defieur : duel.adversaire;
      return Text(context.t.duelYouVotedFor(choisi.username), style: texte);
    }

    Future<void> voter(AppUser pour) async {
      final messager = ScaffoldMessenger.of(context);
      final erreur =
          await ref.read(duelControllerProvider(duel.id).notifier).voter(pour.id);
      if (erreur != null) {
        messager.showSnackBar(SnackBar(content: Text(erreur)));
      }
    }

    Widget bouton(AppUser pour, Color fond, Color encre) => Expanded(
          child: SizedBox(
            height: 48,
            child: FilledButton(
              style: FilledButton.styleFrom(
                backgroundColor: fond,
                foregroundColor: encre,
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
              ),
              onPressed: etat.enVote ? null : () => voter(pour),
              child: Text(context.t.duelVoteFor(pour.username),
                  maxLines: 1, overflow: TextOverflow.ellipsis),
            ),
          ),
        );

    return Row(children: [
      bouton(duel.defieur, RakireColors.laterite, RakireColors.coton),
      const SizedBox(width: 10),
      bouton(duel.adversaire, RakireColors.soleil, RakireColors.indigo),
    ]);
  }
}

class _Message extends StatelessWidget {
  const _Message(this.texte, {this.onReessayer});

  final String texte;
  final VoidCallback? onReessayer;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Text(texte, textAlign: TextAlign.center),
          if (onReessayer != null) ...[
            const SizedBox(height: 12),
            OutlinedButton(onPressed: onReessayer, child: Text(context.t.commonRetry)),
          ],
        ]),
      ),
    );
  }
}
