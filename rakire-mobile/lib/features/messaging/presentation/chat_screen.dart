import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../core/domain/user.dart';
import '../../../core/format/dates.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/application/auth_controller.dart';
import '../../feed/application/feed_controller.dart';
import '../../feed/domain/video.dart';
import '../../feed/presentation/video_grid.dart';
import '../../moderation/domain/report.dart';
import '../../moderation/presentation/report_sheet.dart';
import '../../profile/presentation/profile_screen.dart';
import '../application/messaging_controllers.dart';
import '../domain/messaging.dart';
import 'inbox_screen.dart';
import '../../../l10n/l10n.dart';

/// Ouvre la conversation avec cette personne — existante ou non encore commencée.
void ouvrirConversation(BuildContext context, AppUser autre, {String? conversationId}) {
  Navigator.of(context).push(MaterialPageRoute(
      builder: (_) => ChatScreen(autre: autre, conversationId: conversationId)));
}

/// Le fil d'une conversation à deux.
class ChatScreen extends ConsumerStatefulWidget {
  const ChatScreen({super.key, required this.autre, this.conversationId});

  final AppUser autre;
  final String? conversationId;

  @override
  ConsumerState<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends ConsumerState<ChatScreen> {
  final _saisie = TextEditingController();

  /// Capturé à la création : `ref` n'est plus utilisable dans `dispose`.
  late final ChatController _controleur = ref.read(chatProvider(widget.autre.id).notifier);

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _controleur.ouvrir(conversationId: widget.conversationId);
    });
  }

  @override
  void dispose() {
    _controleur.fermer();
    _saisie.dispose();
    super.dispose();
  }

  /// Une photo de la galerie, réduite sur le téléphone : un message n'a pas besoin de
  /// douze mégapixels, et l'envoi coûte au forfait de celui qui l'envoie.
  Future<void> _choisirUnePhoto() async {
    final choisie = await ImagePicker().pickImage(
      source: ImageSource.gallery,
      maxWidth: 1600,
      maxHeight: 1600,
      imageQuality: 80,
    );
    if (choisie == null || !mounted) return;
    await _controleur.envoyerPhoto(File(choisie.path), widget.autre);
  }

  void _envoyer() {
    final texte = _saisie.text;
    if (texte.trim().isEmpty) return;
    _saisie.clear();
    _controleur.envoyer(texte, widget.autre);
  }

  @override
  Widget build(BuildContext context) {
    final etat = ref.watch(chatProvider(widget.autre.id));
    final moi = ref.watch(authControllerProvider).value?.user.id;
    final sourdine = ref.watch(conversationsProvider.select((e) =>
        e.items.where((c) => c.autre.id == widget.autre.id).firstOrNull?.sourdine ?? false));

    return Scaffold(
      appBar: AppBar(
        titleSpacing: 0,
        title: InkWell(
          onTap: () => Navigator.of(context).push(MaterialPageRoute(
              builder: (_) => ProfileScreen(username: widget.autre.username))),
          child: Row(children: [
            Avatar(widget.autre, rayon: 18),
            const SizedBox(width: 10),
            Flexible(
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text(widget.autre.displayName, overflow: TextOverflow.ellipsis),
                Text('@${widget.autre.username}',
                    style: Theme.of(context).textTheme.bodySmall),
              ]),
            ),
          ]),
        ),
        actions: [
          if (etat.conversationId != null)
            PopupMenuButton<String>(
              onSelected: (choix) {
                if (choix == 'sourdine') _controleur.sourdine(!sourdine);
                if (choix == 'signaler') {
                  signaler(context, CibleSignalement(TypeDeCible.compte, widget.autre.id));
                }
              },
              itemBuilder: (_) => [
                PopupMenuItem(
                    value: 'sourdine',
                    child: Text(sourdine ? context.t.chatUnmute : context.t.chatMute)),
                PopupMenuItem(value: 'signaler', child: Text(context.t.profileReport)),
              ],
            ),
        ],
      ),
      body: Column(children: [
        Expanded(child: _fil(etat, moi)),
        if (etat.erreur != null)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
            child: Text(etat.erreur!,
                style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ),
        etat.ecritureImpossible ? _ecritureImpossible() : _barreDeSaisie(),
      ]),
    );
  }

  Widget _fil(ChatState etat, String? moi) {
    if (etat.messages.isEmpty) {
      if (etat.chargement) return const Center(child: CircularProgressIndicator());
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Text(context.t.chatEmpty(widget.autre.username),
              textAlign: TextAlign.center),
        ),
      );
    }
    return NotificationListener<ScrollNotification>(
      onNotification: (n) {
        // Liste inversée : la fin de défilement, ce sont les messages les plus anciens.
        if (n.metrics.extentAfter < 300) _controleur.chargerPlusAnciens();
        return false;
      },
      child: ListView.builder(
        reverse: true,
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        itemCount: etat.messages.length,
        itemBuilder: (context, i) => _Bulle(
          message: etat.messages[i],
          deMoi: etat.messages[i].deMoi(moi),
          onReessayer: () => _controleur.reessayer(etat.messages[i].id, widget.autre),
          onSignaler: () => signaler(
              context, CibleSignalement(TypeDeCible.message, etat.messages[i].id)),
        ),
      ),
    );
  }

  Widget _barreDeSaisie() {
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 4, 4, 8),
        child: Row(children: [
          IconButton(
            tooltip: context.t.chatSendPhoto,
            onPressed: _choisirUnePhoto,
            icon: const Icon(Icons.photo_outlined),
          ),
          Expanded(
            child: TextField(
              controller: _saisie,
              minLines: 1,
              maxLines: 5,
              textCapitalization: TextCapitalization.sentences,
              inputFormatters: [LengthLimitingTextInputFormatter(messageMax)],
              decoration: InputDecoration(
                hintText: context.t.chatInputHint,
                border: const OutlineInputBorder(
                    borderRadius: BorderRadius.all(Radius.circular(24))),
                contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
              ),
            ),
          ),
          IconButton(
            tooltip: context.t.chatSend,
            onPressed: _envoyer,
            icon: const Icon(Icons.send, color: RakireColors.soleil),
          ),
        ]),
      ),
    );
  }

  /// Le serveur refuse désormais mes messages. Neutre, sans motif : dire « vous avez été
  /// bloqué » révélerait une décision que l'autre personne n'a pas à justifier.
  Widget _ecritureImpossible() {
    return SafeArea(
      top: false,
      child: Container(
        width: double.infinity,
        padding: const EdgeInsets.all(16),
        color: RakireColors.surface,
        child: Text(context.t.chatCannotWrite,
            textAlign: TextAlign.center),
      ),
    );
  }
}

class _Bulle extends StatelessWidget {
  const _Bulle({
    required this.message,
    required this.deMoi,
    required this.onReessayer,
    required this.onSignaler,
  });

  final ChatMessage message;
  final bool deMoi;
  final VoidCallback onReessayer;
  final VoidCallback onSignaler;

  @override
  Widget build(BuildContext context) {
    final echec = message.etat == EtatDEnvoi.echec;
    final enCours = message.etat == EtatDEnvoi.enCours;
    final texte = Theme.of(context).textTheme;

    final bulle = Container(
      constraints: BoxConstraints(maxWidth: MediaQuery.sizeOf(context).width * 0.75),
      margin: const EdgeInsets.symmetric(vertical: 3),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      decoration: BoxDecoration(
        color: deMoi ? RakireColors.laterite : RakireColors.surface,
        borderRadius: BorderRadius.only(
          topLeft: const Radius.circular(16),
          topRight: const Radius.circular(16),
          bottomLeft: Radius.circular(deMoi ? 16 : 4),
          bottomRight: Radius.circular(deMoi ? 4 : 16),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          _contenu(context),
          const SizedBox(height: 2),
          Text(
            enCours ? context.t.chatSending : ilYa(message.createdAt),
            style: texte.bodySmall?.copyWith(fontSize: 10),
          ),
        ],
      ),
    );

    return Align(
      alignment: deMoi ? Alignment.centerRight : Alignment.centerLeft,
      child: Column(
        crossAxisAlignment: deMoi ? CrossAxisAlignment.end : CrossAxisAlignment.start,
        children: [
          GestureDetector(
            // Appui long sur un message reçu : le signaler.
            onLongPress: deMoi ? null : () => _menu(context),
            child: Opacity(opacity: enCours ? 0.7 : 1, child: bulle),
          ),
          if (echec)
            TextButton.icon(
              onPressed: onReessayer,
              icon: const Icon(Icons.error_outline, size: 16),
              label: Text(context.t.chatNotSentRetry),
              style: TextButton.styleFrom(
                  foregroundColor: Theme.of(context).colorScheme.error,
                  visualDensity: VisualDensity.compact),
            ),
        ],
      ),
    );
  }

  Widget _contenu(BuildContext context) {
    final texte = Theme.of(context).textTheme;
    switch (message.kind) {
      case 'IMAGE':
        final Widget image = message.fichierLocal != null
            ? Image.file(File(message.fichierLocal!), fit: BoxFit.cover)
            : message.mediaUrl != null
                ? Image.network(message.mediaUrl!,
                    fit: BoxFit.cover,
                    errorBuilder: (_, _, _) => const SizedBox(
                        height: 120, child: Center(child: Icon(Icons.broken_image_outlined))))
                : const SizedBox(height: 120, child: Center(child: Icon(Icons.image)));
        return GestureDetector(
          onTap: message.mediaUrl == null && message.fichierLocal == null
              ? null
              : () => _voirEnGrand(context, image),
          child: ClipRRect(
            borderRadius: BorderRadius.circular(10),
            child: ConstrainedBox(
                constraints: const BoxConstraints(maxHeight: 320), child: image),
          ),
        );
      case 'VIDEO_SHARE':
        final video = message.videoPartagee;
        if (video == null) return Text(context.t.chatVideoUnavailable, style: texte.bodyMedium);
        return GestureDetector(
          onTap: () => _lireLaVideo(context, video),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            SizedBox(
              width: 140,
              height: 248,
              child: ClipRRect(
                borderRadius: BorderRadius.circular(10),
                child: Miniature(video: video),
              ),
            ),
            const SizedBox(height: 4),
            Text('@${video.author.username}',
                style: texte.bodySmall?.copyWith(fontWeight: FontWeight.w600)),
            if (video.caption?.isNotEmpty == true)
              SizedBox(
                width: 140,
                child: Text(video.caption!,
                    maxLines: 2, overflow: TextOverflow.ellipsis, style: texte.bodySmall),
              ),
          ]),
        );
      default:
        return Text(message.apercu, style: texte.bodyMedium);
    }
  }

  void _voirEnGrand(BuildContext context, Widget image) {
    Navigator.of(context).push(MaterialPageRoute(
      builder: (_) => Scaffold(
        backgroundColor: Colors.black,
        appBar: AppBar(backgroundColor: Colors.black),
        body: Center(child: InteractiveViewer(child: image)),
      ),
    ));
  }

  /// La vidéo partagée, en plein écran, avec les mêmes gestes que dans le fil.
  void _lireLaVideo(BuildContext context, FeedVideo video) {
    final provider = NotifierProvider.autoDispose<FeedController, FeedState>(
      () => FeedController.depuis(
        (_, _, _) async => const VideoPage(items: [], nextCursor: null, hasMore: false),
        deja: FeedState(videos: [video], hasMore: false),
      ),
    );
    Navigator.of(context).push(
        MaterialPageRoute(builder: (_) => VideosScreen(provider: provider)));
  }

  void _menu(BuildContext context) {
    showModalBottomSheet<void>(
      context: context,
      builder: (feuille) => SafeArea(
        child: ListTile(
          leading: const Icon(Icons.flag_outlined),
          title: Text(context.t.chatReportMessage),
          onTap: () {
            Navigator.of(feuille).pop();
            onSignaler();
          },
        ),
      ),
    );
  }
}
