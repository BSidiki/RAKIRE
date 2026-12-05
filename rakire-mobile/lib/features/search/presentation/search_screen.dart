import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../../core/format/nombres.dart';
import '../../../core/theme/app_theme.dart';
import '../../feed/presentation/hashtag_screen.dart';
import '../../profile/presentation/profile_screen.dart';
import '../../sounds/domain/sound.dart';
import '../../sounds/presentation/sound_screen.dart';
import '../../upload/domain/hashtags.dart';
import '../application/search_controller.dart';
import '../../../l10n/l10n.dart';

/// La loupe de la maquette : comptes, sons et mots-dièse.
///
/// Les mots-dièse n'ont pas de recherche côté serveur, seulement leur liste de vidéos : on
/// propose donc le mot-dièse tapé, sans prétendre en connaître d'autres.
class SearchScreen extends ConsumerStatefulWidget {
  const SearchScreen({super.key});

  @override
  ConsumerState<SearchScreen> createState() => _SearchScreenState();
}

class _SearchScreenState extends ConsumerState<SearchScreen> {
  final _champ = TextEditingController();

  @override
  void dispose() {
    _champ.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(rechercheProvider);
    final controleur = ref.read(rechercheProvider.notifier);

    return DefaultTabController(
      length: 3,
      child: Scaffold(
        appBar: AppBar(
          titleSpacing: 0,
          title: TextField(
            controller: _champ,
            autofocus: true,
            textInputAction: TextInputAction.search,
            onChanged: controleur.saisir,
            decoration: InputDecoration(
              hintText: context.t.feedSearch,
              border: InputBorder.none,
              suffixIcon: etat.requete.isEmpty
                  ? null
                  : IconButton(
                      tooltip: context.t.searchClear,
                      icon: const Icon(Icons.close),
                      onPressed: () {
                        _champ.clear();
                        controleur.saisir('');
                      },
                    ),
            ),
          ),
          bottom: TabBar(
            indicatorColor: RakireColors.soleil,
            tabs: [
              Tab(text: context.t.searchTabAccounts),
              Tab(text: context.t.searchTabSounds),
              Tab(text: context.t.searchTabHashtags),
            ],
          ),
        ),
        body: TabBarView(children: [
          _Comptes(etat: etat, controleur: controleur),
          _Sons(etat: etat, controleur: controleur),
          _MotDiese(requete: etat.requete),
        ]),
      ),
    );
  }
}

class _Comptes extends StatelessWidget {
  const _Comptes({required this.etat, required this.controleur});

  final SearchState etat;
  final RechercheController controleur;

  @override
  Widget build(BuildContext context) {
    if (etat.estMotDiese) {
      return _Indication(context.t.searchHashtagsElsewhere);
    }
    if (etat.tropCourte) {
      return _Indication(context.t.searchAccountsTooShort);
    }
    if (etat.erreur != null && etat.comptes.isEmpty) {
      return _Indication(etat.erreur!, action: controleur.reessayer);
    }
    if (!etat.cherche) {
      return const Center(child: CircularProgressIndicator());
    }
    if (etat.comptes.isEmpty) {
      return _Indication(context.t.searchNoAccounts(etat.requete.trim()));
    }
    return NotificationListener<ScrollNotification>(
      onNotification: (n) {
        if (n.metrics.extentAfter < 300) controleur.chargerLaSuite();
        return false;
      },
      child: ListView.builder(
        itemCount: etat.comptes.length + (etat.chargement ? 1 : 0),
        itemBuilder: (context, i) {
          if (i >= etat.comptes.length) {
            return const Padding(
              padding: EdgeInsets.all(16),
              child: Center(child: CircularProgressIndicator()),
            );
          }
          return _LigneCompte(etat.comptes[i]);
        },
      ),
    );
  }
}

/// Les sons : tendances tant que rien n'est tapé, puis ceux dont le titre commence ainsi.
class _Sons extends ConsumerWidget {
  const _Sons({required this.etat, required this.controleur});

  final SearchState etat;
  final RechercheController controleur;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    if (etat.requete.trim().isEmpty) {
      return switch (ref.watch(tendancesSonsProvider)) {
        AsyncData(value: final sons) when sons.isEmpty =>
          _Indication(context.t.searchNoSounds),
        AsyncData(value: final sons) => ListView(children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
              child: Text(context.t.searchTrending, style: Theme.of(context).textTheme.titleSmall),
            ),
            for (final son in sons) _LigneSon(son),
          ]),
        AsyncError() => _Indication(context.t.searchTrendingFailed,
            action: () async => ref.invalidate(tendancesSonsProvider)),
        _ => const Center(child: CircularProgressIndicator()),
      };
    }
    if (etat.estMotDiese) {
      return _Indication(context.t.searchHashtagsElsewhere);
    }
    if (etat.tropCourte) {
      return _Indication(context.t.searchSoundsTooShort);
    }
    if (etat.erreur != null && etat.sons.isEmpty) {
      return _Indication(etat.erreur!, action: controleur.reessayer);
    }
    if (!etat.cherche) {
      return const Center(child: CircularProgressIndicator());
    }
    if (etat.sons.isEmpty) {
      return _Indication(context.t.searchNoSoundsFor(etat.requete.trim()));
    }
    return ListView(children: [for (final son in etat.sons) _LigneSon(son)]);
  }
}

class _LigneSon extends StatelessWidget {
  const _LigneSon(this.son);

  final Sound son;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      onTap: () => Navigator.of(context)
          .push(MaterialPageRoute(builder: (_) => SoundScreen(soundId: son.id))),
      leading: Container(
        width: 44,
        height: 44,
        decoration: BoxDecoration(
            color: RakireColors.indigo, borderRadius: BorderRadius.circular(8)),
        child: const Icon(Icons.music_note, color: RakireColors.soleil),
      ),
      title: Text(son.title, maxLines: 1, overflow: TextOverflow.ellipsis),
      subtitle: Text(
        [
          if (son.auteur != null) son.auteur!,
          context.t.soundUseCount(son.useCount, nombreCourt(son.useCount)),
        ].join(' · '),
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
      ),
    );
  }
}

class _LigneCompte extends StatelessWidget {
  const _LigneCompte(this.user);

  final AppUser user;

  @override
  Widget build(BuildContext context) {
    final details = [
      '@${user.username}',
      if (user.cityName != null) user.cityName!,
      context.t.searchFollowerCount(user.followerCount, nombreCourt(user.followerCount)),
    ].join(' · ');
    return ListTile(
      onTap: () => Navigator.of(context).push(
          MaterialPageRoute(builder: (_) => ProfileScreen(username: user.username))),
      leading: CircleAvatar(
        backgroundColor: RakireColors.indigo,
        backgroundImage: user.avatarUrl == null ? null : NetworkImage(user.avatarUrl!),
        child: user.avatarUrl != null
            ? null
            : Text(user.displayName.characters.take(1).toString(),
                style: const TextStyle(
                    fontFamily: AppTheme.policeTitres,
                    fontWeight: FontWeight.w800,
                    color: RakireColors.soleil)),
      ),
      title: Text(user.displayName),
      subtitle: Text(details, maxLines: 1, overflow: TextOverflow.ellipsis),
      trailing: user.isFollowedByMe
          ? Text(context.t.searchFollowed, style: const TextStyle(fontSize: 12))
          : null,
    );
  }
}

class _MotDiese extends StatelessWidget {
  const _MotDiese({required this.requete});

  final String requete;

  @override
  Widget build(BuildContext context) {
    if (requete.trim().isEmpty) {
      return _Indication(context.t.searchHashtagPrompt);
    }
    final tag = Hashtags.depuisSaisie(requete);
    if (tag == null) {
      return _Indication(context.t.searchHashtagInvalid);
    }
    return ListView(children: [
      ListTile(
        leading: const CircleAvatar(
          backgroundColor: RakireColors.surface,
          child: Text('#', style: TextStyle(color: RakireColors.soleil, fontSize: 20)),
        ),
        title: Text('#$tag'),
        subtitle: Text(context.t.searchSeeVideos),
        onTap: () => Navigator.of(context)
            .push(MaterialPageRoute(builder: (_) => HashtagScreen(tag: tag))),
      ),
    ]);
  }
}

class _Indication extends StatelessWidget {
  const _Indication(this.texte, {this.action});

  final String texte;
  final Future<void> Function()? action;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Text(texte,
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodyMedium),
          if (action != null) ...[
            const SizedBox(height: 12),
            OutlinedButton(onPressed: action, child: Text(context.t.commonRetry)),
          ],
        ]),
      ),
    );
  }
}
