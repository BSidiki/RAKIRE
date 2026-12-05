// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Mossi (`mos`).
class AppLocalizationsMos extends AppLocalizations {
  AppLocalizationsMos([String locale = 'mos']) : super(locale);

  @override
  String get commonContinue => 'Continuer';

  @override
  String get commonRetry => 'Réessayer';

  @override
  String get commonSave => 'Enregistrer';

  @override
  String get commonConfirm => 'Confirmer';

  @override
  String get commonBack => 'Retour';

  @override
  String get appServerUnreachable => 'Impossible de joindre le serveur.';

  @override
  String get phoneTagline => 'Le divertissement d\'ici, par ceux d\'ici.';

  @override
  String get phoneLabel => 'Votre numéro de téléphone';

  @override
  String get phoneIncomplete => 'Entrez un numéro de téléphone complet.';

  @override
  String get phoneSendCode => 'Recevoir un code';

  @override
  String get phoneNotice =>
      'Vous devez avoir au moins 13 ans. Un SMS vous sera envoyé.';

  @override
  String get otpTitle => 'Votre code';

  @override
  String otpSentTo(String telephone) {
    return 'Envoyé au $telephone';
  }

  @override
  String get otpMissing => 'Entrez le code reçu par SMS.';

  @override
  String otpResendIn(int secondes) {
    return 'Renvoyer un code dans $secondes s';
  }

  @override
  String get otpResend => 'Renvoyer un code';

  @override
  String get registrationTitle => 'Créer votre compte';

  @override
  String get registrationUsername => 'Nom d\'utilisateur';

  @override
  String get registrationUsernameHint => 'ex. awa.ouedraogo';

  @override
  String get registrationDisplayName => 'Nom affiché';

  @override
  String get registrationDisplayNameHint => 'ex. Awa';

  @override
  String get registrationBirthDate => 'Date de naissance';

  @override
  String get registrationBirthDateHelp => 'Votre date de naissance';

  @override
  String get registrationChooseDate => 'Choisir une date';

  @override
  String registrationAge(int age) {
    return '$age ans';
  }

  @override
  String get registrationBirthDatePrivate =>
      'Elle reste privée : elle ne s\'affiche jamais sur votre profil.';

  @override
  String get registrationSubmit => 'Créer mon compte';

  @override
  String get registrationUsernameInvalid =>
      'Nom d\'utilisateur : 3 à 30 caractères, en minuscules, chiffres, point ou tiret bas.';

  @override
  String get registrationDisplayNameInvalid =>
      'Le nom affiché doit faire entre 1 et 60 caractères.';

  @override
  String get registrationBirthDateMissing =>
      'Indiquez votre date de naissance.';

  @override
  String registrationTooYoung(int age) {
    return 'Vous devez avoir au moins $age ans pour créer un compte.';
  }

  @override
  String get tabHome => 'Accueil';

  @override
  String get tabRakire => 'Rakiré';

  @override
  String get tabAlerts => 'Alertes';

  @override
  String tabAlertsUnread(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Alertes, $count non lues',
      one: 'Alertes, 1 non lue',
    );
    return '$_temp0';
  }

  @override
  String get tabProfile => 'Profil';

  @override
  String get tabCreate => 'Créer une vidéo';

  @override
  String get offlineInvitation =>
      'Regardez des vidéos même sans connexion : Rakiré peut en télécharger quelques-unes en Wi-Fi.';

  @override
  String get offlineInvitationAction => 'Choisir';

  @override
  String get settingsLanguage => 'Langue de l\'application';

  @override
  String get settingsLanguageHelp =>
      'Les textes pas encore traduits restent en français.';

  @override
  String get errorFallback =>
      'Une erreur est survenue. Réessayez dans un instant.';

  @override
  String get errorNetwork => 'Pas de connexion. Vérifiez votre réseau.';

  @override
  String get errorUploadFailed => 'L\'envoi a échoué. Réessayez.';

  @override
  String get errorUploadExpired =>
      'L\'envoi a pris trop de temps. Recommencez.';

  @override
  String get errorUploadCancelled => 'Préparation annulée.';

  @override
  String get errorUploadUnreachable =>
      'L\'envoi n\'a pas pu aboutir. Réessayez dans un instant.';

  @override
  String get errorCompressionFailed =>
      'Impossible de préparer cette vidéo. Essayez une séquence plus courte.';

  @override
  String get errorValidation => 'Certaines informations sont incorrectes.';

  @override
  String get errorNotFound => 'Ce contenu n\'existe plus.';

  @override
  String get errorTooManyRequests => 'Trop de tentatives. Patientez un moment.';

  @override
  String get errorInvalidCursor => 'La liste a changé. Rafraîchissez la page.';

  @override
  String get errorUserBlocked => 'Action impossible avec ce compte.';

  @override
  String get errorSelfAction =>
      'Vous ne pouvez pas faire cela sur votre propre contenu.';

  @override
  String get errorInsufficientCoins => 'Vous n\'avez pas assez de pièces.';

  @override
  String get errorInsufficientEarnings =>
      'Votre solde de gains est insuffisant.';

  @override
  String get errorSoldOut => 'Il n\'y a plus de places.';

  @override
  String get errorDuelAlreadyPending =>
      'Vous avez déjà un défi en attente auprès de cette personne.';

  @override
  String get errorDuelInvitationClosed =>
      'Cette invitation n\'est plus valable.';

  @override
  String get errorDuelVotingClosed => 'Le vote de ce duel est terminé.';

  @override
  String get errorAlreadyVoted => 'Vous avez déjà voté pour ce duel.';

  @override
  String get errorServiceUnavailable => 'Service momentanément indisponible.';

  @override
  String get errorMessagingNotAllowed =>
      'Vous ne pouvez pas envoyer de message à ce compte.';

  @override
  String get errorUploadTypeNotAllowed =>
      'Ce format de fichier n\'est pas accepté.';

  @override
  String get errorUploadTooLarge => 'Ce fichier est trop volumineux.';

  @override
  String get errorObjectNotFound =>
      'Le fichier envoyé est introuvable. Recommencez l\'envoi.';

  @override
  String get errorInvalidMedia => 'Ce fichier n\'est pas une vidéo valide.';

  @override
  String get errorTranscodingFailed => 'La vidéo n\'a pas pu être préparée.';

  @override
  String get errorTranscriptionFailed =>
      'Les sous-titres n\'ont pas pu être générés.';

  @override
  String get errorSubscriptionFailed => 'La connexion temps réel a échoué.';

  @override
  String get errorUnauthenticated => 'Veuillez vous reconnecter.';

  @override
  String get errorForbidden => 'Vous n\'avez pas accès à cette action.';

  @override
  String get errorInvalidPhone => 'Ce numéro de téléphone n\'est pas valide.';

  @override
  String get errorSmsCountryNotSupported =>
      'Les SMS ne sont pas encore disponibles dans ce pays.';

  @override
  String get errorSmsBudgetExhausted =>
      'Envoi de SMS indisponible pour le moment.';

  @override
  String get errorSmsSendFailed => 'Le SMS n\'a pas pu être envoyé. Réessayez.';

  @override
  String get errorOtpInvalid => 'Ce code est incorrect.';

  @override
  String get errorOtpExpired => 'Ce code a expiré. Demandez-en un nouveau.';

  @override
  String get errorOtpTooManyAttempts =>
      'Trop d\'essais. Demandez un nouveau code.';

  @override
  String get errorRegistrationRequired =>
      'Première connexion : complétez votre profil.';

  @override
  String get errorInvalidRegistration =>
      'Les informations du profil sont incomplètes.';

  @override
  String get errorUsernameTaken => 'Ce nom d\'utilisateur est déjà pris.';

  @override
  String get errorUnderage =>
      'Vous devez avoir au moins 13 ans pour vous inscrire.';

  @override
  String get errorAccountDisabled => 'Ce compte est suspendu.';

  @override
  String get errorInvalidRefreshToken =>
      'Votre session a expiré. Reconnectez-vous.';

  @override
  String get timeJustNow => 'à l\'instant';

  @override
  String timeMinutes(int n) {
    return '$n min';
  }

  @override
  String timeHours(int n) {
    return '$n h';
  }

  @override
  String timeDays(int n) {
    return '$n j';
  }

  @override
  String countdownDays(int jours, String reste) {
    return '$jours j $reste';
  }

  @override
  String get dateWeekdaysShort => 'lun.|mar.|mer.|jeu.|ven.|sam.|dim.';

  @override
  String get dateMonthsShort =>
      'janv.|févr.|mars|avr.|mai|juin|juil.|août|sept.|oct.|nov.|déc.';

  @override
  String get priceFree => 'Gratuit';

  @override
  String get commonRefresh => 'Actualiser';

  @override
  String get commonCancel => 'Annuler';

  @override
  String get commonDelete => 'Supprimer';

  @override
  String get commonReport => 'Signaler';

  @override
  String get commonLoading => 'Chargement…';

  @override
  String get feedEvents => 'Événements';

  @override
  String get feedSearch => 'Rechercher';

  @override
  String get feedOfflineVideos => 'Vidéos hors-ligne';

  @override
  String get feedSeeMyVideos => 'Voir mes vidéos';

  @override
  String get feedForYouEmptyTitle => 'Pas encore de vidéos d\'autres créateurs';

  @override
  String get feedForYouEmptyDetail =>
      'Ce fil sert à découvrir les autres : vos propres vidéos n\'y apparaissent pas. Elles sont en ligne, sur votre profil.';

  @override
  String get feedFollowingEmptyTitle => 'Vous ne suivez encore personne';

  @override
  String get feedFollowingEmptyDetail =>
      'Abonnez-vous à des créateurs depuis leur profil : leurs nouvelles vidéos apparaîtront ici.';

  @override
  String get feedForYou => 'Pour toi';

  @override
  String get feedFollowing => 'Abonnements';

  @override
  String feedShareMessage(String auteur, String lien) {
    return 'Regarde cette vidéo de @$auteur sur Rakiré : $lien';
  }

  @override
  String feedWatchOffline(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Regarder mes $count vidéos hors-ligne',
      one: 'Regarder ma vidéo hors-ligne',
    );
    return '$_temp0';
  }

  @override
  String hashtagEmpty(String tag) {
    return 'Aucune vidéo publique avec #$tag pour l\'instant.';
  }

  @override
  String gridVideoBy(String auteur) {
    return 'Vidéo de @$auteur';
  }

  @override
  String get gridNoMoreVideos => 'Plus aucune vidéo ici.';

  @override
  String get videoNotReady => 'Cette vidéo n\'est pas encore prête.';

  @override
  String get videoPlaybackFailed =>
      'Lecture impossible. Vérifiez votre connexion.';

  @override
  String get videoQualityAuto => 'Auto';

  @override
  String videoQualityEco(String qualite) {
    return 'Éco · $qualite';
  }

  @override
  String get videoLike => 'J\'aime';

  @override
  String get videoUnlike => 'Je n\'aime plus';

  @override
  String get videoComments => 'Commentaires';

  @override
  String get videoShareWhatsApp => 'Partager sur WhatsApp';

  @override
  String get videoChallenge => 'Défier';

  @override
  String get videoChallengeHint => 'Lancer un duel rakiré';

  @override
  String get videoMore => 'Plus';

  @override
  String get videoSendToFriend => 'Envoyer à un ami';

  @override
  String get videoReport => 'Signaler cette vidéo';

  @override
  String videoFollow(String username) {
    return 'S\'abonner à $username';
  }

  @override
  String get commentsEmpty => 'Aucun commentaire. Soyez le premier !';

  @override
  String get commentsShowReplies => 'Voir les réponses';

  @override
  String get commentsNoReplies => 'Aucune réponse';

  @override
  String get commentsReply => 'Répondre';

  @override
  String get commentsDeleteConfirm => 'Supprimer ce commentaire ?';

  @override
  String commentsReplyingTo(String username) {
    return 'Réponse à @$username';
  }

  @override
  String get commentsHint => 'Ajouter un commentaire…';

  @override
  String commentsTooLong(int max) {
    return 'Un commentaire ne peut pas dépasser $max caractères.';
  }

  @override
  String durationSeconds(int s) {
    return '$s s';
  }

  @override
  String durationMinutes(int m) {
    return '$m min';
  }

  @override
  String durationMinutesSeconds(int m, String s) {
    return '$m min $s';
  }

  @override
  String rejectionTooLong(String duree) {
    return 'Cette vidéo dépasse $duree. Raccourcissez-la, puis publiez-la de nouveau.';
  }

  @override
  String get rejectionNoVideoStream =>
      'Ce fichier ne contient pas d\'image vidéo.';

  @override
  String get rejectionUnreadable =>
      'Ce fichier vidéo est illisible. Essayez de l\'exporter de nouveau.';

  @override
  String get rejectionProcessingFailed =>
      'La préparation de la vidéo a échoué. Réessayez de la publier.';

  @override
  String get rejectionUnknown => 'Cette vidéo n\'a pas pu être publiée.';

  @override
  String publishTooLong(String duree, String max) {
    return 'Cette vidéo dure $duree, le maximum est de $max. Raccourcissez-la avant de la publier.';
  }

  @override
  String get publishTitle => 'Publier';

  @override
  String get publishOnline => 'Votre vidéo est en ligne';

  @override
  String get publishOnlineDetail => 'Elle apparaît maintenant dans les fils.';

  @override
  String get publishRejected => 'Votre vidéo n\'a pas été publiée';

  @override
  String get publishProcessing => 'Votre vidéo est en préparation';

  @override
  String get publishProcessingDetail =>
      'Cela prend quelques minutes. Vous la retrouverez sur votre profil ; si elle ne peut pas être publiée, la raison y sera indiquée.';

  @override
  String publishPickHint(String duree) {
    return 'Filmez ou choisissez une vidéo de $duree au plus.';
  }

  @override
  String get publishFilm => 'Filmer';

  @override
  String get publishGallery => 'Choisir dans la galerie';

  @override
  String publishSize(String taille, int max) {
    return '$taille Mo sur $max Mo autorisés';
  }

  @override
  String get publishChange => 'Changer';

  @override
  String publishWillCompress(int max) {
    return 'Cette vidéo dépasse $max Mo : elle sera allégée avant l\'envoi, ce qui prend un moment.';
  }

  @override
  String get publishCaption => 'Légende';

  @override
  String get publishCaptionHint => 'Dites un mot sur votre vidéo… #burkina';

  @override
  String publishMobileDataAtMost(int max) {
    return 'Vous êtes en données mobiles : l\'envoi consommera au plus $max Mo de votre forfait.';
  }

  @override
  String publishMobileData(String taille) {
    return 'Vous êtes en données mobiles : l\'envoi consommera $taille Mo de votre forfait.';
  }

  @override
  String get publishCompressing =>
      'Préparation de la vidéo… Gardez l\'application ouverte.';

  @override
  String publishSending(int pourcent) {
    return 'Envoi en cours… $pourcent %';
  }

  @override
  String get publishSaving => 'Enregistrement…';

  @override
  String get publishProcessingLeave =>
      'Votre vidéo est en préparation. Vous pouvez quitter cet écran : elle sera publiée toute seule.';

  @override
  String get publishDone => 'Terminer';

  @override
  String get profileModeration => 'Modération';

  @override
  String get profileTopCreators => 'Top créateurs';

  @override
  String get profileSettings => 'Réglages';

  @override
  String get profileNotFound =>
      'Ce compte n\'existe pas ou n\'est plus disponible.';

  @override
  String get profileUnavailable => 'Profil indisponible.';

  @override
  String get profileNoVideosMine => 'Vous n\'avez pas encore publié de vidéo.';

  @override
  String get profileNoVideos => 'Aucune vidéo à afficher.';

  @override
  String profileFollowers(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'abonnés',
      one: 'abonné',
    );
    return '$_temp0';
  }

  @override
  String profileFollowing(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'abonnements',
      one: 'abonnement',
    );
    return '$_temp0';
  }

  @override
  String get profileMessage => 'Message';

  @override
  String get profileMessagesUnavailable =>
      'Messages non disponibles avec ce compte';

  @override
  String get profileFollowed => 'Abonné';

  @override
  String get profileFollowBack => 'S\'abonner aussi';

  @override
  String get profileFollow => 'S\'abonner';

  @override
  String get profileBlock => 'Bloquer ce compte';

  @override
  String get profileUnblock => 'Débloquer';

  @override
  String get profileReport => 'Signaler ce compte';

  @override
  String get profileBlockConfirm => 'Bloquer ce compte ?';

  @override
  String get profileBlockDetail =>
      'Vous ne verrez plus ses vidéos et il ne verra plus les vôtres. Vos abonnements mutuels seront supprimés.';

  @override
  String get profileBlockAction => 'Bloquer';

  @override
  String get profileVideoRejected => 'Refusée';

  @override
  String get profileVideoProcessing => 'En préparation';

  @override
  String get profileVideoNotPublished => 'Cette vidéo n\'a pas été publiée';

  @override
  String get commonUnderstood => 'Compris';

  @override
  String get profileVideoProcessingSnack =>
      'Cette vidéo est en préparation. Elle sera lisible dans quelques minutes.';

  @override
  String get settingsChangePhoto => 'Changer la photo';

  @override
  String get settingsBio => 'Biographie';

  @override
  String get settingsCity => 'Ville';

  @override
  String get settingsChooseCity => 'Choisir une ville';

  @override
  String get settingsDataSaver => 'Mode économie de données';

  @override
  String get settingsDataSaverDetail =>
      'Les vidéos sont lues dans la qualité la plus légère, même en Wi-Fi.';

  @override
  String get settingsWhoCanMessage => 'Qui peut m\'écrire';

  @override
  String get settingsDmMutual => 'Abonnés mutuels';

  @override
  String get settingsDmFollowers => 'Mes abonnés';

  @override
  String get settingsDmNobody => 'Personne';

  @override
  String get settingsLogout => 'Se déconnecter';

  @override
  String settingsPrivacy(String telephone) {
    return 'Votre numéro de téléphone ($telephone) et votre date de naissance restent privés : ils n\'apparaissent jamais sur votre profil public.';
  }

  @override
  String get offlineDisabled => 'Désactivé';

  @override
  String get offlineUpdatedJustNow => 'mis à jour à l\'instant';

  @override
  String offlineUpdatedOn(String date) {
    return 'mis à jour le $date';
  }

  @override
  String offlineUpdatedAgo(String age) {
    return 'mis à jour il y a $age';
  }

  @override
  String get offlinePreparing => 'Préparation du lot…';

  @override
  String offlineDownloading(int faites, int total) {
    return 'Téléchargement : $faites / $total';
  }

  @override
  String offlineVideoCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count vidéos',
      one: '$count vidéo',
    );
    return '$_temp0';
  }

  @override
  String get offlineWaitingWifi => 'En attente du Wi-Fi.';

  @override
  String get offlineNothingYet => 'Aucune vidéo pour l\'instant.';

  @override
  String get offlineNothingDownloaded => 'Rien n\'est téléchargé.';

  @override
  String get offlineSettingsDetail =>
      'Téléchargées en Wi-Fi uniquement, jamais sur vos données mobiles, pour regarder sans connexion.';

  @override
  String get offlineBudget => 'Espace réservé';

  @override
  String get offlineWatch => 'Regarder';

  @override
  String get offlineUpdate => 'Mettre à jour';

  @override
  String get offlineClear => 'Vider';

  @override
  String get offlineTitle => 'Hors-ligne';

  @override
  String get offlineEmpty =>
      'Aucune vidéo préchargée. Activez « Vidéos hors-ligne » dans vos réglages : elles se téléchargent en Wi-Fi.';

  @override
  String get offlineUnplayable => 'Cette vidéo ne peut pas être lue.';

  @override
  String get duelNoEligibleVideo =>
      'Aucune de vos vidéos ne peut entrer dans un duel. Publiez d\'abord une vidéo publique : un duel se regarde et se vote en public.';

  @override
  String duelVideoNumber(int number) {
    return 'Vidéo $number';
  }

  @override
  String duelHiddenVideos(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count vidéos privées ou en préparation ne sont pas proposées.',
      one: '1 vidéo privée ou en préparation n\'est pas proposée.',
    );
    return '$_temp0';
  }

  @override
  String get duelMyChallengeVideo => 'Ma vidéo de défi';

  @override
  String duelChallengeSent(String username) {
    return 'Défi envoyé à @$username.';
  }

  @override
  String duelChallengeTitle(String username) {
    return 'Défier @$username';
  }

  @override
  String get duelAlliance => 'Alliance';

  @override
  String duelOffLimits(String topics) {
    return 'Hors jeu : $topics';
  }

  @override
  String get duelMyVideo => 'Ma vidéo';

  @override
  String get duelPickMyVideo => 'Choisir une de mes vidéos';

  @override
  String get duelVideoChosen => 'Vidéo choisie';

  @override
  String duelInvitationNotice(String username) {
    return '@$username recevra une invitation et restera libre de la refuser. Sans réponse sous 48 h, elle expire.';
  }

  @override
  String get duelSendChallenge => 'Envoyer le défi';

  @override
  String get duelComingSoon => 'Les duels arrivent bientôt';

  @override
  String get duelComingSoonDetail =>
      'Un duel rakiré se joue au nom d\'une alliance reconnue. Leur liste est en cours de validation par un comité de modérateurs locaux, qui connaissent les codes. Les duels ouvriront dès qu\'elle sera publiée.';

  @override
  String get duelMyResponseVideo => 'Ma vidéo de réponse';

  @override
  String get duelAccepted => 'Défi relevé : le vote est ouvert.';

  @override
  String get duelDeclineTitle => 'Refuser ce défi ?';

  @override
  String get duelDeclineDetail =>
      'Vous ne pourrez pas revenir sur ce refus, qui n\'a pas à être justifié.';

  @override
  String get duelDecline => 'Refuser';

  @override
  String get duelAccept => 'Relever le défi';

  @override
  String get rakireEmpty =>
      'Aucun duel en cours. Pour en lancer un, touchez « Défier » sur la vidéo d\'un créateur.';

  @override
  String get rakireReceivedChallenges => 'Défis reçus';

  @override
  String get rakireActiveDuels => 'Duels en cours';

  @override
  String get rakireNoOpenDuel => 'Aucun duel ouvert au vote pour l\'instant.';

  @override
  String duelChallengesYou(String username) {
    return '@$username vous défie';
  }

  @override
  String duelExpiresIn(String remaining) {
    return 'Expire dans $remaining · voir sa vidéo';
  }

  @override
  String duelVersus(String challenger, String opponent) {
    return '@$challenger  vs  @$opponent';
  }

  @override
  String duelVoteCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count votes',
      one: '1 vote',
      zero: 'Aucun vote',
    );
    return '$_temp0';
  }

  @override
  String duelEndsIn(String remaining) {
    return 'fin dans $remaining';
  }

  @override
  String get duelReport => 'Signaler ce duel';

  @override
  String get duelUnavailable => 'Ce duel n\'est plus disponible.';

  @override
  String duelWaitingFor(String username) {
    return 'En attente de la réponse de @$username';
  }

  @override
  String duelStopVideoOf(String username) {
    return 'Arrêter la vidéo de @$username';
  }

  @override
  String duelPlayVideoOf(String username) {
    return 'Lire la vidéo de @$username';
  }

  @override
  String get duelBadge => 'DUEL RAKIRÉ';

  @override
  String duelInvitationCountdown(String remaining) {
    return 'Invitation : $remaining';
  }

  @override
  String duelVoteEndsIn(String remaining) {
    return 'Fin du vote dans $remaining';
  }

  @override
  String get duelVoteOver => 'Vote terminé';

  @override
  String duelPercent(int percent) {
    return '$percent %';
  }

  @override
  String get duelNoVoteYet => 'Aucun vote pour l\'instant';

  @override
  String duelScoresSemantics(
    String challenger,
    int challengerPercent,
    String opponent,
    int opponentPercent,
  ) {
    return '@$challenger $challengerPercent pour cent, @$opponent $opponentPercent pour cent';
  }

  @override
  String duelWaitingForSentence(String username) {
    return 'En attente de la réponse de @$username.';
  }

  @override
  String get duelDidNotHappen => 'Ce duel n\'a pas eu lieu.';

  @override
  String get duelResultPending =>
      'Le vote est terminé ; résultat dans un instant.';

  @override
  String get duelTie => 'Égalité : pas de gagnant, c\'est aussi ça la rakiré.';

  @override
  String duelWinner(String username) {
    return '@$username l\'emporte.';
  }

  @override
  String get duelParticipantCannotVote =>
      'Vous participez à ce duel : le vote revient aux autres.';

  @override
  String duelYouVotedFor(String username) {
    return 'Vous avez voté pour @$username.';
  }

  @override
  String duelVoteFor(String username) {
    return 'Voter @$username';
  }

  @override
  String get messagingPreviewVideo => 'Vidéo partagée';

  @override
  String get messagingPreviewPhoto => 'Photo';

  @override
  String get messagingPreviewVoice => 'Message vocal';

  @override
  String get chatUnmute => 'Réactiver les alertes';

  @override
  String get chatMute => 'Mettre en sourdine';

  @override
  String chatEmpty(String username) {
    return 'Écrivez votre premier message à @$username.';
  }

  @override
  String get chatSendPhoto => 'Envoyer une photo';

  @override
  String get chatInputHint => 'Message';

  @override
  String get chatSend => 'Envoyer';

  @override
  String get chatCannotWrite => 'Vous ne pouvez plus écrire à ce compte.';

  @override
  String get chatSending => 'Envoi…';

  @override
  String get chatNotSentRetry => 'Non envoyé · Réessayer';

  @override
  String get chatVideoUnavailable => 'Vidéo indisponible';

  @override
  String get chatReportMessage => 'Signaler ce message';

  @override
  String messagingVideoSentTo(String username) {
    return 'Vidéo envoyée à @$username.';
  }

  @override
  String messagingCannotWriteTo(String username) {
    return 'Vous ne pouvez pas écrire à @$username.';
  }

  @override
  String get messagingVideoSendFailed =>
      'La vidéo n\'a pas pu être envoyée. Réessayez.';

  @override
  String get messagingSendToTitle => 'Envoyer à…';

  @override
  String get messagingSearchAccount => 'Rechercher un compte';

  @override
  String get messagingRecentConversations => 'Conversations récentes';

  @override
  String get messagingNoAccountFound => 'Aucun compte trouvé.';

  @override
  String get messagingSearchPrompt =>
      'Cherchez la personne à qui envoyer la vidéo.';

  @override
  String get inboxTitle => 'Alertes';

  @override
  String get inboxTabNotifications => 'Notifications';

  @override
  String get inboxTabMessages => 'Messages';

  @override
  String get inboxEmpty =>
      'Aucune conversation. Écrivez à quelqu\'un depuis son profil, avec le bouton « Message ».';

  @override
  String get reportTitleVideo => 'Signaler cette vidéo';

  @override
  String get reportTitleComment => 'Signaler ce commentaire';

  @override
  String get reportTitleUser => 'Signaler ce compte';

  @override
  String get reportTitleSound => 'Signaler ce son';

  @override
  String get reportTitleDuel => 'Signaler ce duel';

  @override
  String get reportTitleMessage => 'Signaler ce message';

  @override
  String get reportReasonChildSafety => 'Mise en danger d\'un enfant';

  @override
  String get reportReasonChildSafetyDetail =>
      'Un mineur exploité, mis en danger ou présenté de façon sexuelle.';

  @override
  String get reportReasonHarassment => 'Harcèlement ou moquerie';

  @override
  String get reportReasonHarassmentDetail =>
      'Taquinerie hors d\'un duel accepté, moqueries ou insultes visant quelqu\'un.';

  @override
  String get reportReasonHate => 'Haine ou discrimination';

  @override
  String get reportReasonHateDetail =>
      'Contre une ethnie, une religion, une origine… y compris sous couvert de plaisanterie.';

  @override
  String get reportReasonViolence => 'Violence ou menaces';

  @override
  String get reportReasonViolenceDetail =>
      'Violence, menaces, incitation à faire du mal.';

  @override
  String get reportReasonNudity => 'Nudité ou contenu sexuel';

  @override
  String get reportReasonNudityDetail => 'Contenu sexuel ou nudité.';

  @override
  String get reportReasonScam => 'Arnaque';

  @override
  String get reportReasonScamDetail =>
      'Faux gains, fausse vente, demande d\'argent ou de code Mobile Money.';

  @override
  String get reportReasonSpam => 'Spam';

  @override
  String get reportReasonSpamDetail =>
      'Publicité répétée, faux compte, contenu copié en masse.';

  @override
  String get reportReasonCopyright => 'Droits d\'auteur';

  @override
  String get reportReasonCopyrightDetail =>
      'Reprend la musique ou la vidéo de quelqu\'un sans son accord.';

  @override
  String get reportReasonOther => 'Autre chose';

  @override
  String get reportReasonOtherDetail => 'Précisez ce qui pose problème.';

  @override
  String get moderationDecisionNone => 'Aucune action';

  @override
  String get moderationDecisionNoneEffect => 'Le contenu reste en ligne.';

  @override
  String get moderationDecisionHide => 'Masquer';

  @override
  String get moderationDecisionHideEffect =>
      'Retiré de la vue de tous, conservé pour recours.';

  @override
  String get moderationDecisionRemove => 'Retirer';

  @override
  String get moderationDecisionRemoveEffect => 'Retiré définitivement.';

  @override
  String get moderationDecisionSuspend => 'Suspendre le compte';

  @override
  String get moderationDecisionSuspendEffect =>
      'L\'auteur ne peut plus se connecter.';

  @override
  String get moderationDecisionBan => 'Bannir le compte';

  @override
  String get moderationDecisionBanEffect =>
      'Exclusion définitive de la plateforme.';

  @override
  String get reportThanks => 'Merci pour votre signalement';

  @override
  String get reportThanksDetail =>
      'Un modérateur va examiner ce contenu. La personne concernée ne saura pas que le signalement vient de vous.';

  @override
  String get reportBlockHint =>
      'Vous pouvez aussi bloquer ce compte depuis son profil : vous ne verrez plus ses vidéos, et il ne verra plus les vôtres.';

  @override
  String get reportClose => 'Fermer';

  @override
  String get reportQuestion => 'Quel est le problème ?';

  @override
  String get reportChildSafetyWarning =>
      'Ce signalement est traité en priorité. Si un enfant est en danger immédiat, prévenez aussi les autorités sans attendre.';

  @override
  String get reportDetailsLabel => 'Précisions (facultatif)';

  @override
  String get reportDetailsHint => 'Ce qui aidera le modérateur à comprendre';

  @override
  String get reportAnonymous =>
      'La personne concernée ne saura pas qui l\'a signalée.';

  @override
  String get reportSend => 'Envoyer le signalement';

  @override
  String get moderationTitle => 'Modération';

  @override
  String get moderationTabReports => 'Signalements';

  @override
  String get moderationTabAlliances => 'Alliances';

  @override
  String get moderationQueueEmpty => 'Aucun signalement en attente.';

  @override
  String get moderationTargetVideo => 'Vidéo';

  @override
  String get moderationTargetComment => 'Commentaire';

  @override
  String get moderationTargetUser => 'Compte';

  @override
  String get moderationTargetSound => 'Son';

  @override
  String get moderationTargetMessage => 'Message privé';

  @override
  String get moderationTargetDuel => 'Duel';

  @override
  String get moderationTargetEvent => 'Événement';

  @override
  String get moderationTargetLive => 'Direct';

  @override
  String get moderationReasonUnknown => 'Autre';

  @override
  String get moderationDetectedAutomatically => 'Détecté automatiquement';

  @override
  String moderationReportCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count signalements',
      one: '$count signalement',
    );
    return '$_temp0';
  }

  @override
  String get moderationAiBlock => 'IA : à bloquer';

  @override
  String get moderationAiReview => 'IA : à revoir';

  @override
  String moderationDecisionSaved(String decision) {
    return 'Décision enregistrée : $decision.';
  }

  @override
  String moderationConfirmTitle(String decision) {
    return '$decision ?';
  }

  @override
  String get moderationReasonRequiredLabel => 'Motif (obligatoire)';

  @override
  String get moderationNoteOptionalLabel => 'Note (facultative)';

  @override
  String get moderationReasonHelp =>
      'Conservé avec votre décision, pour un éventuel recours.';

  @override
  String get moderationReportFallbackTitle => 'Signalement';

  @override
  String get moderationChildSafetyBanner =>
      'Mise en danger d\'un enfant : à traiter sans attendre. En cas de danger immédiat, prévenez aussi les autorités.';

  @override
  String get moderationRakireBanner =>
      'La rakiré se juge avec les codes locaux : une taquinerie dans un duel accepté, entre alliés reconnus, n\'est pas du harcèlement. Hors d\'un duel, ou visant un groupe non allié, elle est offensante.';

  @override
  String get moderationAutomaticBanner =>
      'Détecté automatiquement à la publication, sans signalement d\'une personne. Un avis de l\'analyseur, jamais une décision : une taquinerie rakiré ressemble souvent à du harcèlement pour une machine.';

  @override
  String moderationOldest(String quand) {
    return 'le plus ancien : $quand';
  }

  @override
  String get moderationAnalysisBlock => 'analyse : à bloquer';

  @override
  String get moderationAnalysisReview => 'analyse : à revoir';

  @override
  String get moderationReportDetails => 'Précisions du signalement';

  @override
  String moderationQuoted(String texte) {
    return '« $texte »';
  }

  @override
  String get moderationReportedContent => 'Contenu signalé';

  @override
  String get moderationDecisionHeader => 'Décision';

  @override
  String get moderationDecisionFootnote =>
      'Une décision clôt tous les signalements de ce contenu. Rien n\'est effacé : un contenu masqué ou retiré reste consultable en cas de recours.';

  @override
  String get moderationContentDeleted =>
      'Ce contenu a été supprimé depuis le signalement.';

  @override
  String get moderationOpenDuel => 'Ouvrir le duel';

  @override
  String get moderationOpenEvent => 'Ouvrir l\'événement';

  @override
  String moderationCurrentStatus(String statut) {
    return 'Statut actuel : $statut';
  }

  @override
  String get moderationPrivateMessageNotice =>
      'Message privé : seul le message signalé est montré, pas la conversation.';

  @override
  String get moderationImageUnavailable => 'Image indisponible.';

  @override
  String get allianceGroupTypeEthnic => 'Ethnie';

  @override
  String get allianceGroupTypeSurname => 'Patronyme';

  @override
  String get allianceGroupTypeLocality => 'Localité';

  @override
  String get allianceNew => 'Nouvelle alliance';

  @override
  String allianceSuggestionCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count propositions de la communauté',
      one: '$count proposition de la communauté',
    );
    return '$_temp0';
  }

  @override
  String get allianceSuggestionHint => 'À examiner : retenir ne crée rien.';

  @override
  String get allianceCatalogEmpty =>
      'Le catalogue est vide. Les duels ne peuvent pas avoir lieu tant que le comité n\'a pas saisi et validé les alliances reconnues.';

  @override
  String get allianceActive => 'Active';

  @override
  String get alliancePending => 'En attente';

  @override
  String allianceValidatedOn(String date) {
    return 'Validée le $date';
  }

  @override
  String get allianceSources => 'Sources';

  @override
  String get allianceDescription => 'Description';

  @override
  String get allianceForbiddenTopics => 'Sujets interdits';

  @override
  String get allianceNoneGiven => 'Aucun indiqué';

  @override
  String get allianceActivateTitle => 'Activer cette alliance ?';

  @override
  String get allianceActivateExplanation =>
      'Elle devient utilisable pour les duels, par tous. Vérifiez les sources et les sujets interdits.';

  @override
  String get allianceActivate => 'Activer';

  @override
  String get allianceSuspendTitle => 'Suspendre cette alliance ?';

  @override
  String get allianceSuspendExplanation =>
      'Effet immédiat : les défis en attente sont annulés, les duels en cours masqués et leur vote fermé. Les participants reçoivent un message neutre, sans motif ni nom de groupe.';

  @override
  String get allianceSuspend => 'Suspendre';

  @override
  String get allianceHistory => 'Journal';

  @override
  String get allianceHistoryCreated => 'Créée';

  @override
  String get allianceHistoryActivated => 'Activée';

  @override
  String get allianceHistorySuspended => 'Suspendue';

  @override
  String get allianceHistoryUpdated => 'Modifiée';

  @override
  String get allianceErrorGroups => 'Nommez les deux groupes.';

  @override
  String get allianceErrorSources =>
      'Indiquez les sources : sans provenance, une alliance n\'est qu\'une affirmation.';

  @override
  String get allianceGroupType => 'Type';

  @override
  String get allianceIntro =>
      'Le catalogue qualifie des groupes, jamais des personnes : personne n\'y est rattaché. L\'alliance sera créée inactive, et ne servira aux duels qu\'une fois activée par le comité.';

  @override
  String get allianceFirstGroup => 'Premier groupe';

  @override
  String get allianceSecondGroup => 'Second groupe';

  @override
  String get allianceSourcesRequired => 'Sources (obligatoire)';

  @override
  String get allianceSourcesHint =>
      'Ouvrage, enquête, autorité coutumière consultée…';

  @override
  String get allianceDescriptionOptional => 'Description (facultative)';

  @override
  String get allianceForbiddenTopicsHint =>
      'Ce que l\'alliance ne couvre pas, à lire avant de défier';

  @override
  String get allianceCreateInactive => 'Créer (inactive)';

  @override
  String get allianceSuggestions => 'Propositions';

  @override
  String get allianceNoSuggestions => 'Aucune proposition en attente.';

  @override
  String allianceSourcesValue(String sources) {
    return 'Sources : $sources';
  }

  @override
  String get allianceDismiss => 'Écarter';

  @override
  String get allianceKeep => 'Retenir';

  @override
  String get allianceSuggestionKept =>
      'Retenue. Saisissez maintenant l\'alliance, sources vérifiées.';

  @override
  String get allianceSuggestionDismissed => 'Proposition écartée.';

  @override
  String get eventTitleRequired => 'Donnez un titre à votre événement.';

  @override
  String eventTitleTooLong(int max) {
    return 'Le titre ne peut pas dépasser $max caractères.';
  }

  @override
  String get eventVenueRequired => 'Indiquez le lieu.';

  @override
  String eventVenueTooLong(int max) {
    return 'Le lieu ne peut pas dépasser $max caractères.';
  }

  @override
  String get eventCityRequired => 'Choisissez la ville.';

  @override
  String get eventStartRequired => 'Choisissez la date et l\'heure du début.';

  @override
  String get eventStartInPast => 'Le début doit être dans le futur.';

  @override
  String get eventEndBeforeStart => 'La fin ne peut pas précéder le début.';

  @override
  String get eventTicketRequired => 'Ajoutez au moins un tarif.';

  @override
  String eventTooManyTickets(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count tarifs au plus.',
      one: '$count tarif au plus.',
    );
    return '$_temp0';
  }

  @override
  String get eventTicketNameRequired =>
      'Donnez un nom à chaque tarif (Entrée, VIP…).';

  @override
  String get eventTicketPriceRequired =>
      'Indiquez le prix de chaque tarif (0 si l\'entrée est gratuite).';

  @override
  String get eventTicketQuantityRequired =>
      'Indiquez combien de places chaque tarif propose.';

  @override
  String get eventDefaultTicketName => 'Entrée';

  @override
  String get eventCreateTitle => 'Nouvel événement';

  @override
  String get eventAddCover => 'Ajouter une affiche (facultatif)';

  @override
  String get eventFieldTitle => 'Titre';

  @override
  String get eventFieldDescription => 'Description (facultatif)';

  @override
  String get eventFieldVenue => 'Lieu';

  @override
  String get eventFieldVenueHint => 'Maison du peuple, stade, maquis…';

  @override
  String get eventFieldCity => 'Ville';

  @override
  String get eventFieldStart => 'Début';

  @override
  String get eventFieldEnd => 'Fin (facultatif)';

  @override
  String get eventTickets => 'Tarifs';

  @override
  String get eventTicketsHint =>
      'Prix en francs CFA ; 0 pour une entrée gratuite.';

  @override
  String get eventAddTicket => 'Ajouter un tarif';

  @override
  String get eventDraftNotice =>
      'L\'événement est créé en brouillon : vous seul le voyez, et vous le publiez après avoir relu la fiche.';

  @override
  String get eventCreateDraft => 'Créer le brouillon';

  @override
  String get eventTicketName => 'Nom';

  @override
  String get eventTicketPrice => 'Prix';

  @override
  String get eventTicketQuantity => 'Places';

  @override
  String get eventRemoveTicket => 'Retirer ce tarif';

  @override
  String get eventPickDate => 'Choisir';

  @override
  String get eventMine => 'Mes événements';

  @override
  String get eventCreate => 'Créer';

  @override
  String get eventNoCity => 'Aucune ville disponible pour le moment.';

  @override
  String get eventNoneInCity =>
      'Aucun événement à venir dans cette ville. Organisez le premier avec « Créer ».';

  @override
  String get eventNoneMine => 'Vous n\'avez encore créé aucun événement.';

  @override
  String get eventSoldOut => 'Complet';

  @override
  String get eventFreeEntry => 'Entrée gratuite';

  @override
  String eventFromPrice(String prix) {
    return 'À partir de $prix';
  }

  @override
  String get eventStatusDraft => 'Brouillon';

  @override
  String get eventStatusPublished => 'Publié';

  @override
  String get eventStatusCancelled => 'Annulé';

  @override
  String get eventStatusEnded => 'Terminé';

  @override
  String get eventUnavailable => 'Cet événement n\'est pas disponible.';

  @override
  String get eventShareWhatsApp => 'Partager sur WhatsApp';

  @override
  String eventShareMessage(
    String titre,
    String date,
    String lieu,
    String ville,
  ) {
    return '$titre — $date, $lieu ($ville). À découvrir sur Rakiré.';
  }

  @override
  String eventEndsAt(String date) {
    return 'fin : $date';
  }

  @override
  String eventOrganizedBy(String username) {
    return 'Organisé par @$username';
  }

  @override
  String get eventTicketsHeading => 'Billets';

  @override
  String eventSeatsLeft(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count places restantes',
      one: '$count place restante',
    );
    return '$_temp0';
  }

  @override
  String get eventBuyTicket => 'Acheter un billet';

  @override
  String get eventSaleSoon =>
      'La vente en ligne ouvrira bientôt, avec le paiement Mobile Money.';

  @override
  String get eventCancelled => 'Cet événement a été annulé.';

  @override
  String get eventVideos => 'Vidéos';

  @override
  String get eventDraftVisibility =>
      'Ce brouillon n\'est visible que de vous. Relisez les tarifs : une fois publié, l\'événement est visible de tous et ne se modifie plus.';

  @override
  String get eventPublishConfirmTitle => 'Publier cet événement ?';

  @override
  String get eventPublishConfirmText =>
      'Il sera visible de tous. Les tarifs ne pourront plus changer.';

  @override
  String get eventPublish => 'Publier';

  @override
  String get eventCancelConfirmTitle => 'Annuler cet événement ?';

  @override
  String get eventCancelConfirmText =>
      'L\'annulation est définitive. Les billets déjà vendus seront remboursés.';

  @override
  String get eventCancel => 'Annuler l\'événement';

  @override
  String get searchClear => 'Effacer';

  @override
  String get searchTabAccounts => 'Comptes';

  @override
  String get searchTabSounds => 'Sons';

  @override
  String get searchTabHashtags => 'Mots-dièse';

  @override
  String get searchHashtagsElsewhere =>
      'Les mots-dièse sont dans l\'onglet voisin.';

  @override
  String get searchAccountsTooShort =>
      'Tapez au moins deux lettres d\'un nom ou d\'un @pseudo.';

  @override
  String searchNoAccounts(String requete) {
    return 'Aucun compte pour « $requete ».';
  }

  @override
  String get searchNoSounds => 'Aucun son pour l\'instant.';

  @override
  String get searchTrending => 'Tendances';

  @override
  String get searchTrendingFailed =>
      'Les tendances n\'ont pas pu être chargées.';

  @override
  String get searchSoundsTooShort => 'Tapez au moins deux lettres du titre.';

  @override
  String searchNoSoundsFor(String requete) {
    return 'Aucun son dont le titre commence par « $requete ».';
  }

  @override
  String soundUseCount(int count, String nombre) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$nombre vidéos',
      one: '$nombre vidéo',
    );
    return '$_temp0';
  }

  @override
  String searchFollowerCount(int count, String nombre) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$nombre abonnés',
      one: '$nombre abonné',
    );
    return '$_temp0';
  }

  @override
  String get searchFollowed => 'Abonné';

  @override
  String get searchHashtagPrompt => 'Tapez un mot-dièse, par exemple #ouaga.';

  @override
  String get searchHashtagInvalid =>
      'Un mot-dièse est un seul mot, de deux caractères au moins, sans espace.';

  @override
  String get searchSeeVideos => 'Voir les vidéos';

  @override
  String get soundTitle => 'Son';

  @override
  String get soundReport => 'Signaler ce son';

  @override
  String get soundUnavailable => 'Ce son n\'est plus disponible.';

  @override
  String get soundNoVideos => 'Aucune vidéo publique ne reprend encore ce son.';

  @override
  String get soundPause => 'Pause';

  @override
  String get soundListen => 'Écouter';

  @override
  String get soundListenFailed => 'Écoute impossible.';

  @override
  String rankingOrdinal(int rang) {
    String _temp0 = intl.Intl.pluralLogic(
      rang,
      locale: localeName,
      other: '${rang}e',
      one: '1er',
    );
    return '$_temp0';
  }

  @override
  String get rankingTitle => 'Top créateurs';

  @override
  String get rankingMyCity => 'Ma ville';

  @override
  String get rankingCountry => 'Pays';

  @override
  String get rankingWeek => 'Semaine';

  @override
  String get rankingMonth => 'Mois';

  @override
  String get rankingNoCity =>
      'Indiquez votre ville dans vos réglages pour voir le classement de votre ville.';

  @override
  String get rankingPickCity => 'Choisir ma ville';

  @override
  String get rankingEmpty =>
      'Pas encore de classement pour cette période. Il est recalculé chaque heure, à partir des vues, des j\'aime et des commentaires.';

  @override
  String rankingWeekOf(String jour, String mois) {
    return 'Semaine du $jour/$mois';
  }

  @override
  String rankingMonthOf(String mois, String annee) {
    return 'Mois de $mois/$annee';
  }

  @override
  String rankingYouAre(String rang) {
    return 'vous êtes $rang';
  }

  @override
  String rankingMe(String name) {
    return '$name (vous)';
  }

  @override
  String rankingPoints(String score) {
    return '$score pts';
  }

  @override
  String get notificationEmpty =>
      'Rien de nouveau. Quand quelqu\'un s\'abonne, aime ou commente vos vidéos, vous le verrez ici.';

  @override
  String fileSizeKilobytes(int taille) {
    return '$taille Ko';
  }

  @override
  String fileSizeMegabytes(int taille) {
    return '$taille Mo';
  }

  @override
  String fileSizeGigabytes(String taille) {
    return '$taille Go';
  }

  @override
  String get pushOpen => 'Voir';

  @override
  String get commonClose => 'Fermer';

  @override
  String get walletTitle => 'Portefeuille';

  @override
  String get walletCoins => 'Pièces';

  @override
  String walletCoinCount(int count, String nombre) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$nombre pièces',
      one: '$nombre pièce',
    );
    return '$_temp0';
  }

  @override
  String get walletCoinsDetail =>
      'Pour offrir des cadeaux aux créateurs. 1 pièce = 1 F CFA.';

  @override
  String get walletBuyCoins => 'Acheter des pièces';

  @override
  String get walletEarnings => 'Gains';

  @override
  String walletEarningsDetail(String minimum) {
    return 'Reçus des cadeaux de vos vidéos et de vos directs. Retirables dès $minimum.';
  }

  @override
  String get walletWithdraw => 'Retirer mes gains';

  @override
  String get walletEmptyHint =>
      'Achetez des pièces pour soutenir les créateurs que vous aimez.';

  @override
  String get walletHistory => 'Historique';

  @override
  String get walletHistoryEmpty => 'Aucun mouvement pour l’instant.';

  @override
  String walletPayoutPending(String montant, String statut) {
    return 'Retrait de $montant : $statut';
  }

  @override
  String get walletKindCoinPurchase => 'Achat de pièces';

  @override
  String get walletKindGiftSent => 'Cadeau offert';

  @override
  String get walletKindGiftReceived => 'Cadeau reçu';

  @override
  String get walletKindTicketPurchase => 'Achat de billet';

  @override
  String get walletKindTicketSale => 'Vente de billets';

  @override
  String get walletKindPayout => 'Retrait';

  @override
  String get walletKindRefund => 'Remboursement';

  @override
  String get walletKindAdjustment => 'Ajustement';

  @override
  String get walletPayoutRequested => 'demandé';

  @override
  String get walletPayoutProcessing => 'en cours de versement';

  @override
  String get walletPayoutPaid => 'versé';

  @override
  String get walletPayoutReturned => 'échoué, somme rendue';

  @override
  String get walletNoPackages =>
      'Aucun lot de pièces n’est disponible pour le moment.';

  @override
  String walletBonus(String bonus) {
    return '+$bonus offertes';
  }

  @override
  String get walletPayerPhone => 'Numéro à débiter';

  @override
  String get walletPayerPhoneHelp =>
      'Le numéro Mobile Money qui paiera, au format +226…';

  @override
  String get walletChoosePackage => 'Choisissez un lot';

  @override
  String walletPay(String montant) {
    return 'Payer $montant';
  }

  @override
  String get walletWaitingValidation =>
      'Validez le paiement sur votre téléphone';

  @override
  String get walletWaitingDetail =>
      'Vos pièces arrivent dès que l’opérateur confirme. Vous pouvez fermer cette fenêtre : l’achat continue.';

  @override
  String get walletPurchaseSuccess => 'Pièces créditées !';

  @override
  String get walletPurchaseFailed => 'Le paiement n’a pas abouti';

  @override
  String get walletPurchaseFailedDetail =>
      'Rien n’a été débité par Rakiré. Vérifiez votre solde Mobile Money, puis réessayez.';

  @override
  String walletWithdrawMinimum(String minimum) {
    return 'Le retrait minimum est de $minimum.';
  }

  @override
  String get walletPhoneInvalid =>
      'Indiquez un numéro complet, au format +226…';

  @override
  String get walletWithdrawConfirmTitle => 'Confirmer le retrait ?';

  @override
  String walletWithdrawConfirm(
    String montant,
    String operateur,
    String telephone,
  ) {
    return '$montant seront envoyés sur $operateur au $telephone. Vérifiez bien le numéro : un versement parti ne se rattrape pas.';
  }

  @override
  String get walletWithdrawSent =>
      'Retrait demandé : vous serez averti du versement.';

  @override
  String get walletWithdrawForbidden =>
      'Le retrait est réservé aux comptes majeurs, en règle.';

  @override
  String walletWithdrawAvailable(String montant) {
    return 'Disponible : $montant';
  }

  @override
  String get walletAmount => 'Montant';

  @override
  String get walletPayoutPhone => 'Numéro qui recevra l’argent';

  @override
  String get walletPayoutPhoneHelp =>
      'Un numéro Mobile Money à votre nom, au format +226…';

  @override
  String get profileWallet => 'Portefeuille';

  @override
  String giftTitle(String username) {
    return 'Offrir un cadeau à @$username';
  }

  @override
  String giftReconcileTitle(String username) {
    return 'Se réconcilier avec @$username';
  }

  @override
  String giftBalance(String solde) {
    return 'Votre solde : $solde';
  }

  @override
  String get giftTopUp => 'Recharger';

  @override
  String get giftCatalogEmpty =>
      'Aucun cadeau n\'est disponible pour le moment.';

  @override
  String get giftChoose => 'Choisissez un cadeau';

  @override
  String giftSend(String cadeau, String prix) {
    return 'Offrir $cadeau · $prix';
  }

  @override
  String get giftAction => 'Cadeau';

  @override
  String giftActionHint(String username) {
    return 'Offrir un cadeau à @$username';
  }

  @override
  String giftReconcile(String username) {
    return 'Offrir un cadeau de réconciliation à @$username';
  }

  @override
  String giftSent(String username) {
    return 'Cadeau offert à @$username !';
  }

  @override
  String get giftNameHeart => 'Cœur';

  @override
  String get giftNameBissap => 'Bissap';

  @override
  String get giftNameZoomKoom => 'Zoom-koom';

  @override
  String get giftNameRizGras => 'Riz gras';

  @override
  String get giftNameBalafon => 'Balafon';

  @override
  String get giftNameDjembe => 'Djembé';

  @override
  String get giftNameFasoDanFani => 'Faso Dan Fani';

  @override
  String get giftNameEtalon => 'Étalon d\'or';

  @override
  String get giftNameKola => 'Noix de kola';

  @override
  String get giftNameHandshake => 'Main tendue';

  @override
  String get errorAgeRestricted =>
      'Cette action est réservée aux personnes de 18 ans ou plus.';

  @override
  String get liveBadge => 'EN DIRECT';

  @override
  String liveViewers(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count spectateurs',
      one: '$count spectateur',
    );
    return '$_temp0';
  }

  @override
  String liveViewersShort(String nombre) {
    return '$nombre 👁';
  }

  @override
  String get liveChatHint => 'Écrire un message…';

  @override
  String liveGiftFrom(String username, String cadeau) {
    return '@$username a offert $cadeau';
  }

  @override
  String get liveWaitingForVideo => 'En attente de l\'image…';

  @override
  String get liveEnded => 'Ce direct est terminé.';

  @override
  String get liveEndedHost => 'Votre direct est terminé. Merci !';

  @override
  String get livesTitle => 'Directs';

  @override
  String get livesEmpty => 'Aucun direct en ce moment. Revenez plus tard !';

  @override
  String get liveGoLive => 'Passer en direct';

  @override
  String get liveTitle => 'Titre du direct';

  @override
  String get liveTitleHint => 'Ex. Musique et questions du public';

  @override
  String get liveStart => 'Démarrer le direct';

  @override
  String get liveEnd => 'Terminer';

  @override
  String get liveEndConfirm => 'Terminer le direct ?';

  @override
  String get liveSwitchCamera => 'Changer de caméra';

  @override
  String get liveReconnecting => 'Connexion perdue, reconnexion…';

  @override
  String get liveConnectionLost =>
      'La connexion n\'a pas pu être rétablie. Le direct est terminé.';

  @override
  String get liveCameraUnavailable =>
      'La caméra n\'est pas disponible. Vérifiez les autorisations de l\'application.';

  @override
  String get liveNotAllowed =>
      'Votre compte n\'est pas encore autorisé à diffuser en direct.';

  @override
  String get liveBan => 'Bannir';

  @override
  String liveBanConfirm(String username) {
    return 'Bannir @$username du chat ?';
  }

  @override
  String get liveBanDetail =>
      'Ses messages disparaissent de votre direct et il ne pourra plus écrire.';

  @override
  String get liveDataNotice =>
      'Un direct consomme environ 7 Mo par minute : préférez le Wi-Fi.';

  @override
  String get liveDataNoticeViewer =>
      'Regarder un direct consomme environ 7 Mo par minute.';

  @override
  String get reportTitleLive => 'Signaler ce direct';

  @override
  String get feedLives => 'Directs';
}
