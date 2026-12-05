import 'package:flutter_test/flutter_test.dart';
import 'package:rakire/features/auth/domain/me.dart';
import 'package:rakire/features/moderation/data/governance_api.dart';
import 'package:rakire/features/moderation/domain/queue.dart';
import 'package:rakire/features/moderation/domain/report.dart';

Map<String, dynamic> _signalement({
  String type = 'VIDEO',
  String motif = 'SPAM',
  List<String> analyses = const [],
  Map<String, dynamic>? apercu,
}) =>
    {
      'id': 'r1',
      'targetType': type,
      'targetId': 'cible',
      'reason': motif,
      'details': 'vu dans le fil',
      'reportCount': 3,
      'createdAt': '2026-09-26T10:00:00Z',
      'autoModeration': [for (final a in analyses) {'decision': a}],
      'preview': apercu,
    };

void main() {
  group('SignalementEnFile', () {
    test('lit le signalement, son aperçu et son auteur', () {
      final s = SignalementEnFile.fromJson(_signalement(apercu: {
        'exists': true,
        'text': 'légende',
        'status': 'PUBLISHED',
        'author': {'id': 'a', 'username': 'awa', 'displayName': 'Awa'},
      }));
      expect(s.motif, MotifSignalement.spam);
      expect(s.nombre, 3);
      expect(s.apercu.auteur?.username, 'awa');
      expect(s.apercu.texte, 'légende');
      expect(s.urgent, isFalse);
    });

    test('la mise en danger d’un enfant est urgente', () {
      expect(SignalementEnFile.fromJson(_signalement(motif: 'CHILD_SAFETY')).urgent, isTrue);
    });

    test('le pré-tri retient l’avis le plus sévère, sans rien décider', () {
      expect(SignalementEnFile.fromJson(_signalement(analyses: ['ALLOW', 'REVIEW'])).preTri,
          'REVIEW');
      expect(SignalementEnFile.fromJson(_signalement(analyses: ['REVIEW', 'BLOCK'])).preTri,
          'BLOCK');
      expect(SignalementEnFile.fromJson(_signalement(analyses: ['ALLOW'])).preTri, isNull);
    });

    test('un signalement automatique se reconnaît', () {
      final json = _signalement()..['automatic'] = true;
      expect(SignalementEnFile.fromJson(json).automatique, isTrue);
      expect(SignalementEnFile.fromJson(_signalement()).automatique, isFalse);
    });

    test('un contenu disparu est dit tel', () {
      final s = SignalementEnFile.fromJson(_signalement(apercu: {'exists': false}));
      expect(s.apercu.existe, isFalse);
    });

    test('un duel ne se sanctionne pas en bloc : deux personnes, le serveur ne choisirait pas',
        () {
      expect(SignalementEnFile.fromJson(_signalement(type: 'DUEL')).visableParUneSanction,
          isFalse);
      expect(SignalementEnFile.fromJson(_signalement(type: 'COMMENT')).visableParUneSanction,
          isTrue);
    });
  });

  test('seules les sanctions visant une personne exigent une note', () {
    expect(Decision.values.where((d) => d.visePersonne).map((d) => d.code),
        ['SUSPEND_USER', 'BAN_USER']);
    // Les codes sont ceux de ModerationAction côté serveur (sans TERMINATE_LIVE : aucun
    // direct ne circule encore, R33).
    expect(Decision.values.map((d) => d.code).toSet(),
        {'NO_ACTION', 'HIDE_CONTENT', 'REMOVE_CONTENT', 'SUSPEND_USER', 'BAN_USER'});
  });

  test('l’entrée de la modération ne se montre qu’aux modérateurs', () {
    Me me(String role) => Me.fromJson({
          'user': {'id': 'u', 'username': 'u', 'displayName': 'U', 'role': role},
          'phone': '+22670000000',
        });
    expect(me('MODERATOR').estModerateur, isTrue);
    expect(me('ADMIN').estModerateur, isTrue);
    expect(me('CREATOR').estModerateur, isFalse);
    expect(me('USER').estModerateur, isFalse);
  });

  test('une alliance du catalogue se lit avec ses groupes typés', () {
    final a = AllianceDuCatalogue.fromJson({
      'id': '1',
      'groupA': {'name': 'Groupe test A', 'type': 'LOCALITE'},
      'groupB': {'name': 'Groupe test B', 'type': 'LOCALITE'},
      'active': false,
      'sources': 'Donnée de test',
    });
    expect(a.titre, 'Groupe test A – Groupe test B');
    expect(a.active, isFalse);
    expect(a.typeA, 'LOCALITE');
  });
}
