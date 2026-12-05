import 'package:flutter/material.dart';

import '../application/feed_controller.dart';
import 'video_grid.dart';
import '../../../l10n/l10n.dart';

/// Les vidéos d'un mot-dièse, les plus récentes d'abord.
class HashtagScreen extends StatelessWidget {
  const HashtagScreen({super.key, required this.tag});

  /// Sans le croisillon, en minuscules : tel que le serveur le range.
  final String tag;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text('#$tag')),
      body: GrilleDeVideos(
        provider: hashtagFeedProvider(tag),
        vide: context.t.hashtagEmpty(tag),
      ),
    );
  }
}
