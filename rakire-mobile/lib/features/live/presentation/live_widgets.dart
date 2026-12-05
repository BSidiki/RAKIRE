import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/domain/user.dart';
import '../../../core/format/nombres.dart';
import '../../../core/theme/app_theme.dart';
import '../../../l10n/l10n.dart';
import '../../gifts/presentation/gift_animation.dart';
import '../../messaging/presentation/inbox_screen.dart' show Avatar;
import '../application/live_controllers.dart';
import '../domain/live.dart';

/// Pastille rouge « EN DIRECT ».
class PastilleEnDirect extends StatelessWidget {
  const PastilleEnDirect({super.key});

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
        decoration: BoxDecoration(
            color: RakireColors.laterite, borderRadius: BorderRadius.circular(6)),
        child: Text(context.t.liveBadge,
            style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w800, letterSpacing: 0.5)),
      );
}

/// En haut d'un direct : l'hôte, la pastille, les spectateurs, et de quoi fermer.
class EnteteDuDirect extends StatelessWidget {
  const EnteteDuDirect({
    super.key,
    required this.hote,
    required this.spectateurs,
    required this.onFermer,
    this.actions = const [],
  });

  final AppUser hote;
  final int spectateurs;
  final VoidCallback onFermer;
  final List<Widget> actions;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(12, 8, 4, 0),
        child: Row(children: [
          Avatar(hote, rayon: 18),
          const SizedBox(width: 8),
          Flexible(
            child: Text('@${hote.username}',
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontWeight: FontWeight.w700, shadows: _ombre)),
          ),
          const SizedBox(width: 8),
          const PastilleEnDirect(),
          const SizedBox(width: 8),
          Semantics(
            label: context.t.liveViewers(spectateurs),
            child: Row(children: [
              const Icon(Icons.visibility, size: 16, shadows: _ombre),
              const SizedBox(width: 2),
              Text(nombreCourt(spectateurs), style: const TextStyle(shadows: _ombre)),
            ]),
          ),
          const Spacer(),
          ...actions,
          IconButton(
            tooltip: context.t.commonClose,
            icon: const Icon(Icons.close, shadows: _ombre),
            onPressed: onFermer,
          ),
        ]),
      );
}

const _ombre = [Shadow(blurRadius: 4, color: Colors.black54)];

/// Le chat d'un direct, par-dessus l'image : les derniers messages, et la saisie.
///
/// [onAppuiLong] sur un message : l'hôte y bannit l'auteur.
class ChatDuDirect extends ConsumerStatefulWidget {
  const ChatDuDirect({
    super.key,
    required this.liveId,
    this.onCadeau,
    this.onAppuiLong,
  });

  final String liveId;
  final VoidCallback? onCadeau;
  final void Function(MessageDuChat)? onAppuiLong;

  @override
  ConsumerState<ChatDuDirect> createState() => _ChatDuDirectState();
}

class _ChatDuDirectState extends ConsumerState<ChatDuDirect> {
  final _saisie = TextEditingController();
  bool _envoi = false;

  @override
  void dispose() {
    _saisie.dispose();
    super.dispose();
  }

  Future<void> _envoyer() async {
    if (_envoi || _saisie.text.trim().isEmpty) return;
    setState(() => _envoi = true);
    final messager = ScaffoldMessenger.of(context);
    final erreur =
        await ref.read(directProvider(widget.liveId).notifier).ecrire(_saisie.text);
    if (!mounted) return;
    setState(() => _envoi = false);
    if (erreur == null) {
      _saisie.clear();
    } else {
      messager.showSnackBar(SnackBar(content: Text(erreur)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final messages = ref.watch(directProvider(widget.liveId).select((s) => s.messages));
    return Column(mainAxisSize: MainAxisSize.min, children: [
      SizedBox(
        height: 220,
        // Les messages remontent du bas, et s'estompent vers le haut : l'image reste
        // lisible derrière.
        child: ShaderMask(
          shaderCallback: (r) => const LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.center,
            colors: [Colors.transparent, Colors.white],
          ).createShader(r),
          blendMode: BlendMode.dstIn,
          child: ListView.builder(
            reverse: true,
            padding: const EdgeInsets.symmetric(horizontal: 12),
            itemCount: messages.length,
            itemBuilder: (context, i) {
              final m = messages[messages.length - 1 - i];
              return GestureDetector(
                onLongPress: widget.onAppuiLong == null ? null : () => widget.onAppuiLong!(m),
                child: Padding(
                  padding: const EdgeInsets.symmetric(vertical: 3),
                  child: Text.rich(TextSpan(children: [
                    TextSpan(
                        text: '${m.auteur.username}  ',
                        style: const TextStyle(fontWeight: FontWeight.w700, color: RakireColors.soleil)),
                    TextSpan(text: m.contenu),
                  ]), style: const TextStyle(shadows: _ombre)),
                ),
              );
            },
          ),
        ),
      ),
      Padding(
        padding: const EdgeInsets.fromLTRB(12, 4, 8, 8),
        child: Row(children: [
          Expanded(
            child: TextField(
              controller: _saisie,
              enabled: !_envoi,
              maxLines: 1,
              inputFormatters: [LengthLimitingTextInputFormatter(ChatRules.longueurMax)],
              textInputAction: TextInputAction.send,
              onSubmitted: (_) => _envoyer(),
              decoration: InputDecoration(
                hintText: context.t.liveChatHint,
                isDense: true,
                filled: true,
                fillColor: Colors.black45,
                border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(24), borderSide: BorderSide.none),
              ),
            ),
          ),
          if (widget.onCadeau != null)
            IconButton(
              tooltip: context.t.giftAction,
              icon: const Icon(Icons.card_giftcard, color: RakireColors.soleil),
              onPressed: widget.onCadeau,
            ),
        ]),
      ),
    ]);
  }
}

/// Joue l'animation de chaque cadeau annoncé dans le direct, avec son expéditeur.
class AnimationDesCadeaux extends ConsumerStatefulWidget {
  const AnimationDesCadeaux({super.key, required this.liveId, required this.child});

  final String liveId;
  final Widget child;

  @override
  ConsumerState<AnimationDesCadeaux> createState() => _AnimationDesCadeauxState();
}

class _AnimationDesCadeauxState extends ConsumerState<AnimationDesCadeaux> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      ref.read(directProvider(widget.liveId).notifier).cadeaux.listen((c) {
        if (!mounted) return;
        jouerLeCadeau(context, c.cadeau,
            legende: context.t.liveGiftFrom(c.expediteur.username, c.cadeau.libelle));
      });
    });
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
