import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'app.dart';
import 'features/push/application/push_controller.dart';
import 'features/push/data/messagerie.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  // Baloo 2 et Poppins sont sous licence SIL Open Font License, qui impose que la licence
  // accompagne les polices redistribuées : elle apparaît dans l'écran des licences.
  LicenseRegistry.addLicense(() async* {
    for (final (police, fichier) in [
      ('Baloo 2', 'assets/fonts/OFL-Baloo2.txt'),
      ('Poppins', 'assets/fonts/OFL-Poppins.txt'),
      ('Noto Sans', 'assets/fonts/OFL-NotoSans.txt'),
    ]) {
      yield LicenseEntryWithLineBreaks([police], await rootBundle.loadString(fichier));
    }
  });
  // Sans configuration Firebase (--dart-define FCM_…), l'application tourne sans push.
  final push = await PushConfig.demarrer();
  runApp(ProviderScope(
    overrides: [if (push) messagerieProvider.overrideWithValue(FirebaseMessagerie())],
    child: const RakireApp(),
  ));
}
