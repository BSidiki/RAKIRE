import '../../l10n/l10n.dart';

/// L'âge d'un commentaire ou d'une notification, en mots courts :
/// « à l'instant », « 5 min », « 3 h », « 2 j », puis la date.
String ilYa(DateTime date, {DateTime? maintenant}) {
  final ecart = (maintenant ?? DateTime.now()).difference(date);
  if (ecart.inMinutes < 1) return textes.timeJustNow;
  if (ecart.inHours < 1) return textes.timeMinutes(ecart.inMinutes);
  if (ecart.inDays < 1) return textes.timeHours(ecart.inHours);
  if (ecart.inDays < 7) return textes.timeDays(ecart.inDays);
  final local = date.toLocal();
  return '${local.day.toString().padLeft(2, '0')}/'
      '${local.month.toString().padLeft(2, '0')}/${local.year}';
}

/// Le temps qui reste avant [fin], façon compte à rebours : « 03:12:45 », puis
/// « 1 j 03:12 » au-delà d'une journée — les secondes n'y apprennent plus rien. « 00:00:00 »
/// une fois l'heure passée, jamais une durée négative.
String tempsRestant(DateTime fin, {DateTime? maintenant}) {
  var reste = fin.difference(maintenant ?? DateTime.now());
  if (reste.isNegative) reste = Duration.zero;
  String deux(int n) => n.toString().padLeft(2, '0');
  final heures = deux(reste.inHours % 24);
  final minutes = deux(reste.inMinutes % 60);
  if (reste.inDays >= 1) return textes.countdownDays(reste.inDays, '$heures:$minutes');
  return '$heures:$minutes:${deux(reste.inSeconds % 60)}';
}


/// « sam. 12 oct. · 20:00 », à l'heure du téléphone. L'année n'apparaît que si elle
/// n'est pas l'année en cours.
String dateEtHeure(DateTime date, {DateTime? maintenant}) {
  final d = date.toLocal();
  final annee = d.year == (maintenant ?? DateTime.now()).year ? '' : ' ${d.year}';
  final heure = '${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}';
  final jours = textes.dateWeekdaysShort.split('|');
  final mois = textes.dateMonthsShort.split('|');
  return '${jours[d.weekday - 1]} ${d.day} ${mois[d.month - 1]}$annee · $heure';
}
