import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:rakire/app.dart';

void main() {
  testWidgets("L'application démarre sur un écran d'attente",
      (WidgetTester tester) async {
    await tester.pumpWidget(const ProviderScope(child: RakireApp()));

    // Au premier rendu, les jetons sont en cours de relecture : ni le fil ni l'écran de
    // connexion ne doivent apparaître, sous peine de faire croire à une déconnexion.
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
  });
}
