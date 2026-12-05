import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'app_localizations_dyu.dart';
import 'app_localizations_fr.dart';
import 'app_localizations_mos.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'generated/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations)!;
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('dyu'),
    Locale('fr'),
    Locale('mos'),
  ];

  /// No description provided for @commonContinue.
  ///
  /// In fr, this message translates to:
  /// **'Continuer'**
  String get commonContinue;

  /// No description provided for @commonRetry.
  ///
  /// In fr, this message translates to:
  /// **'Réessayer'**
  String get commonRetry;

  /// No description provided for @commonSave.
  ///
  /// In fr, this message translates to:
  /// **'Enregistrer'**
  String get commonSave;

  /// No description provided for @commonConfirm.
  ///
  /// In fr, this message translates to:
  /// **'Confirmer'**
  String get commonConfirm;

  /// Bouton qui ferme une fenêtre sans rien faire
  ///
  /// In fr, this message translates to:
  /// **'Retour'**
  String get commonBack;

  /// No description provided for @appServerUnreachable.
  ///
  /// In fr, this message translates to:
  /// **'Impossible de joindre le serveur.'**
  String get appServerUnreachable;

  /// Slogan sous le logo
  ///
  /// In fr, this message translates to:
  /// **'Le divertissement d\'ici, par ceux d\'ici.'**
  String get phoneTagline;

  /// No description provided for @phoneLabel.
  ///
  /// In fr, this message translates to:
  /// **'Votre numéro de téléphone'**
  String get phoneLabel;

  /// No description provided for @phoneIncomplete.
  ///
  /// In fr, this message translates to:
  /// **'Entrez un numéro de téléphone complet.'**
  String get phoneIncomplete;

  /// No description provided for @phoneSendCode.
  ///
  /// In fr, this message translates to:
  /// **'Recevoir un code'**
  String get phoneSendCode;

  /// No description provided for @phoneNotice.
  ///
  /// In fr, this message translates to:
  /// **'Vous devez avoir au moins 13 ans. Un SMS vous sera envoyé.'**
  String get phoneNotice;

  /// No description provided for @otpTitle.
  ///
  /// In fr, this message translates to:
  /// **'Votre code'**
  String get otpTitle;

  /// No description provided for @otpSentTo.
  ///
  /// In fr, this message translates to:
  /// **'Envoyé au {telephone}'**
  String otpSentTo(String telephone);

  /// No description provided for @otpMissing.
  ///
  /// In fr, this message translates to:
  /// **'Entrez le code reçu par SMS.'**
  String get otpMissing;

  /// Compte à rebours ; « s » = secondes
  ///
  /// In fr, this message translates to:
  /// **'Renvoyer un code dans {secondes} s'**
  String otpResendIn(int secondes);

  /// No description provided for @otpResend.
  ///
  /// In fr, this message translates to:
  /// **'Renvoyer un code'**
  String get otpResend;

  /// No description provided for @registrationTitle.
  ///
  /// In fr, this message translates to:
  /// **'Créer votre compte'**
  String get registrationTitle;

  /// No description provided for @registrationUsername.
  ///
  /// In fr, this message translates to:
  /// **'Nom d\'utilisateur'**
  String get registrationUsername;

  /// Exemple ; garder les minuscules sans accent
  ///
  /// In fr, this message translates to:
  /// **'ex. awa.ouedraogo'**
  String get registrationUsernameHint;

  /// No description provided for @registrationDisplayName.
  ///
  /// In fr, this message translates to:
  /// **'Nom affiché'**
  String get registrationDisplayName;

  /// No description provided for @registrationDisplayNameHint.
  ///
  /// In fr, this message translates to:
  /// **'ex. Awa'**
  String get registrationDisplayNameHint;

  /// No description provided for @registrationBirthDate.
  ///
  /// In fr, this message translates to:
  /// **'Date de naissance'**
  String get registrationBirthDate;

  /// Titre du calendrier
  ///
  /// In fr, this message translates to:
  /// **'Votre date de naissance'**
  String get registrationBirthDateHelp;

  /// No description provided for @registrationChooseDate.
  ///
  /// In fr, this message translates to:
  /// **'Choisir une date'**
  String get registrationChooseDate;

  /// No description provided for @registrationAge.
  ///
  /// In fr, this message translates to:
  /// **'{age} ans'**
  String registrationAge(int age);

  /// No description provided for @registrationBirthDatePrivate.
  ///
  /// In fr, this message translates to:
  /// **'Elle reste privée : elle ne s\'affiche jamais sur votre profil.'**
  String get registrationBirthDatePrivate;

  /// No description provided for @registrationSubmit.
  ///
  /// In fr, this message translates to:
  /// **'Créer mon compte'**
  String get registrationSubmit;

  /// No description provided for @registrationUsernameInvalid.
  ///
  /// In fr, this message translates to:
  /// **'Nom d\'utilisateur : 3 à 30 caractères, en minuscules, chiffres, point ou tiret bas.'**
  String get registrationUsernameInvalid;

  /// No description provided for @registrationDisplayNameInvalid.
  ///
  /// In fr, this message translates to:
  /// **'Le nom affiché doit faire entre 1 et 60 caractères.'**
  String get registrationDisplayNameInvalid;

  /// No description provided for @registrationBirthDateMissing.
  ///
  /// In fr, this message translates to:
  /// **'Indiquez votre date de naissance.'**
  String get registrationBirthDateMissing;

  /// No description provided for @registrationTooYoung.
  ///
  /// In fr, this message translates to:
  /// **'Vous devez avoir au moins {age} ans pour créer un compte.'**
  String registrationTooYoung(int age);

  /// Onglet de la barre du bas
  ///
  /// In fr, this message translates to:
  /// **'Accueil'**
  String get tabHome;

  /// Onglet de la barre du bas ; nom de l'application, ne pas traduire
  ///
  /// In fr, this message translates to:
  /// **'Rakiré'**
  String get tabRakire;

  /// Onglet de la barre du bas
  ///
  /// In fr, this message translates to:
  /// **'Alertes'**
  String get tabAlerts;

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, =1{Alertes, 1 non lue} other{Alertes, {count} non lues}}'**
  String tabAlertsUnread(int count);

  /// Onglet de la barre du bas
  ///
  /// In fr, this message translates to:
  /// **'Profil'**
  String get tabProfile;

  /// Lu par le lecteur d'écran sur le bouton +
  ///
  /// In fr, this message translates to:
  /// **'Créer une vidéo'**
  String get tabCreate;

  /// No description provided for @offlineInvitation.
  ///
  /// In fr, this message translates to:
  /// **'Regardez des vidéos même sans connexion : Rakiré peut en télécharger quelques-unes en Wi-Fi.'**
  String get offlineInvitation;

  /// No description provided for @offlineInvitationAction.
  ///
  /// In fr, this message translates to:
  /// **'Choisir'**
  String get offlineInvitationAction;

  /// No description provided for @settingsLanguage.
  ///
  /// In fr, this message translates to:
  /// **'Langue de l\'application'**
  String get settingsLanguage;

  /// No description provided for @settingsLanguageHelp.
  ///
  /// In fr, this message translates to:
  /// **'Les textes pas encore traduits restent en français.'**
  String get settingsLanguageHelp;

  /// No description provided for @errorFallback.
  ///
  /// In fr, this message translates to:
  /// **'Une erreur est survenue. Réessayez dans un instant.'**
  String get errorFallback;

  /// Code serveur NETWORK
  ///
  /// In fr, this message translates to:
  /// **'Pas de connexion. Vérifiez votre réseau.'**
  String get errorNetwork;

  /// Code serveur UPLOAD_FAILED
  ///
  /// In fr, this message translates to:
  /// **'L\'envoi a échoué. Réessayez.'**
  String get errorUploadFailed;

  /// Code serveur UPLOAD_EXPIRED
  ///
  /// In fr, this message translates to:
  /// **'L\'envoi a pris trop de temps. Recommencez.'**
  String get errorUploadExpired;

  /// Code serveur UPLOAD_CANCELLED
  ///
  /// In fr, this message translates to:
  /// **'Préparation annulée.'**
  String get errorUploadCancelled;

  /// Code serveur UPLOAD_UNREACHABLE
  ///
  /// In fr, this message translates to:
  /// **'L\'envoi n\'a pas pu aboutir. Réessayez dans un instant.'**
  String get errorUploadUnreachable;

  /// Code serveur COMPRESSION_FAILED
  ///
  /// In fr, this message translates to:
  /// **'Impossible de préparer cette vidéo. Essayez une séquence plus courte.'**
  String get errorCompressionFailed;

  /// Code serveur VALIDATION
  ///
  /// In fr, this message translates to:
  /// **'Certaines informations sont incorrectes.'**
  String get errorValidation;

  /// Code serveur NOT_FOUND
  ///
  /// In fr, this message translates to:
  /// **'Ce contenu n\'existe plus.'**
  String get errorNotFound;

  /// Code serveur TOO_MANY_REQUESTS
  ///
  /// In fr, this message translates to:
  /// **'Trop de tentatives. Patientez un moment.'**
  String get errorTooManyRequests;

  /// Code serveur INVALID_CURSOR
  ///
  /// In fr, this message translates to:
  /// **'La liste a changé. Rafraîchissez la page.'**
  String get errorInvalidCursor;

  /// Code serveur USER_BLOCKED
  ///
  /// In fr, this message translates to:
  /// **'Action impossible avec ce compte.'**
  String get errorUserBlocked;

  /// Code serveur SELF_ACTION
  ///
  /// In fr, this message translates to:
  /// **'Vous ne pouvez pas faire cela sur votre propre contenu.'**
  String get errorSelfAction;

  /// Code serveur INSUFFICIENT_COINS
  ///
  /// In fr, this message translates to:
  /// **'Vous n\'avez pas assez de pièces.'**
  String get errorInsufficientCoins;

  /// Code serveur INSUFFICIENT_EARNINGS
  ///
  /// In fr, this message translates to:
  /// **'Votre solde de gains est insuffisant.'**
  String get errorInsufficientEarnings;

  /// Code serveur SOLD_OUT
  ///
  /// In fr, this message translates to:
  /// **'Il n\'y a plus de places.'**
  String get errorSoldOut;

  /// Code serveur DUEL_ALREADY_PENDING
  ///
  /// In fr, this message translates to:
  /// **'Vous avez déjà un défi en attente auprès de cette personne.'**
  String get errorDuelAlreadyPending;

  /// Code serveur DUEL_INVITATION_CLOSED
  ///
  /// In fr, this message translates to:
  /// **'Cette invitation n\'est plus valable.'**
  String get errorDuelInvitationClosed;

  /// Code serveur DUEL_VOTING_CLOSED
  ///
  /// In fr, this message translates to:
  /// **'Le vote de ce duel est terminé.'**
  String get errorDuelVotingClosed;

  /// Code serveur ALREADY_VOTED
  ///
  /// In fr, this message translates to:
  /// **'Vous avez déjà voté pour ce duel.'**
  String get errorAlreadyVoted;

  /// Code serveur SERVICE_UNAVAILABLE
  ///
  /// In fr, this message translates to:
  /// **'Service momentanément indisponible.'**
  String get errorServiceUnavailable;

  /// Code serveur MESSAGING_NOT_ALLOWED
  ///
  /// In fr, this message translates to:
  /// **'Vous ne pouvez pas envoyer de message à ce compte.'**
  String get errorMessagingNotAllowed;

  /// Code serveur UPLOAD_TYPE_NOT_ALLOWED
  ///
  /// In fr, this message translates to:
  /// **'Ce format de fichier n\'est pas accepté.'**
  String get errorUploadTypeNotAllowed;

  /// Code serveur UPLOAD_TOO_LARGE
  ///
  /// In fr, this message translates to:
  /// **'Ce fichier est trop volumineux.'**
  String get errorUploadTooLarge;

  /// Code serveur OBJECT_NOT_FOUND
  ///
  /// In fr, this message translates to:
  /// **'Le fichier envoyé est introuvable. Recommencez l\'envoi.'**
  String get errorObjectNotFound;

  /// Code serveur INVALID_MEDIA
  ///
  /// In fr, this message translates to:
  /// **'Ce fichier n\'est pas une vidéo valide.'**
  String get errorInvalidMedia;

  /// Code serveur TRANSCODING_FAILED
  ///
  /// In fr, this message translates to:
  /// **'La vidéo n\'a pas pu être préparée.'**
  String get errorTranscodingFailed;

  /// Code serveur TRANSCRIPTION_FAILED
  ///
  /// In fr, this message translates to:
  /// **'Les sous-titres n\'ont pas pu être générés.'**
  String get errorTranscriptionFailed;

  /// Code serveur SUBSCRIPTION_FAILED
  ///
  /// In fr, this message translates to:
  /// **'La connexion temps réel a échoué.'**
  String get errorSubscriptionFailed;

  /// Code serveur UNAUTHENTICATED
  ///
  /// In fr, this message translates to:
  /// **'Veuillez vous reconnecter.'**
  String get errorUnauthenticated;

  /// Code serveur FORBIDDEN
  ///
  /// In fr, this message translates to:
  /// **'Vous n\'avez pas accès à cette action.'**
  String get errorForbidden;

  /// Code serveur INVALID_PHONE
  ///
  /// In fr, this message translates to:
  /// **'Ce numéro de téléphone n\'est pas valide.'**
  String get errorInvalidPhone;

  /// Code serveur SMS_COUNTRY_NOT_SUPPORTED
  ///
  /// In fr, this message translates to:
  /// **'Les SMS ne sont pas encore disponibles dans ce pays.'**
  String get errorSmsCountryNotSupported;

  /// Code serveur SMS_BUDGET_EXHAUSTED
  ///
  /// In fr, this message translates to:
  /// **'Envoi de SMS indisponible pour le moment.'**
  String get errorSmsBudgetExhausted;

  /// Code serveur SMS_SEND_FAILED
  ///
  /// In fr, this message translates to:
  /// **'Le SMS n\'a pas pu être envoyé. Réessayez.'**
  String get errorSmsSendFailed;

  /// Code serveur OTP_INVALID
  ///
  /// In fr, this message translates to:
  /// **'Ce code est incorrect.'**
  String get errorOtpInvalid;

  /// Code serveur OTP_EXPIRED
  ///
  /// In fr, this message translates to:
  /// **'Ce code a expiré. Demandez-en un nouveau.'**
  String get errorOtpExpired;

  /// Code serveur OTP_TOO_MANY_ATTEMPTS
  ///
  /// In fr, this message translates to:
  /// **'Trop d\'essais. Demandez un nouveau code.'**
  String get errorOtpTooManyAttempts;

  /// Code serveur REGISTRATION_REQUIRED
  ///
  /// In fr, this message translates to:
  /// **'Première connexion : complétez votre profil.'**
  String get errorRegistrationRequired;

  /// Code serveur INVALID_REGISTRATION
  ///
  /// In fr, this message translates to:
  /// **'Les informations du profil sont incomplètes.'**
  String get errorInvalidRegistration;

  /// Code serveur USERNAME_TAKEN
  ///
  /// In fr, this message translates to:
  /// **'Ce nom d\'utilisateur est déjà pris.'**
  String get errorUsernameTaken;

  /// Code serveur UNDERAGE
  ///
  /// In fr, this message translates to:
  /// **'Vous devez avoir au moins 13 ans pour vous inscrire.'**
  String get errorUnderage;

  /// Code serveur ACCOUNT_DISABLED
  ///
  /// In fr, this message translates to:
  /// **'Ce compte est suspendu.'**
  String get errorAccountDisabled;

  /// Code serveur INVALID_REFRESH_TOKEN
  ///
  /// In fr, this message translates to:
  /// **'Votre session a expiré. Reconnectez-vous.'**
  String get errorInvalidRefreshToken;

  /// Âge d'un commentaire de moins d'une minute
  ///
  /// In fr, this message translates to:
  /// **'à l\'instant'**
  String get timeJustNow;

  /// Âge court, en minutes
  ///
  /// In fr, this message translates to:
  /// **'{n} min'**
  String timeMinutes(int n);

  /// Âge court, en heures
  ///
  /// In fr, this message translates to:
  /// **'{n} h'**
  String timeHours(int n);

  /// Âge court, en jours
  ///
  /// In fr, this message translates to:
  /// **'{n} j'**
  String timeDays(int n);

  /// Compte à rebours de plus d'un jour ; {reste} vaut « 03:12 »
  ///
  /// In fr, this message translates to:
  /// **'{jours} j {reste}'**
  String countdownDays(int jours, String reste);

  /// Les 7 jours abrégés, du lundi au dimanche, séparés par |
  ///
  /// In fr, this message translates to:
  /// **'lun.|mar.|mer.|jeu.|ven.|sam.|dim.'**
  String get dateWeekdaysShort;

  /// Les 12 mois abrégés, de janvier à décembre, séparés par |
  ///
  /// In fr, this message translates to:
  /// **'janv.|févr.|mars|avr.|mai|juin|juil.|août|sept.|oct.|nov.|déc.'**
  String get dateMonthsShort;

  /// Prix d'un billet à 0 F CFA
  ///
  /// In fr, this message translates to:
  /// **'Gratuit'**
  String get priceFree;

  /// No description provided for @commonRefresh.
  ///
  /// In fr, this message translates to:
  /// **'Actualiser'**
  String get commonRefresh;

  /// No description provided for @commonCancel.
  ///
  /// In fr, this message translates to:
  /// **'Annuler'**
  String get commonCancel;

  /// No description provided for @commonDelete.
  ///
  /// In fr, this message translates to:
  /// **'Supprimer'**
  String get commonDelete;

  /// No description provided for @commonReport.
  ///
  /// In fr, this message translates to:
  /// **'Signaler'**
  String get commonReport;

  /// No description provided for @commonLoading.
  ///
  /// In fr, this message translates to:
  /// **'Chargement…'**
  String get commonLoading;

  /// Bouton en haut du fil
  ///
  /// In fr, this message translates to:
  /// **'Événements'**
  String get feedEvents;

  /// Bouton en haut du fil
  ///
  /// In fr, this message translates to:
  /// **'Rechercher'**
  String get feedSearch;

  /// Bouton en haut du fil, sans connexion
  ///
  /// In fr, this message translates to:
  /// **'Vidéos hors-ligne'**
  String get feedOfflineVideos;

  /// No description provided for @feedSeeMyVideos.
  ///
  /// In fr, this message translates to:
  /// **'Voir mes vidéos'**
  String get feedSeeMyVideos;

  /// No description provided for @feedForYouEmptyTitle.
  ///
  /// In fr, this message translates to:
  /// **'Pas encore de vidéos d\'autres créateurs'**
  String get feedForYouEmptyTitle;

  /// No description provided for @feedForYouEmptyDetail.
  ///
  /// In fr, this message translates to:
  /// **'Ce fil sert à découvrir les autres : vos propres vidéos n\'y apparaissent pas. Elles sont en ligne, sur votre profil.'**
  String get feedForYouEmptyDetail;

  /// No description provided for @feedFollowingEmptyTitle.
  ///
  /// In fr, this message translates to:
  /// **'Vous ne suivez encore personne'**
  String get feedFollowingEmptyTitle;

  /// No description provided for @feedFollowingEmptyDetail.
  ///
  /// In fr, this message translates to:
  /// **'Abonnez-vous à des créateurs depuis leur profil : leurs nouvelles vidéos apparaîtront ici.'**
  String get feedFollowingEmptyDetail;

  /// Onglet du fil : vidéos recommandées
  ///
  /// In fr, this message translates to:
  /// **'Pour toi'**
  String get feedForYou;

  /// Onglet du fil : comptes suivis
  ///
  /// In fr, this message translates to:
  /// **'Abonnements'**
  String get feedFollowing;

  /// Message envoyé sur WhatsApp à un ami
  ///
  /// In fr, this message translates to:
  /// **'Regarde cette vidéo de @{auteur} sur Rakiré : {lien}'**
  String feedShareMessage(String auteur, String lien);

  /// No description provided for @feedWatchOffline.
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, =1{Regarder ma vidéo hors-ligne} other{Regarder mes {count} vidéos hors-ligne}}'**
  String feedWatchOffline(int count);

  /// No description provided for @hashtagEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucune vidéo publique avec #{tag} pour l\'instant.'**
  String hashtagEmpty(String tag);

  /// Lu par le lecteur d'écran sur une miniature
  ///
  /// In fr, this message translates to:
  /// **'Vidéo de @{auteur}'**
  String gridVideoBy(String auteur);

  /// No description provided for @gridNoMoreVideos.
  ///
  /// In fr, this message translates to:
  /// **'Plus aucune vidéo ici.'**
  String get gridNoMoreVideos;

  /// No description provided for @videoNotReady.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo n\'est pas encore prête.'**
  String get videoNotReady;

  /// No description provided for @videoPlaybackFailed.
  ///
  /// In fr, this message translates to:
  /// **'Lecture impossible. Vérifiez votre connexion.'**
  String get videoPlaybackFailed;

  /// Badge de qualité vidéo : choisie automatiquement
  ///
  /// In fr, this message translates to:
  /// **'Auto'**
  String get videoQualityAuto;

  /// Badge de qualité vidéo imposée ; {qualite} vaut « 240p »
  ///
  /// In fr, this message translates to:
  /// **'Éco · {qualite}'**
  String videoQualityEco(String qualite);

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'J\'aime'**
  String get videoLike;

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'Je n\'aime plus'**
  String get videoUnlike;

  /// No description provided for @videoComments.
  ///
  /// In fr, this message translates to:
  /// **'Commentaires'**
  String get videoComments;

  /// No description provided for @videoShareWhatsApp.
  ///
  /// In fr, this message translates to:
  /// **'Partager sur WhatsApp'**
  String get videoShareWhatsApp;

  /// Bouton sous une vidéo : lancer un duel rakiré
  ///
  /// In fr, this message translates to:
  /// **'Défier'**
  String get videoChallenge;

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'Lancer un duel rakiré'**
  String get videoChallengeHint;

  /// Bouton « ⋯ » : autres actions
  ///
  /// In fr, this message translates to:
  /// **'Plus'**
  String get videoMore;

  /// No description provided for @videoSendToFriend.
  ///
  /// In fr, this message translates to:
  /// **'Envoyer à un ami'**
  String get videoSendToFriend;

  /// No description provided for @videoReport.
  ///
  /// In fr, this message translates to:
  /// **'Signaler cette vidéo'**
  String get videoReport;

  /// No description provided for @videoFollow.
  ///
  /// In fr, this message translates to:
  /// **'S\'abonner à {username}'**
  String videoFollow(String username);

  /// No description provided for @commentsEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucun commentaire. Soyez le premier !'**
  String get commentsEmpty;

  /// No description provided for @commentsShowReplies.
  ///
  /// In fr, this message translates to:
  /// **'Voir les réponses'**
  String get commentsShowReplies;

  /// No description provided for @commentsNoReplies.
  ///
  /// In fr, this message translates to:
  /// **'Aucune réponse'**
  String get commentsNoReplies;

  /// No description provided for @commentsReply.
  ///
  /// In fr, this message translates to:
  /// **'Répondre'**
  String get commentsReply;

  /// No description provided for @commentsDeleteConfirm.
  ///
  /// In fr, this message translates to:
  /// **'Supprimer ce commentaire ?'**
  String get commentsDeleteConfirm;

  /// No description provided for @commentsReplyingTo.
  ///
  /// In fr, this message translates to:
  /// **'Réponse à @{username}'**
  String commentsReplyingTo(String username);

  /// No description provided for @commentsHint.
  ///
  /// In fr, this message translates to:
  /// **'Ajouter un commentaire…'**
  String get commentsHint;

  /// No description provided for @commentsTooLong.
  ///
  /// In fr, this message translates to:
  /// **'Un commentaire ne peut pas dépasser {max} caractères.'**
  String commentsTooLong(int max);

  /// Durée courte en secondes
  ///
  /// In fr, this message translates to:
  /// **'{s} s'**
  String durationSeconds(int s);

  /// Durée en minutes
  ///
  /// In fr, this message translates to:
  /// **'{m} min'**
  String durationMinutes(int m);

  /// Durée : « 2 min 05 »
  ///
  /// In fr, this message translates to:
  /// **'{m} min {s}'**
  String durationMinutesSeconds(int m, String s);

  /// No description provided for @rejectionTooLong.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo dépasse {duree}. Raccourcissez-la, puis publiez-la de nouveau.'**
  String rejectionTooLong(String duree);

  /// No description provided for @rejectionNoVideoStream.
  ///
  /// In fr, this message translates to:
  /// **'Ce fichier ne contient pas d\'image vidéo.'**
  String get rejectionNoVideoStream;

  /// No description provided for @rejectionUnreadable.
  ///
  /// In fr, this message translates to:
  /// **'Ce fichier vidéo est illisible. Essayez de l\'exporter de nouveau.'**
  String get rejectionUnreadable;

  /// No description provided for @rejectionProcessingFailed.
  ///
  /// In fr, this message translates to:
  /// **'La préparation de la vidéo a échoué. Réessayez de la publier.'**
  String get rejectionProcessingFailed;

  /// No description provided for @rejectionUnknown.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo n\'a pas pu être publiée.'**
  String get rejectionUnknown;

  /// No description provided for @publishTooLong.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo dure {duree}, le maximum est de {max}. Raccourcissez-la avant de la publier.'**
  String publishTooLong(String duree, String max);

  /// Titre de l'écran et bouton final
  ///
  /// In fr, this message translates to:
  /// **'Publier'**
  String get publishTitle;

  /// No description provided for @publishOnline.
  ///
  /// In fr, this message translates to:
  /// **'Votre vidéo est en ligne'**
  String get publishOnline;

  /// No description provided for @publishOnlineDetail.
  ///
  /// In fr, this message translates to:
  /// **'Elle apparaît maintenant dans les fils.'**
  String get publishOnlineDetail;

  /// No description provided for @publishRejected.
  ///
  /// In fr, this message translates to:
  /// **'Votre vidéo n\'a pas été publiée'**
  String get publishRejected;

  /// No description provided for @publishProcessing.
  ///
  /// In fr, this message translates to:
  /// **'Votre vidéo est en préparation'**
  String get publishProcessing;

  /// No description provided for @publishProcessingDetail.
  ///
  /// In fr, this message translates to:
  /// **'Cela prend quelques minutes. Vous la retrouverez sur votre profil ; si elle ne peut pas être publiée, la raison y sera indiquée.'**
  String get publishProcessingDetail;

  /// No description provided for @publishPickHint.
  ///
  /// In fr, this message translates to:
  /// **'Filmez ou choisissez une vidéo de {duree} au plus.'**
  String publishPickHint(String duree);

  /// No description provided for @publishFilm.
  ///
  /// In fr, this message translates to:
  /// **'Filmer'**
  String get publishFilm;

  /// No description provided for @publishGallery.
  ///
  /// In fr, this message translates to:
  /// **'Choisir dans la galerie'**
  String get publishGallery;

  /// Taille du fichier choisi
  ///
  /// In fr, this message translates to:
  /// **'{taille} Mo sur {max} Mo autorisés'**
  String publishSize(String taille, int max);

  /// Choisir une autre vidéo
  ///
  /// In fr, this message translates to:
  /// **'Changer'**
  String get publishChange;

  /// No description provided for @publishWillCompress.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo dépasse {max} Mo : elle sera allégée avant l\'envoi, ce qui prend un moment.'**
  String publishWillCompress(int max);

  /// No description provided for @publishCaption.
  ///
  /// In fr, this message translates to:
  /// **'Légende'**
  String get publishCaption;

  /// No description provided for @publishCaptionHint.
  ///
  /// In fr, this message translates to:
  /// **'Dites un mot sur votre vidéo… #burkina'**
  String get publishCaptionHint;

  /// No description provided for @publishMobileDataAtMost.
  ///
  /// In fr, this message translates to:
  /// **'Vous êtes en données mobiles : l\'envoi consommera au plus {max} Mo de votre forfait.'**
  String publishMobileDataAtMost(int max);

  /// No description provided for @publishMobileData.
  ///
  /// In fr, this message translates to:
  /// **'Vous êtes en données mobiles : l\'envoi consommera {taille} Mo de votre forfait.'**
  String publishMobileData(String taille);

  /// No description provided for @publishCompressing.
  ///
  /// In fr, this message translates to:
  /// **'Préparation de la vidéo… Gardez l\'application ouverte.'**
  String get publishCompressing;

  /// No description provided for @publishSending.
  ///
  /// In fr, this message translates to:
  /// **'Envoi en cours… {pourcent} %'**
  String publishSending(int pourcent);

  /// No description provided for @publishSaving.
  ///
  /// In fr, this message translates to:
  /// **'Enregistrement…'**
  String get publishSaving;

  /// No description provided for @publishProcessingLeave.
  ///
  /// In fr, this message translates to:
  /// **'Votre vidéo est en préparation. Vous pouvez quitter cet écran : elle sera publiée toute seule.'**
  String get publishProcessingLeave;

  /// No description provided for @publishDone.
  ///
  /// In fr, this message translates to:
  /// **'Terminer'**
  String get publishDone;

  /// No description provided for @profileModeration.
  ///
  /// In fr, this message translates to:
  /// **'Modération'**
  String get profileModeration;

  /// No description provided for @profileTopCreators.
  ///
  /// In fr, this message translates to:
  /// **'Top créateurs'**
  String get profileTopCreators;

  /// No description provided for @profileSettings.
  ///
  /// In fr, this message translates to:
  /// **'Réglages'**
  String get profileSettings;

  /// No description provided for @profileNotFound.
  ///
  /// In fr, this message translates to:
  /// **'Ce compte n\'existe pas ou n\'est plus disponible.'**
  String get profileNotFound;

  /// No description provided for @profileUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'Profil indisponible.'**
  String get profileUnavailable;

  /// No description provided for @profileNoVideosMine.
  ///
  /// In fr, this message translates to:
  /// **'Vous n\'avez pas encore publié de vidéo.'**
  String get profileNoVideosMine;

  /// No description provided for @profileNoVideos.
  ///
  /// In fr, this message translates to:
  /// **'Aucune vidéo à afficher.'**
  String get profileNoVideos;

  /// Sous le nombre d'abonnés
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{abonné} other{abonnés}}'**
  String profileFollowers(int count);

  /// Sous le nombre de comptes suivis
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{abonnement} other{abonnements}}'**
  String profileFollowing(int count);

  /// Bouton : écrire à ce compte
  ///
  /// In fr, this message translates to:
  /// **'Message'**
  String get profileMessage;

  /// No description provided for @profileMessagesUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'Messages non disponibles avec ce compte'**
  String get profileMessagesUnavailable;

  /// Bouton : on suit déjà ce compte
  ///
  /// In fr, this message translates to:
  /// **'Abonné'**
  String get profileFollowed;

  /// Ce compte nous suit déjà
  ///
  /// In fr, this message translates to:
  /// **'S\'abonner aussi'**
  String get profileFollowBack;

  /// No description provided for @profileFollow.
  ///
  /// In fr, this message translates to:
  /// **'S\'abonner'**
  String get profileFollow;

  /// No description provided for @profileBlock.
  ///
  /// In fr, this message translates to:
  /// **'Bloquer ce compte'**
  String get profileBlock;

  /// No description provided for @profileUnblock.
  ///
  /// In fr, this message translates to:
  /// **'Débloquer'**
  String get profileUnblock;

  /// No description provided for @profileReport.
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce compte'**
  String get profileReport;

  /// No description provided for @profileBlockConfirm.
  ///
  /// In fr, this message translates to:
  /// **'Bloquer ce compte ?'**
  String get profileBlockConfirm;

  /// No description provided for @profileBlockDetail.
  ///
  /// In fr, this message translates to:
  /// **'Vous ne verrez plus ses vidéos et il ne verra plus les vôtres. Vos abonnements mutuels seront supprimés.'**
  String get profileBlockDetail;

  /// No description provided for @profileBlockAction.
  ///
  /// In fr, this message translates to:
  /// **'Bloquer'**
  String get profileBlockAction;

  /// Étiquette sur une miniature
  ///
  /// In fr, this message translates to:
  /// **'Refusée'**
  String get profileVideoRejected;

  /// Étiquette sur une miniature
  ///
  /// In fr, this message translates to:
  /// **'En préparation'**
  String get profileVideoProcessing;

  /// No description provided for @profileVideoNotPublished.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo n\'a pas été publiée'**
  String get profileVideoNotPublished;

  /// No description provided for @commonUnderstood.
  ///
  /// In fr, this message translates to:
  /// **'Compris'**
  String get commonUnderstood;

  /// No description provided for @profileVideoProcessingSnack.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo est en préparation. Elle sera lisible dans quelques minutes.'**
  String get profileVideoProcessingSnack;

  /// No description provided for @settingsChangePhoto.
  ///
  /// In fr, this message translates to:
  /// **'Changer la photo'**
  String get settingsChangePhoto;

  /// No description provided for @settingsBio.
  ///
  /// In fr, this message translates to:
  /// **'Biographie'**
  String get settingsBio;

  /// No description provided for @settingsCity.
  ///
  /// In fr, this message translates to:
  /// **'Ville'**
  String get settingsCity;

  /// No description provided for @settingsChooseCity.
  ///
  /// In fr, this message translates to:
  /// **'Choisir une ville'**
  String get settingsChooseCity;

  /// No description provided for @settingsDataSaver.
  ///
  /// In fr, this message translates to:
  /// **'Mode économie de données'**
  String get settingsDataSaver;

  /// No description provided for @settingsDataSaverDetail.
  ///
  /// In fr, this message translates to:
  /// **'Les vidéos sont lues dans la qualité la plus légère, même en Wi-Fi.'**
  String get settingsDataSaverDetail;

  /// No description provided for @settingsWhoCanMessage.
  ///
  /// In fr, this message translates to:
  /// **'Qui peut m\'écrire'**
  String get settingsWhoCanMessage;

  /// No description provided for @settingsDmMutual.
  ///
  /// In fr, this message translates to:
  /// **'Abonnés mutuels'**
  String get settingsDmMutual;

  /// No description provided for @settingsDmFollowers.
  ///
  /// In fr, this message translates to:
  /// **'Mes abonnés'**
  String get settingsDmFollowers;

  /// No description provided for @settingsDmNobody.
  ///
  /// In fr, this message translates to:
  /// **'Personne'**
  String get settingsDmNobody;

  /// No description provided for @settingsLogout.
  ///
  /// In fr, this message translates to:
  /// **'Se déconnecter'**
  String get settingsLogout;

  /// No description provided for @settingsPrivacy.
  ///
  /// In fr, this message translates to:
  /// **'Votre numéro de téléphone ({telephone}) et votre date de naissance restent privés : ils n\'apparaissent jamais sur votre profil public.'**
  String settingsPrivacy(String telephone);

  /// Espace réservé aux vidéos hors-ligne : aucun
  ///
  /// In fr, this message translates to:
  /// **'Désactivé'**
  String get offlineDisabled;

  /// No description provided for @offlineUpdatedJustNow.
  ///
  /// In fr, this message translates to:
  /// **'mis à jour à l\'instant'**
  String get offlineUpdatedJustNow;

  /// No description provided for @offlineUpdatedOn.
  ///
  /// In fr, this message translates to:
  /// **'mis à jour le {date}'**
  String offlineUpdatedOn(String date);

  /// {age} vaut « 3 h », « 2 j »
  ///
  /// In fr, this message translates to:
  /// **'mis à jour il y a {age}'**
  String offlineUpdatedAgo(String age);

  /// No description provided for @offlinePreparing.
  ///
  /// In fr, this message translates to:
  /// **'Préparation du lot…'**
  String get offlinePreparing;

  /// No description provided for @offlineDownloading.
  ///
  /// In fr, this message translates to:
  /// **'Téléchargement : {faites} / {total}'**
  String offlineDownloading(int faites, int total);

  /// No description provided for @offlineVideoCount.
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{count} vidéo} other{{count} vidéos}}'**
  String offlineVideoCount(int count);

  /// No description provided for @offlineWaitingWifi.
  ///
  /// In fr, this message translates to:
  /// **'En attente du Wi-Fi.'**
  String get offlineWaitingWifi;

  /// No description provided for @offlineNothingYet.
  ///
  /// In fr, this message translates to:
  /// **'Aucune vidéo pour l\'instant.'**
  String get offlineNothingYet;

  /// No description provided for @offlineNothingDownloaded.
  ///
  /// In fr, this message translates to:
  /// **'Rien n\'est téléchargé.'**
  String get offlineNothingDownloaded;

  /// No description provided for @offlineSettingsDetail.
  ///
  /// In fr, this message translates to:
  /// **'Téléchargées en Wi-Fi uniquement, jamais sur vos données mobiles, pour regarder sans connexion.'**
  String get offlineSettingsDetail;

  /// No description provided for @offlineBudget.
  ///
  /// In fr, this message translates to:
  /// **'Espace réservé'**
  String get offlineBudget;

  /// No description provided for @offlineWatch.
  ///
  /// In fr, this message translates to:
  /// **'Regarder'**
  String get offlineWatch;

  /// No description provided for @offlineUpdate.
  ///
  /// In fr, this message translates to:
  /// **'Mettre à jour'**
  String get offlineUpdate;

  /// No description provided for @offlineClear.
  ///
  /// In fr, this message translates to:
  /// **'Vider'**
  String get offlineClear;

  /// No description provided for @offlineTitle.
  ///
  /// In fr, this message translates to:
  /// **'Hors-ligne'**
  String get offlineTitle;

  /// No description provided for @offlineEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucune vidéo préchargée. Activez « Vidéos hors-ligne » dans vos réglages : elles se téléchargent en Wi-Fi.'**
  String get offlineEmpty;

  /// No description provided for @offlineUnplayable.
  ///
  /// In fr, this message translates to:
  /// **'Cette vidéo ne peut pas être lue.'**
  String get offlineUnplayable;

  /// No description provided for @duelNoEligibleVideo.
  ///
  /// In fr, this message translates to:
  /// **'Aucune de vos vidéos ne peut entrer dans un duel. Publiez d\'abord une vidéo publique : un duel se regarde et se vote en public.'**
  String get duelNoEligibleVideo;

  /// Lu par le lecteur d'écran pour une vidéo sans légende, dans le choix de la vidéo d'un duel
  ///
  /// In fr, this message translates to:
  /// **'Vidéo {number}'**
  String duelVideoNumber(int number);

  /// Vidéos écartées du choix d'une vidéo de duel (privées ou pas encore publiées)
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, =1{1 vidéo privée ou en préparation n\'est pas proposée.} other{{count} vidéos privées ou en préparation ne sont pas proposées.}}'**
  String duelHiddenVideos(int count);

  /// Titre du choix de la vidéo envoyée avec un défi
  ///
  /// In fr, this message translates to:
  /// **'Ma vidéo de défi'**
  String get duelMyChallengeVideo;

  /// No description provided for @duelChallengeSent.
  ///
  /// In fr, this message translates to:
  /// **'Défi envoyé à @{username}.'**
  String duelChallengeSent(String username);

  /// Titre de la feuille de défi
  ///
  /// In fr, this message translates to:
  /// **'Défier @{username}'**
  String duelChallengeTitle(String username);

  /// Intitulé de section : choix de l'alliance du duel
  ///
  /// In fr, this message translates to:
  /// **'Alliance'**
  String get duelAlliance;

  /// Sujets interdits par l'alliance, à lire avant de défier
  ///
  /// In fr, this message translates to:
  /// **'Hors jeu : {topics}'**
  String duelOffLimits(String topics);

  /// Intitulé de section : choix de sa vidéo
  ///
  /// In fr, this message translates to:
  /// **'Ma vidéo'**
  String get duelMyVideo;

  /// Bouton
  ///
  /// In fr, this message translates to:
  /// **'Choisir une de mes vidéos'**
  String get duelPickMyVideo;

  /// Bouton, une fois une vidéo sans légende choisie
  ///
  /// In fr, this message translates to:
  /// **'Vidéo choisie'**
  String get duelVideoChosen;

  /// No description provided for @duelInvitationNotice.
  ///
  /// In fr, this message translates to:
  /// **'@{username} recevra une invitation et restera libre de la refuser. Sans réponse sous 48 h, elle expire.'**
  String duelInvitationNotice(String username);

  /// Bouton
  ///
  /// In fr, this message translates to:
  /// **'Envoyer le défi'**
  String get duelSendChallenge;

  /// Titre affiché tant qu'aucune alliance n'est validée
  ///
  /// In fr, this message translates to:
  /// **'Les duels arrivent bientôt'**
  String get duelComingSoon;

  /// No description provided for @duelComingSoonDetail.
  ///
  /// In fr, this message translates to:
  /// **'Un duel rakiré se joue au nom d\'une alliance reconnue. Leur liste est en cours de validation par un comité de modérateurs locaux, qui connaissent les codes. Les duels ouvriront dès qu\'elle sera publiée.'**
  String get duelComingSoonDetail;

  /// Titre du choix de la vidéo qui relève un défi
  ///
  /// In fr, this message translates to:
  /// **'Ma vidéo de réponse'**
  String get duelMyResponseVideo;

  /// No description provided for @duelAccepted.
  ///
  /// In fr, this message translates to:
  /// **'Défi relevé : le vote est ouvert.'**
  String get duelAccepted;

  /// Titre de la boîte de confirmation
  ///
  /// In fr, this message translates to:
  /// **'Refuser ce défi ?'**
  String get duelDeclineTitle;

  /// No description provided for @duelDeclineDetail.
  ///
  /// In fr, this message translates to:
  /// **'Vous ne pourrez pas revenir sur ce refus, qui n\'a pas à être justifié.'**
  String get duelDeclineDetail;

  /// Bouton : refuser un défi
  ///
  /// In fr, this message translates to:
  /// **'Refuser'**
  String get duelDecline;

  /// Bouton : accepter un défi en y répondant par une vidéo
  ///
  /// In fr, this message translates to:
  /// **'Relever le défi'**
  String get duelAccept;

  /// No description provided for @rakireEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucun duel en cours. Pour en lancer un, touchez « Défier » sur la vidéo d\'un créateur.'**
  String get rakireEmpty;

  /// Titre de section de l'onglet Rakiré
  ///
  /// In fr, this message translates to:
  /// **'Défis reçus'**
  String get rakireReceivedChallenges;

  /// Titre de section de l'onglet Rakiré
  ///
  /// In fr, this message translates to:
  /// **'Duels en cours'**
  String get rakireActiveDuels;

  /// No description provided for @rakireNoOpenDuel.
  ///
  /// In fr, this message translates to:
  /// **'Aucun duel ouvert au vote pour l\'instant.'**
  String get rakireNoOpenDuel;

  /// Carte d'une invitation reçue
  ///
  /// In fr, this message translates to:
  /// **'@{username} vous défie'**
  String duelChallengesYou(String username);

  /// Invitation : {remaining} est un compte à rebours déjà mis en forme (ex. « 03:12:45 »)
  ///
  /// In fr, this message translates to:
  /// **'Expire dans {remaining} · voir sa vidéo'**
  String duelExpiresIn(String remaining);

  /// Les deux participants d'un duel
  ///
  /// In fr, this message translates to:
  /// **'@{challenger}  vs  @{opponent}'**
  String duelVersus(String challenger, String opponent);

  /// Nombre de votes d'un duel
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, =0{Aucun vote} =1{1 vote} other{{count} votes}}'**
  String duelVoteCount(int count);

  /// Fin du vote, après le nombre de votes ; {remaining} est un compte à rebours déjà mis en forme
  ///
  /// In fr, this message translates to:
  /// **'fin dans {remaining}'**
  String duelEndsIn(String remaining);

  /// Infobulle du bouton de signalement
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce duel'**
  String get duelReport;

  /// No description provided for @duelUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'Ce duel n\'est plus disponible.'**
  String get duelUnavailable;

  /// Dans la moitié vide de l'écran d'un duel, tant que l'adversaire n'a pas répondu
  ///
  /// In fr, this message translates to:
  /// **'En attente de la réponse de @{username}'**
  String duelWaitingFor(String username);

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'Arrêter la vidéo de @{username}'**
  String duelStopVideoOf(String username);

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'Lire la vidéo de @{username}'**
  String duelPlayVideoOf(String username);

  /// Bandeau en capitales au-dessus du titre d'un duel ; « Rakiré » est un nom propre
  ///
  /// In fr, this message translates to:
  /// **'DUEL RAKIRÉ'**
  String get duelBadge;

  /// Temps restant pour répondre ; {remaining} est un compte à rebours déjà mis en forme
  ///
  /// In fr, this message translates to:
  /// **'Invitation : {remaining}'**
  String duelInvitationCountdown(String remaining);

  /// {remaining} est un compte à rebours déjà mis en forme (ex. « 03:12:45 »)
  ///
  /// In fr, this message translates to:
  /// **'Fin du vote dans {remaining}'**
  String duelVoteEndsIn(String remaining);

  /// No description provided for @duelVoteOver.
  ///
  /// In fr, this message translates to:
  /// **'Vote terminé'**
  String get duelVoteOver;

  /// Score d'un participant, en pour cent
  ///
  /// In fr, this message translates to:
  /// **'{percent} %'**
  String duelPercent(int percent);

  /// Lu par le lecteur d'écran sur la barre des scores
  ///
  /// In fr, this message translates to:
  /// **'Aucun vote pour l\'instant'**
  String get duelNoVoteYet;

  /// Lu par le lecteur d'écran sur la barre des scores
  ///
  /// In fr, this message translates to:
  /// **'@{challenger} {challengerPercent} pour cent, @{opponent} {opponentPercent} pour cent'**
  String duelScoresSemantics(
    String challenger,
    int challengerPercent,
    String opponent,
    int opponentPercent,
  );

  /// Sous le duel, tant que l'adversaire n'a pas répondu
  ///
  /// In fr, this message translates to:
  /// **'En attente de la réponse de @{username}.'**
  String duelWaitingForSentence(String username);

  /// Neutre à dessein : ni motif, ni nom de groupe
  ///
  /// In fr, this message translates to:
  /// **'Ce duel n\'a pas eu lieu.'**
  String get duelDidNotHappen;

  /// No description provided for @duelResultPending.
  ///
  /// In fr, this message translates to:
  /// **'Le vote est terminé ; résultat dans un instant.'**
  String get duelResultPending;

  /// No description provided for @duelTie.
  ///
  /// In fr, this message translates to:
  /// **'Égalité : pas de gagnant, c\'est aussi ça la rakiré.'**
  String get duelTie;

  /// No description provided for @duelWinner.
  ///
  /// In fr, this message translates to:
  /// **'@{username} l\'emporte.'**
  String duelWinner(String username);

  /// No description provided for @duelParticipantCannotVote.
  ///
  /// In fr, this message translates to:
  /// **'Vous participez à ce duel : le vote revient aux autres.'**
  String get duelParticipantCannotVote;

  /// No description provided for @duelYouVotedFor.
  ///
  /// In fr, this message translates to:
  /// **'Vous avez voté pour @{username}.'**
  String duelYouVotedFor(String username);

  /// Bouton de vote
  ///
  /// In fr, this message translates to:
  /// **'Voter @{username}'**
  String duelVoteFor(String username);

  /// Aperçu d'un message dans la liste des conversations
  ///
  /// In fr, this message translates to:
  /// **'Vidéo partagée'**
  String get messagingPreviewVideo;

  /// Aperçu d'un message dans la liste des conversations
  ///
  /// In fr, this message translates to:
  /// **'Photo'**
  String get messagingPreviewPhoto;

  /// Aperçu d'un message dans la liste des conversations
  ///
  /// In fr, this message translates to:
  /// **'Message vocal'**
  String get messagingPreviewVoice;

  /// Menu de la conversation
  ///
  /// In fr, this message translates to:
  /// **'Réactiver les alertes'**
  String get chatUnmute;

  /// Menu de la conversation
  ///
  /// In fr, this message translates to:
  /// **'Mettre en sourdine'**
  String get chatMute;

  /// No description provided for @chatEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Écrivez votre premier message à @{username}.'**
  String chatEmpty(String username);

  /// Infobulle du bouton photo
  ///
  /// In fr, this message translates to:
  /// **'Envoyer une photo'**
  String get chatSendPhoto;

  /// Indication dans le champ de saisie
  ///
  /// In fr, this message translates to:
  /// **'Message'**
  String get chatInputHint;

  /// Bouton ou infobulle : envoyer un message ou une vidéo
  ///
  /// In fr, this message translates to:
  /// **'Envoyer'**
  String get chatSend;

  /// Neutre à dessein : ne dit pas pourquoi
  ///
  /// In fr, this message translates to:
  /// **'Vous ne pouvez plus écrire à ce compte.'**
  String get chatCannotWrite;

  /// À la place de l'heure, sous un message en cours d'envoi
  ///
  /// In fr, this message translates to:
  /// **'Envoi…'**
  String get chatSending;

  /// Bouton sous un message dont l'envoi a échoué
  ///
  /// In fr, this message translates to:
  /// **'Non envoyé · Réessayer'**
  String get chatNotSentRetry;

  /// No description provided for @chatVideoUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'Vidéo indisponible'**
  String get chatVideoUnavailable;

  /// No description provided for @chatReportMessage.
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce message'**
  String get chatReportMessage;

  /// No description provided for @messagingVideoSentTo.
  ///
  /// In fr, this message translates to:
  /// **'Vidéo envoyée à @{username}.'**
  String messagingVideoSentTo(String username);

  /// Neutre à dessein : ne dit pas pourquoi
  ///
  /// In fr, this message translates to:
  /// **'Vous ne pouvez pas écrire à @{username}.'**
  String messagingCannotWriteTo(String username);

  /// No description provided for @messagingVideoSendFailed.
  ///
  /// In fr, this message translates to:
  /// **'La vidéo n\'a pas pu être envoyée. Réessayez.'**
  String get messagingVideoSendFailed;

  /// Titre de la feuille d'envoi d'une vidéo à un ami
  ///
  /// In fr, this message translates to:
  /// **'Envoyer à…'**
  String get messagingSendToTitle;

  /// Indication dans le champ de recherche
  ///
  /// In fr, this message translates to:
  /// **'Rechercher un compte'**
  String get messagingSearchAccount;

  /// Titre de section
  ///
  /// In fr, this message translates to:
  /// **'Conversations récentes'**
  String get messagingRecentConversations;

  /// No description provided for @messagingNoAccountFound.
  ///
  /// In fr, this message translates to:
  /// **'Aucun compte trouvé.'**
  String get messagingNoAccountFound;

  /// No description provided for @messagingSearchPrompt.
  ///
  /// In fr, this message translates to:
  /// **'Cherchez la personne à qui envoyer la vidéo.'**
  String get messagingSearchPrompt;

  /// Titre de l'onglet : notifications et messages
  ///
  /// In fr, this message translates to:
  /// **'Alertes'**
  String get inboxTitle;

  /// Volet de la boîte de réception
  ///
  /// In fr, this message translates to:
  /// **'Notifications'**
  String get inboxTabNotifications;

  /// Volet de la boîte de réception
  ///
  /// In fr, this message translates to:
  /// **'Messages'**
  String get inboxTabMessages;

  /// No description provided for @inboxEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucune conversation. Écrivez à quelqu\'un depuis son profil, avec le bouton « Message ».'**
  String get inboxEmpty;

  /// Titre de la feuille de signalement
  ///
  /// In fr, this message translates to:
  /// **'Signaler cette vidéo'**
  String get reportTitleVideo;

  /// Titre de la feuille de signalement
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce commentaire'**
  String get reportTitleComment;

  /// Titre de la feuille de signalement
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce compte'**
  String get reportTitleUser;

  /// Titre de la feuille de signalement
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce son'**
  String get reportTitleSound;

  /// Titre de la feuille de signalement (duel rakiré)
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce duel'**
  String get reportTitleDuel;

  /// Titre de la feuille de signalement (message privé)
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce message'**
  String get reportTitleMessage;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Mise en danger d\'un enfant'**
  String get reportReasonChildSafety;

  /// No description provided for @reportReasonChildSafetyDetail.
  ///
  /// In fr, this message translates to:
  /// **'Un mineur exploité, mis en danger ou présenté de façon sexuelle.'**
  String get reportReasonChildSafetyDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Harcèlement ou moquerie'**
  String get reportReasonHarassment;

  /// « Duel » : duel de rakiré (parenté à plaisanterie) accepté par les deux parties
  ///
  /// In fr, this message translates to:
  /// **'Taquinerie hors d\'un duel accepté, moqueries ou insultes visant quelqu\'un.'**
  String get reportReasonHarassmentDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Haine ou discrimination'**
  String get reportReasonHate;

  /// No description provided for @reportReasonHateDetail.
  ///
  /// In fr, this message translates to:
  /// **'Contre une ethnie, une religion, une origine… y compris sous couvert de plaisanterie.'**
  String get reportReasonHateDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Violence ou menaces'**
  String get reportReasonViolence;

  /// No description provided for @reportReasonViolenceDetail.
  ///
  /// In fr, this message translates to:
  /// **'Violence, menaces, incitation à faire du mal.'**
  String get reportReasonViolenceDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Nudité ou contenu sexuel'**
  String get reportReasonNudity;

  /// No description provided for @reportReasonNudityDetail.
  ///
  /// In fr, this message translates to:
  /// **'Contenu sexuel ou nudité.'**
  String get reportReasonNudityDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Arnaque'**
  String get reportReasonScam;

  /// No description provided for @reportReasonScamDetail.
  ///
  /// In fr, this message translates to:
  /// **'Faux gains, fausse vente, demande d\'argent ou de code Mobile Money.'**
  String get reportReasonScamDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Spam'**
  String get reportReasonSpam;

  /// No description provided for @reportReasonSpamDetail.
  ///
  /// In fr, this message translates to:
  /// **'Publicité répétée, faux compte, contenu copié en masse.'**
  String get reportReasonSpamDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Droits d\'auteur'**
  String get reportReasonCopyright;

  /// No description provided for @reportReasonCopyrightDetail.
  ///
  /// In fr, this message translates to:
  /// **'Reprend la musique ou la vidéo de quelqu\'un sans son accord.'**
  String get reportReasonCopyrightDetail;

  /// Motif de signalement
  ///
  /// In fr, this message translates to:
  /// **'Autre chose'**
  String get reportReasonOther;

  /// No description provided for @reportReasonOtherDetail.
  ///
  /// In fr, this message translates to:
  /// **'Précisez ce qui pose problème.'**
  String get reportReasonOtherDetail;

  /// Décision de modération (bouton)
  ///
  /// In fr, this message translates to:
  /// **'Aucune action'**
  String get moderationDecisionNone;

  /// No description provided for @moderationDecisionNoneEffect.
  ///
  /// In fr, this message translates to:
  /// **'Le contenu reste en ligne.'**
  String get moderationDecisionNoneEffect;

  /// Décision de modération (bouton) : masquer le contenu
  ///
  /// In fr, this message translates to:
  /// **'Masquer'**
  String get moderationDecisionHide;

  /// No description provided for @moderationDecisionHideEffect.
  ///
  /// In fr, this message translates to:
  /// **'Retiré de la vue de tous, conservé pour recours.'**
  String get moderationDecisionHideEffect;

  /// Décision de modération (bouton) : retirer le contenu
  ///
  /// In fr, this message translates to:
  /// **'Retirer'**
  String get moderationDecisionRemove;

  /// No description provided for @moderationDecisionRemoveEffect.
  ///
  /// In fr, this message translates to:
  /// **'Retiré définitivement.'**
  String get moderationDecisionRemoveEffect;

  /// Décision de modération (bouton)
  ///
  /// In fr, this message translates to:
  /// **'Suspendre le compte'**
  String get moderationDecisionSuspend;

  /// No description provided for @moderationDecisionSuspendEffect.
  ///
  /// In fr, this message translates to:
  /// **'L\'auteur ne peut plus se connecter.'**
  String get moderationDecisionSuspendEffect;

  /// Décision de modération (bouton)
  ///
  /// In fr, this message translates to:
  /// **'Bannir le compte'**
  String get moderationDecisionBan;

  /// No description provided for @moderationDecisionBanEffect.
  ///
  /// In fr, this message translates to:
  /// **'Exclusion définitive de la plateforme.'**
  String get moderationDecisionBanEffect;

  /// Titre après envoi du signalement
  ///
  /// In fr, this message translates to:
  /// **'Merci pour votre signalement'**
  String get reportThanks;

  /// No description provided for @reportThanksDetail.
  ///
  /// In fr, this message translates to:
  /// **'Un modérateur va examiner ce contenu. La personne concernée ne saura pas que le signalement vient de vous.'**
  String get reportThanksDetail;

  /// No description provided for @reportBlockHint.
  ///
  /// In fr, this message translates to:
  /// **'Vous pouvez aussi bloquer ce compte depuis son profil : vous ne verrez plus ses vidéos, et il ne verra plus les vôtres.'**
  String get reportBlockHint;

  /// Bouton : fermer la feuille de signalement
  ///
  /// In fr, this message translates to:
  /// **'Fermer'**
  String get reportClose;

  /// No description provided for @reportQuestion.
  ///
  /// In fr, this message translates to:
  /// **'Quel est le problème ?'**
  String get reportQuestion;

  /// No description provided for @reportChildSafetyWarning.
  ///
  /// In fr, this message translates to:
  /// **'Ce signalement est traité en priorité. Si un enfant est en danger immédiat, prévenez aussi les autorités sans attendre.'**
  String get reportChildSafetyWarning;

  /// Libellé du champ de texte libre
  ///
  /// In fr, this message translates to:
  /// **'Précisions (facultatif)'**
  String get reportDetailsLabel;

  /// Texte indicatif du champ
  ///
  /// In fr, this message translates to:
  /// **'Ce qui aidera le modérateur à comprendre'**
  String get reportDetailsHint;

  /// No description provided for @reportAnonymous.
  ///
  /// In fr, this message translates to:
  /// **'La personne concernée ne saura pas qui l\'a signalée.'**
  String get reportAnonymous;

  /// Bouton
  ///
  /// In fr, this message translates to:
  /// **'Envoyer le signalement'**
  String get reportSend;

  /// Titre de l'espace des modérateurs
  ///
  /// In fr, this message translates to:
  /// **'Modération'**
  String get moderationTitle;

  /// Onglet
  ///
  /// In fr, this message translates to:
  /// **'Signalements'**
  String get moderationTabReports;

  /// Onglet : catalogue des alliances de rakiré
  ///
  /// In fr, this message translates to:
  /// **'Alliances'**
  String get moderationTabAlliances;

  /// No description provided for @moderationQueueEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucun signalement en attente.'**
  String get moderationQueueEmpty;

  /// Type de contenu signalé
  ///
  /// In fr, this message translates to:
  /// **'Vidéo'**
  String get moderationTargetVideo;

  /// Type de contenu signalé
  ///
  /// In fr, this message translates to:
  /// **'Commentaire'**
  String get moderationTargetComment;

  /// Type de contenu signalé
  ///
  /// In fr, this message translates to:
  /// **'Compte'**
  String get moderationTargetUser;

  /// Type de contenu signalé
  ///
  /// In fr, this message translates to:
  /// **'Son'**
  String get moderationTargetSound;

  /// Type de contenu signalé
  ///
  /// In fr, this message translates to:
  /// **'Message privé'**
  String get moderationTargetMessage;

  /// Type de contenu signalé (duel rakiré)
  ///
  /// In fr, this message translates to:
  /// **'Duel'**
  String get moderationTargetDuel;

  /// Type de contenu signalé
  ///
  /// In fr, this message translates to:
  /// **'Événement'**
  String get moderationTargetEvent;

  /// Type de contenu signalé (diffusion en direct)
  ///
  /// In fr, this message translates to:
  /// **'Direct'**
  String get moderationTargetLive;

  /// Motif inconnu de l'application
  ///
  /// In fr, this message translates to:
  /// **'Autre'**
  String get moderationReasonUnknown;

  /// Signalement créé par l'analyse automatique, pas par une personne
  ///
  /// In fr, this message translates to:
  /// **'Détecté automatiquement'**
  String get moderationDetectedAutomatically;

  /// No description provided for @moderationReportCount.
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{count} signalement} other{{count} signalements}}'**
  String moderationReportCount(int count);

  /// Pastille : avis de l'analyse automatique
  ///
  /// In fr, this message translates to:
  /// **'IA : à bloquer'**
  String get moderationAiBlock;

  /// Pastille : avis de l'analyse automatique
  ///
  /// In fr, this message translates to:
  /// **'IA : à revoir'**
  String get moderationAiReview;

  /// Message bref après une décision ; decision = libellé de la décision
  ///
  /// In fr, this message translates to:
  /// **'Décision enregistrée : {decision}.'**
  String moderationDecisionSaved(String decision);

  /// Titre de la confirmation ; decision = libellé de la décision (« Masquer », « Bannir le compte »…)
  ///
  /// In fr, this message translates to:
  /// **'{decision} ?'**
  String moderationConfirmTitle(String decision);

  /// Libellé du champ de saisie
  ///
  /// In fr, this message translates to:
  /// **'Motif (obligatoire)'**
  String get moderationReasonRequiredLabel;

  /// Libellé du champ de saisie
  ///
  /// In fr, this message translates to:
  /// **'Note (facultative)'**
  String get moderationNoteOptionalLabel;

  /// Aide sous le champ « Motif »
  ///
  /// In fr, this message translates to:
  /// **'Conservé avec votre décision, pour un éventuel recours.'**
  String get moderationReasonHelp;

  /// Titre de l'écran quand le motif est inconnu
  ///
  /// In fr, this message translates to:
  /// **'Signalement'**
  String get moderationReportFallbackTitle;

  /// No description provided for @moderationChildSafetyBanner.
  ///
  /// In fr, this message translates to:
  /// **'Mise en danger d\'un enfant : à traiter sans attendre. En cas de danger immédiat, prévenez aussi les autorités.'**
  String get moderationChildSafetyBanner;

  /// Rakiré : parenté à plaisanterie, nom propre à garder tel quel
  ///
  /// In fr, this message translates to:
  /// **'La rakiré se juge avec les codes locaux : une taquinerie dans un duel accepté, entre alliés reconnus, n\'est pas du harcèlement. Hors d\'un duel, ou visant un groupe non allié, elle est offensante.'**
  String get moderationRakireBanner;

  /// No description provided for @moderationAutomaticBanner.
  ///
  /// In fr, this message translates to:
  /// **'Détecté automatiquement à la publication, sans signalement d\'une personne. Un avis de l\'analyseur, jamais une décision : une taquinerie rakiré ressemble souvent à du harcèlement pour une machine.'**
  String get moderationAutomaticBanner;

  /// quand = durée relative (« il y a 2 h »), fragment en minuscule dans une ligne « · »
  ///
  /// In fr, this message translates to:
  /// **'le plus ancien : {quand}'**
  String moderationOldest(String quand);

  /// Avis de l'analyse automatique, en minuscule
  ///
  /// In fr, this message translates to:
  /// **'analyse : à bloquer'**
  String get moderationAnalysisBlock;

  /// Avis de l'analyse automatique, en minuscule
  ///
  /// In fr, this message translates to:
  /// **'analyse : à revoir'**
  String get moderationAnalysisReview;

  /// Titre de section
  ///
  /// In fr, this message translates to:
  /// **'Précisions du signalement'**
  String get moderationReportDetails;

  /// Citation du texte saisi par la personne qui signale
  ///
  /// In fr, this message translates to:
  /// **'« {texte} »'**
  String moderationQuoted(String texte);

  /// Titre de section
  ///
  /// In fr, this message translates to:
  /// **'Contenu signalé'**
  String get moderationReportedContent;

  /// Titre de section
  ///
  /// In fr, this message translates to:
  /// **'Décision'**
  String get moderationDecisionHeader;

  /// No description provided for @moderationDecisionFootnote.
  ///
  /// In fr, this message translates to:
  /// **'Une décision clôt tous les signalements de ce contenu. Rien n\'est effacé : un contenu masqué ou retiré reste consultable en cas de recours.'**
  String get moderationDecisionFootnote;

  /// No description provided for @moderationContentDeleted.
  ///
  /// In fr, this message translates to:
  /// **'Ce contenu a été supprimé depuis le signalement.'**
  String get moderationContentDeleted;

  /// Bouton
  ///
  /// In fr, this message translates to:
  /// **'Ouvrir le duel'**
  String get moderationOpenDuel;

  /// Bouton
  ///
  /// In fr, this message translates to:
  /// **'Ouvrir l\'événement'**
  String get moderationOpenEvent;

  /// statut = code technique du serveur (VISIBLE, HIDDEN…), non traduit
  ///
  /// In fr, this message translates to:
  /// **'Statut actuel : {statut}'**
  String moderationCurrentStatus(String statut);

  /// No description provided for @moderationPrivateMessageNotice.
  ///
  /// In fr, this message translates to:
  /// **'Message privé : seul le message signalé est montré, pas la conversation.'**
  String get moderationPrivateMessageNotice;

  /// No description provided for @moderationImageUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'Image indisponible.'**
  String get moderationImageUnavailable;

  /// Type de groupe d'une alliance (code serveur ETHNIE)
  ///
  /// In fr, this message translates to:
  /// **'Ethnie'**
  String get allianceGroupTypeEthnic;

  /// Type de groupe d'une alliance (code serveur PATRONYME)
  ///
  /// In fr, this message translates to:
  /// **'Patronyme'**
  String get allianceGroupTypeSurname;

  /// Type de groupe d'une alliance (code serveur LOCALITE)
  ///
  /// In fr, this message translates to:
  /// **'Localité'**
  String get allianceGroupTypeLocality;

  /// Bouton et titre de l'écran de saisie
  ///
  /// In fr, this message translates to:
  /// **'Nouvelle alliance'**
  String get allianceNew;

  /// No description provided for @allianceSuggestionCount.
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{count} proposition de la communauté} other{{count} propositions de la communauté}}'**
  String allianceSuggestionCount(int count);

  /// No description provided for @allianceSuggestionHint.
  ///
  /// In fr, this message translates to:
  /// **'À examiner : retenir ne crée rien.'**
  String get allianceSuggestionHint;

  /// No description provided for @allianceCatalogEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Le catalogue est vide. Les duels ne peuvent pas avoir lieu tant que le comité n\'a pas saisi et validé les alliances reconnues.'**
  String get allianceCatalogEmpty;

  /// Pastille : l'alliance est active
  ///
  /// In fr, this message translates to:
  /// **'Active'**
  String get allianceActive;

  /// Pastille : l'alliance attend sa validation
  ///
  /// In fr, this message translates to:
  /// **'En attente'**
  String get alliancePending;

  /// date = date et heure déjà formatées
  ///
  /// In fr, this message translates to:
  /// **'Validée le {date}'**
  String allianceValidatedOn(String date);

  /// Titre de section
  ///
  /// In fr, this message translates to:
  /// **'Sources'**
  String get allianceSources;

  /// Titre de section
  ///
  /// In fr, this message translates to:
  /// **'Description'**
  String get allianceDescription;

  /// Titre de section et libellé de champ
  ///
  /// In fr, this message translates to:
  /// **'Sujets interdits'**
  String get allianceForbiddenTopics;

  /// Aucun sujet interdit indiqué
  ///
  /// In fr, this message translates to:
  /// **'Aucun indiqué'**
  String get allianceNoneGiven;

  /// No description provided for @allianceActivateTitle.
  ///
  /// In fr, this message translates to:
  /// **'Activer cette alliance ?'**
  String get allianceActivateTitle;

  /// No description provided for @allianceActivateExplanation.
  ///
  /// In fr, this message translates to:
  /// **'Elle devient utilisable pour les duels, par tous. Vérifiez les sources et les sujets interdits.'**
  String get allianceActivateExplanation;

  /// Bouton
  ///
  /// In fr, this message translates to:
  /// **'Activer'**
  String get allianceActivate;

  /// No description provided for @allianceSuspendTitle.
  ///
  /// In fr, this message translates to:
  /// **'Suspendre cette alliance ?'**
  String get allianceSuspendTitle;

  /// No description provided for @allianceSuspendExplanation.
  ///
  /// In fr, this message translates to:
  /// **'Effet immédiat : les défis en attente sont annulés, les duels en cours masqués et leur vote fermé. Les participants reçoivent un message neutre, sans motif ni nom de groupe.'**
  String get allianceSuspendExplanation;

  /// Bouton
  ///
  /// In fr, this message translates to:
  /// **'Suspendre'**
  String get allianceSuspend;

  /// Titre de section : historique des décisions sur l'alliance
  ///
  /// In fr, this message translates to:
  /// **'Journal'**
  String get allianceHistory;

  /// Journal : l'alliance a été créée
  ///
  /// In fr, this message translates to:
  /// **'Créée'**
  String get allianceHistoryCreated;

  /// Journal : l'alliance a été activée
  ///
  /// In fr, this message translates to:
  /// **'Activée'**
  String get allianceHistoryActivated;

  /// Journal : l'alliance a été suspendue
  ///
  /// In fr, this message translates to:
  /// **'Suspendue'**
  String get allianceHistorySuspended;

  /// Journal : l'alliance a été modifiée
  ///
  /// In fr, this message translates to:
  /// **'Modifiée'**
  String get allianceHistoryUpdated;

  /// No description provided for @allianceErrorGroups.
  ///
  /// In fr, this message translates to:
  /// **'Nommez les deux groupes.'**
  String get allianceErrorGroups;

  /// No description provided for @allianceErrorSources.
  ///
  /// In fr, this message translates to:
  /// **'Indiquez les sources : sans provenance, une alliance n\'est qu\'une affirmation.'**
  String get allianceErrorSources;

  /// Libellé du menu : type du groupe
  ///
  /// In fr, this message translates to:
  /// **'Type'**
  String get allianceGroupType;

  /// No description provided for @allianceIntro.
  ///
  /// In fr, this message translates to:
  /// **'Le catalogue qualifie des groupes, jamais des personnes : personne n\'y est rattaché. L\'alliance sera créée inactive, et ne servira aux duels qu\'une fois activée par le comité.'**
  String get allianceIntro;

  /// Libellé de champ
  ///
  /// In fr, this message translates to:
  /// **'Premier groupe'**
  String get allianceFirstGroup;

  /// Libellé de champ
  ///
  /// In fr, this message translates to:
  /// **'Second groupe'**
  String get allianceSecondGroup;

  /// Libellé de champ
  ///
  /// In fr, this message translates to:
  /// **'Sources (obligatoire)'**
  String get allianceSourcesRequired;

  /// Texte indicatif du champ
  ///
  /// In fr, this message translates to:
  /// **'Ouvrage, enquête, autorité coutumière consultée…'**
  String get allianceSourcesHint;

  /// Libellé de champ
  ///
  /// In fr, this message translates to:
  /// **'Description (facultative)'**
  String get allianceDescriptionOptional;

  /// Texte indicatif du champ
  ///
  /// In fr, this message translates to:
  /// **'Ce que l\'alliance ne couvre pas, à lire avant de défier'**
  String get allianceForbiddenTopicsHint;

  /// Bouton : l'alliance est créée inactive
  ///
  /// In fr, this message translates to:
  /// **'Créer (inactive)'**
  String get allianceCreateInactive;

  /// Titre de l'écran des propositions de la communauté
  ///
  /// In fr, this message translates to:
  /// **'Propositions'**
  String get allianceSuggestions;

  /// No description provided for @allianceNoSuggestions.
  ///
  /// In fr, this message translates to:
  /// **'Aucune proposition en attente.'**
  String get allianceNoSuggestions;

  /// No description provided for @allianceSourcesValue.
  ///
  /// In fr, this message translates to:
  /// **'Sources : {sources}'**
  String allianceSourcesValue(String sources);

  /// Bouton : écarter une proposition
  ///
  /// In fr, this message translates to:
  /// **'Écarter'**
  String get allianceDismiss;

  /// Bouton : retenir une proposition
  ///
  /// In fr, this message translates to:
  /// **'Retenir'**
  String get allianceKeep;

  /// No description provided for @allianceSuggestionKept.
  ///
  /// In fr, this message translates to:
  /// **'Retenue. Saisissez maintenant l\'alliance, sources vérifiées.'**
  String get allianceSuggestionKept;

  /// No description provided for @allianceSuggestionDismissed.
  ///
  /// In fr, this message translates to:
  /// **'Proposition écartée.'**
  String get allianceSuggestionDismissed;

  /// No description provided for @eventTitleRequired.
  ///
  /// In fr, this message translates to:
  /// **'Donnez un titre à votre événement.'**
  String get eventTitleRequired;

  /// No description provided for @eventTitleTooLong.
  ///
  /// In fr, this message translates to:
  /// **'Le titre ne peut pas dépasser {max} caractères.'**
  String eventTitleTooLong(int max);

  /// No description provided for @eventVenueRequired.
  ///
  /// In fr, this message translates to:
  /// **'Indiquez le lieu.'**
  String get eventVenueRequired;

  /// No description provided for @eventVenueTooLong.
  ///
  /// In fr, this message translates to:
  /// **'Le lieu ne peut pas dépasser {max} caractères.'**
  String eventVenueTooLong(int max);

  /// No description provided for @eventCityRequired.
  ///
  /// In fr, this message translates to:
  /// **'Choisissez la ville.'**
  String get eventCityRequired;

  /// No description provided for @eventStartRequired.
  ///
  /// In fr, this message translates to:
  /// **'Choisissez la date et l\'heure du début.'**
  String get eventStartRequired;

  /// No description provided for @eventStartInPast.
  ///
  /// In fr, this message translates to:
  /// **'Le début doit être dans le futur.'**
  String get eventStartInPast;

  /// No description provided for @eventEndBeforeStart.
  ///
  /// In fr, this message translates to:
  /// **'La fin ne peut pas précéder le début.'**
  String get eventEndBeforeStart;

  /// No description provided for @eventTicketRequired.
  ///
  /// In fr, this message translates to:
  /// **'Ajoutez au moins un tarif.'**
  String get eventTicketRequired;

  /// Nombre maximal de tarifs d'un événement
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{count} tarif au plus.} other{{count} tarifs au plus.}}'**
  String eventTooManyTickets(int count);

  /// No description provided for @eventTicketNameRequired.
  ///
  /// In fr, this message translates to:
  /// **'Donnez un nom à chaque tarif (Entrée, VIP…).'**
  String get eventTicketNameRequired;

  /// No description provided for @eventTicketPriceRequired.
  ///
  /// In fr, this message translates to:
  /// **'Indiquez le prix de chaque tarif (0 si l\'entrée est gratuite).'**
  String get eventTicketPriceRequired;

  /// No description provided for @eventTicketQuantityRequired.
  ///
  /// In fr, this message translates to:
  /// **'Indiquez combien de places chaque tarif propose.'**
  String get eventTicketQuantityRequired;

  /// Nom proposé pour le premier tarif d'un nouvel événement, modifiable
  ///
  /// In fr, this message translates to:
  /// **'Entrée'**
  String get eventDefaultTicketName;

  /// Titre de l'écran de création
  ///
  /// In fr, this message translates to:
  /// **'Nouvel événement'**
  String get eventCreateTitle;

  /// No description provided for @eventAddCover.
  ///
  /// In fr, this message translates to:
  /// **'Ajouter une affiche (facultatif)'**
  String get eventAddCover;

  /// Champ : titre de l'événement
  ///
  /// In fr, this message translates to:
  /// **'Titre'**
  String get eventFieldTitle;

  /// No description provided for @eventFieldDescription.
  ///
  /// In fr, this message translates to:
  /// **'Description (facultatif)'**
  String get eventFieldDescription;

  /// Champ : lieu de l'événement
  ///
  /// In fr, this message translates to:
  /// **'Lieu'**
  String get eventFieldVenue;

  /// Exemples de lieux, dans le champ vide
  ///
  /// In fr, this message translates to:
  /// **'Maison du peuple, stade, maquis…'**
  String get eventFieldVenueHint;

  /// No description provided for @eventFieldCity.
  ///
  /// In fr, this message translates to:
  /// **'Ville'**
  String get eventFieldCity;

  /// Date et heure de début de l'événement
  ///
  /// In fr, this message translates to:
  /// **'Début'**
  String get eventFieldStart;

  /// Date et heure de fin de l'événement
  ///
  /// In fr, this message translates to:
  /// **'Fin (facultatif)'**
  String get eventFieldEnd;

  /// Titre de section : les catégories de billets et leurs prix
  ///
  /// In fr, this message translates to:
  /// **'Tarifs'**
  String get eventTickets;

  /// No description provided for @eventTicketsHint.
  ///
  /// In fr, this message translates to:
  /// **'Prix en francs CFA ; 0 pour une entrée gratuite.'**
  String get eventTicketsHint;

  /// No description provided for @eventAddTicket.
  ///
  /// In fr, this message translates to:
  /// **'Ajouter un tarif'**
  String get eventAddTicket;

  /// No description provided for @eventDraftNotice.
  ///
  /// In fr, this message translates to:
  /// **'L\'événement est créé en brouillon : vous seul le voyez, et vous le publiez après avoir relu la fiche.'**
  String get eventDraftNotice;

  /// Bouton final du formulaire de création
  ///
  /// In fr, this message translates to:
  /// **'Créer le brouillon'**
  String get eventCreateDraft;

  /// Champ : nom d'un tarif (Entrée, VIP…)
  ///
  /// In fr, this message translates to:
  /// **'Nom'**
  String get eventTicketName;

  /// Champ : prix d'un tarif
  ///
  /// In fr, this message translates to:
  /// **'Prix'**
  String get eventTicketPrice;

  /// Champ : nombre de places d'un tarif
  ///
  /// In fr, this message translates to:
  /// **'Places'**
  String get eventTicketQuantity;

  /// Infobulle du bouton qui supprime une ligne de tarif
  ///
  /// In fr, this message translates to:
  /// **'Retirer ce tarif'**
  String get eventRemoveTicket;

  /// Aucune date choisie encore : invitation à en choisir une
  ///
  /// In fr, this message translates to:
  /// **'Choisir'**
  String get eventPickDate;

  /// Bouton et titre d'écran : les événements que j'organise
  ///
  /// In fr, this message translates to:
  /// **'Mes événements'**
  String get eventMine;

  /// Bouton flottant : créer un événement
  ///
  /// In fr, this message translates to:
  /// **'Créer'**
  String get eventCreate;

  /// No description provided for @eventNoCity.
  ///
  /// In fr, this message translates to:
  /// **'Aucune ville disponible pour le moment.'**
  String get eventNoCity;

  /// « Créer » reprend le libellé du bouton eventCreate
  ///
  /// In fr, this message translates to:
  /// **'Aucun événement à venir dans cette ville. Organisez le premier avec « Créer ».'**
  String get eventNoneInCity;

  /// No description provided for @eventNoneMine.
  ///
  /// In fr, this message translates to:
  /// **'Vous n\'avez encore créé aucun événement.'**
  String get eventNoneMine;

  /// Plus aucune place disponible
  ///
  /// In fr, this message translates to:
  /// **'Complet'**
  String get eventSoldOut;

  /// No description provided for @eventFreeEntry.
  ///
  /// In fr, this message translates to:
  /// **'Entrée gratuite'**
  String get eventFreeEntry;

  /// Prix du tarif le moins cher, déjà mis en forme (« 2 000 F CFA »)
  ///
  /// In fr, this message translates to:
  /// **'À partir de {prix}'**
  String eventFromPrice(String prix);

  /// Statut d'un événement
  ///
  /// In fr, this message translates to:
  /// **'Brouillon'**
  String get eventStatusDraft;

  /// Statut d'un événement
  ///
  /// In fr, this message translates to:
  /// **'Publié'**
  String get eventStatusPublished;

  /// Statut d'un événement
  ///
  /// In fr, this message translates to:
  /// **'Annulé'**
  String get eventStatusCancelled;

  /// Statut d'un événement
  ///
  /// In fr, this message translates to:
  /// **'Terminé'**
  String get eventStatusEnded;

  /// No description provided for @eventUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'Cet événement n\'est pas disponible.'**
  String get eventUnavailable;

  /// Infobulle du bouton de partage
  ///
  /// In fr, this message translates to:
  /// **'Partager sur WhatsApp'**
  String get eventShareWhatsApp;

  /// Message envoyé par WhatsApp ; {date} est déjà mise en forme (« sam. 12 oct. · 20:00 »)
  ///
  /// In fr, this message translates to:
  /// **'{titre} — {date}, {lieu} ({ville}). À découvrir sur Rakiré.'**
  String eventShareMessage(
    String titre,
    String date,
    String lieu,
    String ville,
  );

  /// Fin de l'événement, sous la date de début
  ///
  /// In fr, this message translates to:
  /// **'fin : {date}'**
  String eventEndsAt(String date);

  /// No description provided for @eventOrganizedBy.
  ///
  /// In fr, this message translates to:
  /// **'Organisé par @{username}'**
  String eventOrganizedBy(String username);

  /// Titre de section de la fiche
  ///
  /// In fr, this message translates to:
  /// **'Billets'**
  String get eventTicketsHeading;

  /// No description provided for @eventSeatsLeft.
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{count} place restante} other{{count} places restantes}}'**
  String eventSeatsLeft(int count);

  /// No description provided for @eventBuyTicket.
  ///
  /// In fr, this message translates to:
  /// **'Acheter un billet'**
  String get eventBuyTicket;

  /// No description provided for @eventSaleSoon.
  ///
  /// In fr, this message translates to:
  /// **'La vente en ligne ouvrira bientôt, avec le paiement Mobile Money.'**
  String get eventSaleSoon;

  /// No description provided for @eventCancelled.
  ///
  /// In fr, this message translates to:
  /// **'Cet événement a été annulé.'**
  String get eventCancelled;

  /// Titre de section : les vidéos de promotion
  ///
  /// In fr, this message translates to:
  /// **'Vidéos'**
  String get eventVideos;

  /// No description provided for @eventDraftVisibility.
  ///
  /// In fr, this message translates to:
  /// **'Ce brouillon n\'est visible que de vous. Relisez les tarifs : une fois publié, l\'événement est visible de tous et ne se modifie plus.'**
  String get eventDraftVisibility;

  /// No description provided for @eventPublishConfirmTitle.
  ///
  /// In fr, this message translates to:
  /// **'Publier cet événement ?'**
  String get eventPublishConfirmTitle;

  /// No description provided for @eventPublishConfirmText.
  ///
  /// In fr, this message translates to:
  /// **'Il sera visible de tous. Les tarifs ne pourront plus changer.'**
  String get eventPublishConfirmText;

  /// Bouton : publier un brouillon d'événement
  ///
  /// In fr, this message translates to:
  /// **'Publier'**
  String get eventPublish;

  /// No description provided for @eventCancelConfirmTitle.
  ///
  /// In fr, this message translates to:
  /// **'Annuler cet événement ?'**
  String get eventCancelConfirmTitle;

  /// No description provided for @eventCancelConfirmText.
  ///
  /// In fr, this message translates to:
  /// **'L\'annulation est définitive. Les billets déjà vendus seront remboursés.'**
  String get eventCancelConfirmText;

  /// Bouton : annuler définitivement un événement
  ///
  /// In fr, this message translates to:
  /// **'Annuler l\'événement'**
  String get eventCancel;

  /// Infobulle : vider le champ de recherche
  ///
  /// In fr, this message translates to:
  /// **'Effacer'**
  String get searchClear;

  /// Onglet de recherche
  ///
  /// In fr, this message translates to:
  /// **'Comptes'**
  String get searchTabAccounts;

  /// Onglet de recherche
  ///
  /// In fr, this message translates to:
  /// **'Sons'**
  String get searchTabSounds;

  /// Onglet de recherche (hashtags)
  ///
  /// In fr, this message translates to:
  /// **'Mots-dièse'**
  String get searchTabHashtags;

  /// No description provided for @searchHashtagsElsewhere.
  ///
  /// In fr, this message translates to:
  /// **'Les mots-dièse sont dans l\'onglet voisin.'**
  String get searchHashtagsElsewhere;

  /// No description provided for @searchAccountsTooShort.
  ///
  /// In fr, this message translates to:
  /// **'Tapez au moins deux lettres d\'un nom ou d\'un @pseudo.'**
  String get searchAccountsTooShort;

  /// No description provided for @searchNoAccounts.
  ///
  /// In fr, this message translates to:
  /// **'Aucun compte pour « {requete} ».'**
  String searchNoAccounts(String requete);

  /// No description provided for @searchNoSounds.
  ///
  /// In fr, this message translates to:
  /// **'Aucun son pour l\'instant.'**
  String get searchNoSounds;

  /// Titre de la liste des sons tendance
  ///
  /// In fr, this message translates to:
  /// **'Tendances'**
  String get searchTrending;

  /// No description provided for @searchTrendingFailed.
  ///
  /// In fr, this message translates to:
  /// **'Les tendances n\'ont pas pu être chargées.'**
  String get searchTrendingFailed;

  /// No description provided for @searchSoundsTooShort.
  ///
  /// In fr, this message translates to:
  /// **'Tapez au moins deux lettres du titre.'**
  String get searchSoundsTooShort;

  /// No description provided for @searchNoSoundsFor.
  ///
  /// In fr, this message translates to:
  /// **'Aucun son dont le titre commence par « {requete} ».'**
  String searchNoSoundsFor(String requete);

  /// Nombre de vidéos qui reprennent un son ; {nombre} est le compte abrégé (« 1,2k »)
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{nombre} vidéo} other{{nombre} vidéos}}'**
  String soundUseCount(int count, String nombre);

  /// Nombre d'abonnés d'un compte ; {nombre} est le compte abrégé (« 1,2k »)
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{nombre} abonné} other{{nombre} abonnés}}'**
  String searchFollowerCount(int count, String nombre);

  /// Vous suivez déjà ce compte
  ///
  /// In fr, this message translates to:
  /// **'Abonné'**
  String get searchFollowed;

  /// No description provided for @searchHashtagPrompt.
  ///
  /// In fr, this message translates to:
  /// **'Tapez un mot-dièse, par exemple #ouaga.'**
  String get searchHashtagPrompt;

  /// No description provided for @searchHashtagInvalid.
  ///
  /// In fr, this message translates to:
  /// **'Un mot-dièse est un seul mot, de deux caractères au moins, sans espace.'**
  String get searchHashtagInvalid;

  /// No description provided for @searchSeeVideos.
  ///
  /// In fr, this message translates to:
  /// **'Voir les vidéos'**
  String get searchSeeVideos;

  /// Titre de l'écran d'un son
  ///
  /// In fr, this message translates to:
  /// **'Son'**
  String get soundTitle;

  /// Infobulle du bouton de signalement
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce son'**
  String get soundReport;

  /// No description provided for @soundUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'Ce son n\'est plus disponible.'**
  String get soundUnavailable;

  /// No description provided for @soundNoVideos.
  ///
  /// In fr, this message translates to:
  /// **'Aucune vidéo publique ne reprend encore ce son.'**
  String get soundNoVideos;

  /// Bouton : mettre l'extrait audio en pause
  ///
  /// In fr, this message translates to:
  /// **'Pause'**
  String get soundPause;

  /// Bouton : écouter l'extrait audio
  ///
  /// In fr, this message translates to:
  /// **'Écouter'**
  String get soundListen;

  /// No description provided for @soundListenFailed.
  ///
  /// In fr, this message translates to:
  /// **'Écoute impossible.'**
  String get soundListenFailed;

  /// Rang abrégé : « 1er », « 2e », « 11e »
  ///
  /// In fr, this message translates to:
  /// **'{rang, plural, =1{1er} other{{rang}e}}'**
  String rankingOrdinal(int rang);

  /// Titre de l'écran des classements
  ///
  /// In fr, this message translates to:
  /// **'Top créateurs'**
  String get rankingTitle;

  /// Choix de portée, quand la ville est inconnue
  ///
  /// In fr, this message translates to:
  /// **'Ma ville'**
  String get rankingMyCity;

  /// Choix de portée du classement
  ///
  /// In fr, this message translates to:
  /// **'Pays'**
  String get rankingCountry;

  /// Choix de période du classement
  ///
  /// In fr, this message translates to:
  /// **'Semaine'**
  String get rankingWeek;

  /// Choix de période du classement
  ///
  /// In fr, this message translates to:
  /// **'Mois'**
  String get rankingMonth;

  /// No description provided for @rankingNoCity.
  ///
  /// In fr, this message translates to:
  /// **'Indiquez votre ville dans vos réglages pour voir le classement de votre ville.'**
  String get rankingNoCity;

  /// Bouton menant aux réglages
  ///
  /// In fr, this message translates to:
  /// **'Choisir ma ville'**
  String get rankingPickCity;

  /// No description provided for @rankingEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Pas encore de classement pour cette période. Il est recalculé chaque heure, à partir des vues, des j\'aime et des commentaires.'**
  String get rankingEmpty;

  /// Début de la période, jour et mois sur deux chiffres
  ///
  /// In fr, this message translates to:
  /// **'Semaine du {jour}/{mois}'**
  String rankingWeekOf(String jour, String mois);

  /// Mois sur deux chiffres, année sur quatre
  ///
  /// In fr, this message translates to:
  /// **'Mois de {mois}/{annee}'**
  String rankingMonthOf(String mois, String annee);

  /// Mon rang ; {rang} vient de rankingOrdinal (« 3e »)
  ///
  /// In fr, this message translates to:
  /// **'vous êtes {rang}'**
  String rankingYouAre(String rang);

  /// Ma propre ligne dans le classement
  ///
  /// In fr, this message translates to:
  /// **'{name} (vous)'**
  String rankingMe(String name);

  /// Score abrégé (« 1,2k pts »)
  ///
  /// In fr, this message translates to:
  /// **'{score} pts'**
  String rankingPoints(String score);

  /// No description provided for @notificationEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Rien de nouveau. Quand quelqu\'un s\'abonne, aime ou commente vos vidéos, vous le verrez ici.'**
  String get notificationEmpty;

  /// Taille de fichier en kilo-octets
  ///
  /// In fr, this message translates to:
  /// **'{taille} Ko'**
  String fileSizeKilobytes(int taille);

  /// Taille de fichier en méga-octets
  ///
  /// In fr, this message translates to:
  /// **'{taille} Mo'**
  String fileSizeMegabytes(int taille);

  /// Taille de fichier en giga-octets ; {taille} peut porter une décimale (« 1,2 »)
  ///
  /// In fr, this message translates to:
  /// **'{taille} Go'**
  String fileSizeGigabytes(String taille);

  /// Bouton du bandeau d'une notification reçue application ouverte
  ///
  /// In fr, this message translates to:
  /// **'Voir'**
  String get pushOpen;

  /// No description provided for @commonClose.
  ///
  /// In fr, this message translates to:
  /// **'Fermer'**
  String get commonClose;

  /// No description provided for @walletTitle.
  ///
  /// In fr, this message translates to:
  /// **'Portefeuille'**
  String get walletTitle;

  /// No description provided for @walletCoins.
  ///
  /// In fr, this message translates to:
  /// **'Pièces'**
  String get walletCoins;

  /// {nombre} est {count} écrit avec ses espaces : « 1 250 »
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{nombre} pièce} other{{nombre} pièces}}'**
  String walletCoinCount(int count, String nombre);

  /// No description provided for @walletCoinsDetail.
  ///
  /// In fr, this message translates to:
  /// **'Pour offrir des cadeaux aux créateurs. 1 pièce = 1 F CFA.'**
  String get walletCoinsDetail;

  /// No description provided for @walletBuyCoins.
  ///
  /// In fr, this message translates to:
  /// **'Acheter des pièces'**
  String get walletBuyCoins;

  /// No description provided for @walletEarnings.
  ///
  /// In fr, this message translates to:
  /// **'Gains'**
  String get walletEarnings;

  /// No description provided for @walletEarningsDetail.
  ///
  /// In fr, this message translates to:
  /// **'Reçus des cadeaux de vos vidéos et de vos directs. Retirables dès {minimum}.'**
  String walletEarningsDetail(String minimum);

  /// No description provided for @walletWithdraw.
  ///
  /// In fr, this message translates to:
  /// **'Retirer mes gains'**
  String get walletWithdraw;

  /// No description provided for @walletEmptyHint.
  ///
  /// In fr, this message translates to:
  /// **'Achetez des pièces pour soutenir les créateurs que vous aimez.'**
  String get walletEmptyHint;

  /// No description provided for @walletHistory.
  ///
  /// In fr, this message translates to:
  /// **'Historique'**
  String get walletHistory;

  /// No description provided for @walletHistoryEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucun mouvement pour l’instant.'**
  String get walletHistoryEmpty;

  /// No description provided for @walletPayoutPending.
  ///
  /// In fr, this message translates to:
  /// **'Retrait de {montant} : {statut}'**
  String walletPayoutPending(String montant, String statut);

  /// No description provided for @walletKindCoinPurchase.
  ///
  /// In fr, this message translates to:
  /// **'Achat de pièces'**
  String get walletKindCoinPurchase;

  /// No description provided for @walletKindGiftSent.
  ///
  /// In fr, this message translates to:
  /// **'Cadeau offert'**
  String get walletKindGiftSent;

  /// No description provided for @walletKindGiftReceived.
  ///
  /// In fr, this message translates to:
  /// **'Cadeau reçu'**
  String get walletKindGiftReceived;

  /// No description provided for @walletKindTicketPurchase.
  ///
  /// In fr, this message translates to:
  /// **'Achat de billet'**
  String get walletKindTicketPurchase;

  /// No description provided for @walletKindTicketSale.
  ///
  /// In fr, this message translates to:
  /// **'Vente de billets'**
  String get walletKindTicketSale;

  /// No description provided for @walletKindPayout.
  ///
  /// In fr, this message translates to:
  /// **'Retrait'**
  String get walletKindPayout;

  /// No description provided for @walletKindRefund.
  ///
  /// In fr, this message translates to:
  /// **'Remboursement'**
  String get walletKindRefund;

  /// No description provided for @walletKindAdjustment.
  ///
  /// In fr, this message translates to:
  /// **'Ajustement'**
  String get walletKindAdjustment;

  /// No description provided for @walletPayoutRequested.
  ///
  /// In fr, this message translates to:
  /// **'demandé'**
  String get walletPayoutRequested;

  /// No description provided for @walletPayoutProcessing.
  ///
  /// In fr, this message translates to:
  /// **'en cours de versement'**
  String get walletPayoutProcessing;

  /// No description provided for @walletPayoutPaid.
  ///
  /// In fr, this message translates to:
  /// **'versé'**
  String get walletPayoutPaid;

  /// No description provided for @walletPayoutReturned.
  ///
  /// In fr, this message translates to:
  /// **'échoué, somme rendue'**
  String get walletPayoutReturned;

  /// No description provided for @walletNoPackages.
  ///
  /// In fr, this message translates to:
  /// **'Aucun lot de pièces n’est disponible pour le moment.'**
  String get walletNoPackages;

  /// Pièces en plus sur un gros lot
  ///
  /// In fr, this message translates to:
  /// **'+{bonus} offertes'**
  String walletBonus(String bonus);

  /// No description provided for @walletPayerPhone.
  ///
  /// In fr, this message translates to:
  /// **'Numéro à débiter'**
  String get walletPayerPhone;

  /// No description provided for @walletPayerPhoneHelp.
  ///
  /// In fr, this message translates to:
  /// **'Le numéro Mobile Money qui paiera, au format +226…'**
  String get walletPayerPhoneHelp;

  /// No description provided for @walletChoosePackage.
  ///
  /// In fr, this message translates to:
  /// **'Choisissez un lot'**
  String get walletChoosePackage;

  /// No description provided for @walletPay.
  ///
  /// In fr, this message translates to:
  /// **'Payer {montant}'**
  String walletPay(String montant);

  /// No description provided for @walletWaitingValidation.
  ///
  /// In fr, this message translates to:
  /// **'Validez le paiement sur votre téléphone'**
  String get walletWaitingValidation;

  /// No description provided for @walletWaitingDetail.
  ///
  /// In fr, this message translates to:
  /// **'Vos pièces arrivent dès que l’opérateur confirme. Vous pouvez fermer cette fenêtre : l’achat continue.'**
  String get walletWaitingDetail;

  /// No description provided for @walletPurchaseSuccess.
  ///
  /// In fr, this message translates to:
  /// **'Pièces créditées !'**
  String get walletPurchaseSuccess;

  /// No description provided for @walletPurchaseFailed.
  ///
  /// In fr, this message translates to:
  /// **'Le paiement n’a pas abouti'**
  String get walletPurchaseFailed;

  /// No description provided for @walletPurchaseFailedDetail.
  ///
  /// In fr, this message translates to:
  /// **'Rien n’a été débité par Rakiré. Vérifiez votre solde Mobile Money, puis réessayez.'**
  String get walletPurchaseFailedDetail;

  /// No description provided for @walletWithdrawMinimum.
  ///
  /// In fr, this message translates to:
  /// **'Le retrait minimum est de {minimum}.'**
  String walletWithdrawMinimum(String minimum);

  /// No description provided for @walletPhoneInvalid.
  ///
  /// In fr, this message translates to:
  /// **'Indiquez un numéro complet, au format +226…'**
  String get walletPhoneInvalid;

  /// No description provided for @walletWithdrawConfirmTitle.
  ///
  /// In fr, this message translates to:
  /// **'Confirmer le retrait ?'**
  String get walletWithdrawConfirmTitle;

  /// No description provided for @walletWithdrawConfirm.
  ///
  /// In fr, this message translates to:
  /// **'{montant} seront envoyés sur {operateur} au {telephone}. Vérifiez bien le numéro : un versement parti ne se rattrape pas.'**
  String walletWithdrawConfirm(
    String montant,
    String operateur,
    String telephone,
  );

  /// No description provided for @walletWithdrawSent.
  ///
  /// In fr, this message translates to:
  /// **'Retrait demandé : vous serez averti du versement.'**
  String get walletWithdrawSent;

  /// No description provided for @walletWithdrawForbidden.
  ///
  /// In fr, this message translates to:
  /// **'Le retrait est réservé aux comptes majeurs, en règle.'**
  String get walletWithdrawForbidden;

  /// No description provided for @walletWithdrawAvailable.
  ///
  /// In fr, this message translates to:
  /// **'Disponible : {montant}'**
  String walletWithdrawAvailable(String montant);

  /// No description provided for @walletAmount.
  ///
  /// In fr, this message translates to:
  /// **'Montant'**
  String get walletAmount;

  /// No description provided for @walletPayoutPhone.
  ///
  /// In fr, this message translates to:
  /// **'Numéro qui recevra l’argent'**
  String get walletPayoutPhone;

  /// No description provided for @walletPayoutPhoneHelp.
  ///
  /// In fr, this message translates to:
  /// **'Un numéro Mobile Money à votre nom, au format +226…'**
  String get walletPayoutPhoneHelp;

  /// Bouton du profil
  ///
  /// In fr, this message translates to:
  /// **'Portefeuille'**
  String get profileWallet;

  /// No description provided for @giftTitle.
  ///
  /// In fr, this message translates to:
  /// **'Offrir un cadeau à @{username}'**
  String giftTitle(String username);

  /// Après un duel rakiré, les participants s'offrent un cadeau de réconciliation
  ///
  /// In fr, this message translates to:
  /// **'Se réconcilier avec @{username}'**
  String giftReconcileTitle(String username);

  /// {solde} vaut « 250 pièces »
  ///
  /// In fr, this message translates to:
  /// **'Votre solde : {solde}'**
  String giftBalance(String solde);

  /// Bouton : acheter des pièces
  ///
  /// In fr, this message translates to:
  /// **'Recharger'**
  String get giftTopUp;

  /// No description provided for @giftCatalogEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucun cadeau n\'est disponible pour le moment.'**
  String get giftCatalogEmpty;

  /// No description provided for @giftChoose.
  ///
  /// In fr, this message translates to:
  /// **'Choisissez un cadeau'**
  String get giftChoose;

  /// {prix} vaut « 250 pièces »
  ///
  /// In fr, this message translates to:
  /// **'Offrir {cadeau} · {prix}'**
  String giftSend(String cadeau, String prix);

  /// Bouton sous une vidéo
  ///
  /// In fr, this message translates to:
  /// **'Cadeau'**
  String get giftAction;

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'Offrir un cadeau à @{username}'**
  String giftActionHint(String username);

  /// No description provided for @giftReconcile.
  ///
  /// In fr, this message translates to:
  /// **'Offrir un cadeau de réconciliation à @{username}'**
  String giftReconcile(String username);

  /// No description provided for @giftSent.
  ///
  /// In fr, this message translates to:
  /// **'Cadeau offert à @{username} !'**
  String giftSent(String username);

  /// No description provided for @giftNameHeart.
  ///
  /// In fr, this message translates to:
  /// **'Cœur'**
  String get giftNameHeart;

  /// Boisson d'hibiscus
  ///
  /// In fr, this message translates to:
  /// **'Bissap'**
  String get giftNameBissap;

  /// Boisson de mil au gingembre ; nom mooré, garder tel quel
  ///
  /// In fr, this message translates to:
  /// **'Zoom-koom'**
  String get giftNameZoomKoom;

  /// Plat de fête
  ///
  /// In fr, this message translates to:
  /// **'Riz gras'**
  String get giftNameRizGras;

  /// Instrument de musique
  ///
  /// In fr, this message translates to:
  /// **'Balafon'**
  String get giftNameBalafon;

  /// Tambour
  ///
  /// In fr, this message translates to:
  /// **'Djembé'**
  String get giftNameDjembe;

  /// Pagne tissé du Burkina ; nom propre, garder tel quel
  ///
  /// In fr, this message translates to:
  /// **'Faso Dan Fani'**
  String get giftNameFasoDanFani;

  /// L'étalon, emblème du Burkina
  ///
  /// In fr, this message translates to:
  /// **'Étalon d\'or'**
  String get giftNameEtalon;

  /// Se partage pour se réconcilier
  ///
  /// In fr, this message translates to:
  /// **'Noix de kola'**
  String get giftNameKola;

  /// No description provided for @giftNameHandshake.
  ///
  /// In fr, this message translates to:
  /// **'Main tendue'**
  String get giftNameHandshake;

  /// Code serveur AGE_RESTRICTED
  ///
  /// In fr, this message translates to:
  /// **'Cette action est réservée aux personnes de 18 ans ou plus.'**
  String get errorAgeRestricted;

  /// Pastille rouge sur un direct
  ///
  /// In fr, this message translates to:
  /// **'EN DIRECT'**
  String get liveBadge;

  /// Lu par le lecteur d'écran
  ///
  /// In fr, this message translates to:
  /// **'{count, plural, one{{count} spectateur} other{{count} spectateurs}}'**
  String liveViewers(int count);

  /// Nombre de spectateurs abrégé, « 1,2k 👁 »
  ///
  /// In fr, this message translates to:
  /// **'{nombre} 👁'**
  String liveViewersShort(String nombre);

  /// No description provided for @liveChatHint.
  ///
  /// In fr, this message translates to:
  /// **'Écrire un message…'**
  String get liveChatHint;

  /// No description provided for @liveGiftFrom.
  ///
  /// In fr, this message translates to:
  /// **'@{username} a offert {cadeau}'**
  String liveGiftFrom(String username, String cadeau);

  /// No description provided for @liveWaitingForVideo.
  ///
  /// In fr, this message translates to:
  /// **'En attente de l\'image…'**
  String get liveWaitingForVideo;

  /// No description provided for @liveEnded.
  ///
  /// In fr, this message translates to:
  /// **'Ce direct est terminé.'**
  String get liveEnded;

  /// No description provided for @liveEndedHost.
  ///
  /// In fr, this message translates to:
  /// **'Votre direct est terminé. Merci !'**
  String get liveEndedHost;

  /// No description provided for @livesTitle.
  ///
  /// In fr, this message translates to:
  /// **'Directs'**
  String get livesTitle;

  /// No description provided for @livesEmpty.
  ///
  /// In fr, this message translates to:
  /// **'Aucun direct en ce moment. Revenez plus tard !'**
  String get livesEmpty;

  /// No description provided for @liveGoLive.
  ///
  /// In fr, this message translates to:
  /// **'Passer en direct'**
  String get liveGoLive;

  /// No description provided for @liveTitle.
  ///
  /// In fr, this message translates to:
  /// **'Titre du direct'**
  String get liveTitle;

  /// No description provided for @liveTitleHint.
  ///
  /// In fr, this message translates to:
  /// **'Ex. Musique et questions du public'**
  String get liveTitleHint;

  /// No description provided for @liveStart.
  ///
  /// In fr, this message translates to:
  /// **'Démarrer le direct'**
  String get liveStart;

  /// No description provided for @liveEnd.
  ///
  /// In fr, this message translates to:
  /// **'Terminer'**
  String get liveEnd;

  /// No description provided for @liveEndConfirm.
  ///
  /// In fr, this message translates to:
  /// **'Terminer le direct ?'**
  String get liveEndConfirm;

  /// No description provided for @liveSwitchCamera.
  ///
  /// In fr, this message translates to:
  /// **'Changer de caméra'**
  String get liveSwitchCamera;

  /// No description provided for @liveReconnecting.
  ///
  /// In fr, this message translates to:
  /// **'Connexion perdue, reconnexion…'**
  String get liveReconnecting;

  /// No description provided for @liveConnectionLost.
  ///
  /// In fr, this message translates to:
  /// **'La connexion n\'a pas pu être rétablie. Le direct est terminé.'**
  String get liveConnectionLost;

  /// No description provided for @liveCameraUnavailable.
  ///
  /// In fr, this message translates to:
  /// **'La caméra n\'est pas disponible. Vérifiez les autorisations de l\'application.'**
  String get liveCameraUnavailable;

  /// No description provided for @liveNotAllowed.
  ///
  /// In fr, this message translates to:
  /// **'Votre compte n\'est pas encore autorisé à diffuser en direct.'**
  String get liveNotAllowed;

  /// No description provided for @liveBan.
  ///
  /// In fr, this message translates to:
  /// **'Bannir'**
  String get liveBan;

  /// No description provided for @liveBanConfirm.
  ///
  /// In fr, this message translates to:
  /// **'Bannir @{username} du chat ?'**
  String liveBanConfirm(String username);

  /// No description provided for @liveBanDetail.
  ///
  /// In fr, this message translates to:
  /// **'Ses messages disparaissent de votre direct et il ne pourra plus écrire.'**
  String get liveBanDetail;

  /// No description provided for @liveDataNotice.
  ///
  /// In fr, this message translates to:
  /// **'Un direct consomme environ 7 Mo par minute : préférez le Wi-Fi.'**
  String get liveDataNotice;

  /// No description provided for @liveDataNoticeViewer.
  ///
  /// In fr, this message translates to:
  /// **'Regarder un direct consomme environ 7 Mo par minute.'**
  String get liveDataNoticeViewer;

  /// No description provided for @reportTitleLive.
  ///
  /// In fr, this message translates to:
  /// **'Signaler ce direct'**
  String get reportTitleLive;

  /// Bouton en haut du fil
  ///
  /// In fr, this message translates to:
  /// **'Directs'**
  String get feedLives;
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['dyu', 'fr', 'mos'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'dyu':
      return AppLocalizationsDyu();
    case 'fr':
      return AppLocalizationsFr();
    case 'mos':
      return AppLocalizationsMos();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
