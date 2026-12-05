import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/config/app_config.dart';
import '../../../core/domain/user.dart';
import '../../../core/errors/api_error.dart';
import '../../../core/format/nombres.dart';
import '../../../core/providers.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../../profile/presentation/profile_screen.dart';
import '../../profile/presentation/settings_screen.dart';
import '../domain/leaderboard.dart';
import '../../../l10n/l10n.dart';

/// Un palmarès, gardé le temps de l'écran : basculer semaine / mois et revenir ne
/// retélécharge rien.
final palmaresProvider = FutureProvider.autoDispose.family<Leaderboard, RequeteClassement>(
    (ref, requete) => ref.watch(rankingsApiProvider).palmares(requete));

/// « Top » : les créateurs de ma ville, ou du pays, cette semaine ou ce mois.
class RankingsScreen extends ConsumerStatefulWidget {
  const RankingsScreen({super.key});

  @override
  ConsumerState<RankingsScreen> createState() => _RankingsScreenState();
}

class _RankingsScreenState extends ConsumerState<RankingsScreen> {
  Portee? _portee;
  Periode _periode = Periode.semaine;

  @override
  Widget build(BuildContext context) {
    final moi = ref.watch(authControllerProvider).value?.user;
    // Sans choix explicite : sa ville si elle est connue, le pays sinon.
    final portee = _portee ?? (moi?.cityId != null ? Portee.ville : Portee.pays);

    return Scaffold(
      appBar: AppBar(title: Text(context.t.rankingTitle)),
      body: Column(children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
          child: Column(children: [
            SegmentedButton<Portee>(
              showSelectedIcon: false,
              segments: [
                ButtonSegment(
                    value: Portee.ville, label: Text(moi?.cityName ?? context.t.rankingMyCity)),
                ButtonSegment(value: Portee.pays, label: Text(context.t.rankingCountry)),
              ],
              selected: {portee},
              onSelectionChanged: (choix) => setState(() => _portee = choix.single),
            ),
            const SizedBox(height: 8),
            SegmentedButton<Periode>(
              showSelectedIcon: false,
              segments: [
                ButtonSegment(value: Periode.semaine, label: Text(context.t.rankingWeek)),
                ButtonSegment(value: Periode.mois, label: Text(context.t.rankingMonth)),
              ],
              selected: {_periode},
              onSelectionChanged: (choix) => setState(() => _periode = choix.single),
            ),
          ]),
        ),
        const SizedBox(height: 8),
        Expanded(child: _contenu(moi, portee)),
      ]),
    );
  }

  Widget _contenu(AppUser? moi, Portee portee) {
    if (portee == Portee.ville && moi?.cityId == null) {
      return _Message(
        context.t.rankingNoCity,
        bouton: context.t.rankingPickCity,
        action: () => Navigator.of(context)
            .push(MaterialPageRoute(builder: (_) => const SettingsScreen())),
      );
    }
    final requete = RequeteClassement(
      portee: portee,
      periode: _periode,
      lieu: portee == Portee.ville
          ? moi!.cityId!
          : (moi?.cityCountryCode ?? AppConfig.paysParDefaut),
    );

    return switch (ref.watch(palmaresProvider(requete))) {
      AsyncData(value: final palmares) when palmares.entrees.isEmpty => _Message(
          context.t.rankingEmpty,
          bouton: context.t.commonRefresh,
          action: () => ref.invalidate(palmaresProvider(requete)),
        ),
      AsyncData(value: final palmares) => RefreshIndicator(
          onRefresh: () => ref.refresh(palmaresProvider(requete).future),
          child: _Liste(palmares: palmares, moiId: moi?.id, periode: _periode),
        ),
      AsyncError(:final error) => _Message(
          error is ApiError ? error.message : ApiError.reseau.message,
          bouton: context.t.commonRetry,
          action: () => ref.invalidate(palmaresProvider(requete)),
        ),
      _ => const Center(child: CircularProgressIndicator()),
    };
  }
}

class _Liste extends StatelessWidget {
  const _Liste({required this.palmares, required this.moiId, required this.periode});

  final Leaderboard palmares;
  final String? moiId;
  final Periode periode;

  @override
  Widget build(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    final d = palmares.debut;
    final jj = d.day.toString().padLeft(2, '0');
    final mm = d.month.toString().padLeft(2, '0');
    final depuis = periode == Periode.semaine
        ? context.t.rankingWeekOf(jj, mm)
        : context.t.rankingMonthOf(mm, '${d.year}');
    final mien = palmares.pour(moiId);

    return ListView(
      padding: const EdgeInsets.only(bottom: 24),
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 4, 16, 8),
          child: Text(
            [depuis, if (mien != null) context.t.rankingYouAre(ordinal(mien.rang))].join(' · '),
            style: texte.bodySmall,
          ),
        ),
        for (final e in palmares.entrees) _Ligne(entree: e, estMoi: e.user.id == moiId),
      ],
    );
  }
}

class _Ligne extends StatelessWidget {
  const _Ligne({required this.entree, required this.estMoi});

  final LeaderboardEntry entree;
  final bool estMoi;

  @override
  Widget build(BuildContext context) {
    final user = entree.user;
    // Le podium aux couleurs de la marque, le reste en retrait.
    final couleurRang = switch (entree.rang) {
      1 => RakireColors.soleil,
      2 => RakireColors.coton,
      3 => RakireColors.laterite,
      _ => RakireColors.coton.withValues(alpha: 0.6),
    };
    return Material(
      color: estMoi ? RakireColors.surface : Colors.transparent,
      child: ListTile(
        onTap: () => Navigator.of(context).push(
            MaterialPageRoute(builder: (_) => ProfileScreen(username: user.username))),
        leading: SizedBox(
          width: 84,
          child: Row(children: [
            SizedBox(
              width: 32,
              child: Text('${entree.rang}',
                  textAlign: TextAlign.center,
                  style: TextStyle(
                      fontFamily: AppTheme.policeTitres,
                      fontWeight: FontWeight.w800,
                      fontSize: 20,
                      color: couleurRang)),
            ),
            const SizedBox(width: 8),
            CircleAvatar(
              radius: 20,
              backgroundColor: RakireColors.indigo,
              backgroundImage:
                  user.avatarUrl == null ? null : NetworkImage(user.avatarUrl!),
              child: user.avatarUrl != null
                  ? null
                  : Text(user.displayName.characters.take(1).toString(),
                      style: const TextStyle(color: RakireColors.soleil)),
            ),
          ]),
        ),
        title: Text(estMoi ? context.t.rankingMe(user.displayName) : user.displayName,
            maxLines: 1, overflow: TextOverflow.ellipsis),
        subtitle: Text('@${user.username}', maxLines: 1, overflow: TextOverflow.ellipsis),
        trailing: Text(context.t.rankingPoints(nombreCourt(entree.score)),
            style: const TextStyle(fontWeight: FontWeight.w600)),
      ),
    );
  }
}

class _Message extends StatelessWidget {
  const _Message(this.texte, {required this.bouton, required this.action});

  final String texte;
  final String bouton;
  final VoidCallback action;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          const Icon(Icons.emoji_events_outlined, size: 48),
          const SizedBox(height: 12),
          Text(texte,
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodyMedium),
          const SizedBox(height: 16),
          OutlinedButton(onPressed: action, child: Text(bouton)),
        ]),
      ),
    );
  }
}
