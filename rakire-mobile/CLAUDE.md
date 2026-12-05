# CLAUDE.md — Rakiré, application mobile

Ce fichier est lu au début de chaque session. Il contient les règles non négociables de
l'application mobile. En cas de doute entre une demande et ce fichier, signale le conflit
au lieu de trancher seul.

Langue : réponds en **français**. Code, noms de classes et commits en anglais ;
commentaires, textes affichés à l'utilisateur et documentation en français.

Le produit, la vision et les règles du serveur sont décrits dans le `CLAUDE.md` du
backend (`../plateforme-video/plateforme-video/CLAUDE.md`). **Ce fichier ne les répète
pas** : il dit comment l'application s'y conforme.

---

## 1. Ce que cette application doit être

Une application Android — iOS ensuite — pour un public majoritairement équipé de
téléphones modestes, sur des connexions **lentes et payées au volume**.

Trois conséquences qui priment sur le confort de développement :

- **Chaque octet est l'argent de quelqu'un.** Rien ne se télécharge sans raison, et une
  vidéo ne se lit jamais en haute qualité sur des données mobiles sans demande explicite.
- **Le réseau tombe.** Tout écran a un état « hors ligne » et un état « erreur », jamais
  une roue qui tourne indéfiniment.
- **Le téléphone est souvent partagé.** Les jetons vivent dans le coffre du système, et
  se déconnecter fonctionne même sans réseau.

---

## 2. Stack et commandes

- Flutter 3.32 / Dart 3.8, Material 3, thème sombre
- **Riverpod 3** pour l'état (`Notifier` / `AsyncNotifier` ; `FamilyNotifier` n'existe plus)
- **graphql_flutter 5** pour l'API, `video_player` pour la lecture,
  `flutter_secure_storage` pour les jetons, `connectivity_plus` pour le type de connexion

Commandes :
- Analyser : `flutter analyze`
- Tester : `flutter test`
- Lancer : `flutter run --dart-define=RAKIRE_API=http://<ip-du-serveur>:8080`

L'adresse par défaut est `http://10.0.2.2:8080`, qui est la façon dont l'émulateur Android
désigne le poste de développement. **Un téléphone réel ne voit pas `localhost`** : il faut
lui passer l'adresse de la machine sur le Wi-Fi.

Après chaque modification, **`flutter analyze` puis `flutter test`** avant de rendre la main.

---

## 3. Organisation du code

- `lib/core/` : ce qui ne dépend d'aucune fonctionnalité — configuration, client GraphQL,
  session, erreurs, thème, réseau. **`core` ne dépend jamais de `features`.**
- `lib/features/<module>/` : un dossier par module, calqué sur ceux du serveur, avec
  `domain/` (modèles et règles), `data/` (appels GraphQL), `application/` (contrôleurs
  Riverpod), `presentation/` (écrans et widgets).
- `lib/core/providers.dart` : le câblage, en un seul endroit.

---

## 4. Règles non négociables

### 4.1 Données personnelles
- L'application **ne demande jamais** l'ethnie, la religion ou l'appartenance, ni
  directement ni déguisée en « langue maternelle » ou en « origine ». Le serveur ne sait
  pas les stocker, et ce n'est pas un oubli.
  **Seule exception : le camp d'un salon rakiré** (règle 4.1 du serveur, R46). Facultatif,
  « juste écouter » toujours proposé ; affiché dans le salon le temps du direct ; **jamais
  gardé** — ni dans un stockage local, ni dans les préférences, ni rappelé au salon
  suivant : on redemande à chaque fois.
- Le numéro de téléphone et la date de naissance viennent de `Me` et ne s'affichent que
  dans les réglages du compte. Ils ne sont jamais montrés sur un profil, ni dans une liste.
- Âge minimum 13 ans, vérifié à l'inscription **et** par le serveur.
- **Un duel rakiré oppose deux personnes, pas deux groupes.** L'alliance s'affiche une
  seule fois, en titre (« Duel rakiré · Manga – Saponé ») ; chaque côté est étiqueté par
  le **@pseudo** de son participant, et l'on vote « pour @pseudo ». Jamais un nom de groupe
  au-dessus d'un participant, jamais « Voter Manga » : ce serait affirmer de quel côté de
  l'alliance est chaque personne, donc son appartenance, que le serveur ne connaît pas et
  ne doit pas connaître. La première maquette le faisait ; c'est la seule chose qui en a
  été écartée.

### 4.2 Erreurs
- Le serveur renvoie un code dans `extensions.code` et un message en français.
  L'application **ne lit que le code** et affiche sa propre traduction (`ApiError`). Le
  message du serveur ne sert qu'aux journaux.
- Un code inconnu retombe sur un message générique : une version du serveur plus récente
  que l'application ne doit jamais produire d'écran vide.
- Nouveau cas d'erreur côté serveur = nouvelle clé `errorXxx` dans `app_fr.arb` et une
  ligne dans le `switch` de `ApiError`.

### 4.2 bis Textes et langues
- **Aucun texte visible en dur.** Tout texte naît dans `lib/l10n/app_fr.arb` (le français
  est la référence), puis `context.t.maCle` dans un widget, `textes.maCle` hors widget.
  `test/l10n/textes_en_dur_test.dart` fait échouer la construction sinon.
- **On n'invente jamais une traduction.** `app_mos.arb` et `app_dyu.arb` ne reçoivent que
  ce que des traducteurs ont écrit ; une clé absente s'affiche en français, jamais vide.
  Échange par tableur : `dart run tool/traductions.dart exporter` puis `importer`
  (une variable mal recopiée est refusée).
- Pluriels en ICU (`{count, plural, one{…} other{…}}`), jamais `'s'` ajouté à la main :
  les règles changent d'une langue à l'autre.
- La langue suit `Me.language` (serveur), choisie dans Réglages. Les textes de Flutter
  lui-même (calendrier, « Coller ») n'existent pas en mooré ni en dioula : ils se chargent
  en français (`delegues` de `l10n.dart`). Un `MaterialApp` de test déclare ces délégués.
- Police de secours `RakireLangues` (extrait de Noto Sans, 11 Ko) pour ɛ ɔ ɲ ŋ ʋ ɩ et les
  tons, absents de Baloo 2 et Poppins.

### 4.3 Session et sécurité
- Les jetons vivent dans `flutter_secure_storage` (trousseau iOS, Keystore Android), jamais
  dans les préférences ni dans un fichier.
- Le jeton de rafraîchissement **tourne à chaque usage** : un seul renouvellement à la fois,
  sans quoi deux requêtes simultanées se déconnectent mutuellement. Garanti par
  `SessionManager` et verrouillé par un test.
- Se déconnecter efface les jetons **même si le serveur est injoignable**.
- **La socket temps réel ne survit pas à un changement d'identité.** Elle s'identifie une
  seule fois, à son ouverture (`connection_init`). `AuthController` invalide donc
  `graphQlClientProvider` à la connexion comme à la déconnexion, ce qui ferme l'ancienne
  socket. Sans cela, sur un téléphone partagé, la personne suivante recevrait les
  notifications de la précédente. Verrouillé par `test/core/identite_test.dart`.
- Aucun secret n'est écrit en dur ni commité. L'adresse du serveur passe par `--dart-define`.
- Le trafic en clair (`usesCleartextTraffic`) est autorisé **dans le manifeste de debug
  uniquement**. En release, les jetons circuleraient en clair sur le Wi-Fi.

### 4.4 Économie de données
- Le choix de la piste vidéo passe par `FeedVideo.urlDeLecture`, jamais en ligne dans un
  widget. La playlist HLS adaptative s'adapte **au débit, pas au coût** : dès que
  l'utilisateur paie ses données, ou qu'il a activé le mode économie, la piste la plus
  légère est imposée.
- Un seul lecteur vidéo vivant à la fois : celui de la vidéo affichée.
- Les visionnages partent **par lots** (`ViewReporter`), jamais un par un.
- Tout téléchargement lourd — préchargement hors-ligne — est réservé au Wi-Fi.

### 4.5 GraphQL
- Pagination par curseur partout : `(first, after)` puis `nextCursor` / `hasMore`. **Jamais
  de numéro de page** : pour le fil « Pour toi », le curseur fige l'instant de référence du
  classement, et le recalculer ferait réapparaître la dernière vidéo de la page précédente.
- Les pages du fil sont demandées en `networkOnly` : le cache rendrait la même page.
- Les fichiers binaires ne passent jamais par GraphQL : URL présignée, puis mutation avec
  `objectKey`.
- Deux clients GraphQL, et la distinction compte : le client **public** sert les opérations
  d'authentification — dont le renouvellement des jetons, qui ne peut pas exiger un jeton
  valide —, le client **authentifié** sert tout le reste.
- Les abonnements WebSocket portent le jeton dans `connection_init`, sous la forme
  `{"Authorization": "Bearer <jwt>"}`, avec le sous-protocole **`graphql-transport-ws`** :
  le défaut de la bibliothèque est l'ancien protocole, que Spring for GraphQL ignore
  silencieusement.

---

## 5. Conventions

### Identité visuelle
- Couleurs et polices viennent de `lib/core/theme/app_theme.dart` (`RakireColors`,
  `AppTheme`), jamais en valeur littérale dans un écran. Référence : le guide du logo,
  `branding/GUIDE-LOGO.md`, et la maquette fournie (`../Rakiré — Maquettes de l'app.html`).
- Le logo s'affiche **depuis les SVG** (`RakireLogo`), jamais redessiné. Les variantes
  « sombres » portent leur propre fond indigo : les poser sur un fond indigo.
- Polices **embarquées** et réduites à l'alphabet latin (fontTools) : 340 Ko au lieu de
  1,3 Mo. Ni Baloo 2 ni Poppins ne contiennent ɛ, ɔ, ɲ, ʋ, ɩ : Android les affiche avec sa
  police système. À reprendre avant d'afficher beaucoup de texte en mooré ou en dioula.
- L'icône se génère par `dart run flutter_launcher_icons` depuis `branding/` ; ces PNG ne
  sont pas des ressources de l'application.

- Riverpod 3 : `Notifier` et `AsyncNotifier`. Pour une famille à deux valeurs, deux
  providers nommés valent mieux qu'une famille dont l'argument n'est plus typé.
- `AsyncValue` s'interroge avec `.value` (`valueOrNull` n'existe plus).
- Les règles métier vivent dans les modèles de `domain/` (ex. `FeedVideo.urlDeLecture`),
  les contrôleurs orchestrent, les widgets n'arbitrent rien.
- Les widgets qui tiennent un `VideoPlayerController`, un `Timer` ou un contrôleur de texte
  les libèrent dans `dispose`.
- Tests obligatoires sur la logique sensible : session et jetons, choix de qualité,
  arithmétique des compteurs.

---

## 6. État d'avancement

Fait :
- Socle : configuration par `--dart-define`, deux clients GraphQL, session avec
  renouvellement unique, traduction des 37 codes d'erreur du serveur, thème sombre,
  détection du type de connexion.
- Authentification : saisie du numéro (+226), code SMS avec compte à rebours anti-abus,
  inscription d'un nouveau numéro. Le code OTP n'est pas consommé par
  `REGISTRATION_REQUIRED`, ce qui permet d'enchaîner sur le formulaire de profil.
  **Tout changement d'identité ferme les écrans empilés** (`RevenirALaRacine`) : la racine
  bascule seule entre connexion et fil, mais un écran poussé par-dessus (code SMS,
  inscription, réglages) restait affiché — après un code accepté, un second « Continuer »
  renvoyait le code déjà consommé et le serveur répondait « code expiré ».
- Fil : « Pour toi » et « Abonnements », défilement vertical plein écran, pagination par
  curseur, like optimiste réversible, visionnages remontés par lots, choix de qualité selon
  le coût des données. Le chargement initial appartient à l'écran, jamais au `build` du
  contrôleur : modifier un provider pendant la construction du widget qui le lit fait
  échouer l'assertion `_lifecycleState != defunct`.
- Publication : lien signé, envoi **direct au stockage en flux** — jamais le fichier entier
  en mémoire —, création de la vidéo, puis suivi du transcodage par l'abonnement
  `videoStatusChanged`, premier usage réel du WebSocket. Taille et format sont vérifiés
  **avant** l'envoi : faire monter un fichier pour le refuser ensuite dépenserait le
  forfait de l'utilisateur. Le coût en mégaoctets est annoncé quand la connexion est payante.
- Réencodage avant l'envoi (`VideoShrinker`), ce que le serveur attend explicitement pour
  tenir dans ses 25 Mo. Une vidéo qui tient déjà n'est **jamais** réencodée : ce serait
  dégrader l'image en consommant temps et batterie. Deux paliers au plus (720p puis 540p),
  puis un refus net — une troisième passe coûterait plus qu'elle ne rapporte. La vidéo
  d'origine de l'utilisateur n'est jamais supprimée (`deleteOrigin: false`), et c'est la
  taille de la **copie** qui est annoncée au serveur, puisqu'elle est signée dans l'URL.

- Profil : consultation, grille de vidéos paginée, abonnement, blocage avec confirmation,
  réglages (nom, biographie, ville, mode économie) et changement d'avatar. L'abonnement
  bascule **avant** la réponse du serveur et revient en arrière si elle échoue ; bloquer,
  au contraire, **recharge tout** — le serveur supprime les abonnements des deux côtés et
  ferme l'accès aux vidéos, repeindre un bouton laisserait un écran qui ment. La grille
  n'affiche que des miniatures : neuf lecteurs vidéo dépenseraient les données de
  l'utilisateur sans qu'il ait rien demandé.

- Commentaires et partage : feuille de commentaires depuis le fil, réponses sur deux
  niveaux chargées **à la demande** (par `comment(id)`, pas en relisant toute la page),
  suppression par l'auteur du commentaire ou de la vidéo, compteur de la vidéo tenu à
  jour. Le like d'un commentaire **ne se retire pas** : le serveur n'offre ni
  `unlikeComment` ni `likedByMe`, l'application ne propose donc pas un geste qu'elle ne
  saurait pas défaire. Partage par la feuille du système (WhatsApp y figure) ; il est
  compté dès que le lien est demandé.
- Messages des fils vides : ils disent **pourquoi** le fil est vide. « Pour toi » n'affiche
  jamais ses propres vidéos, et renvoie vers le profil.

- Accueil conforme à la maquette : barre du bas à cinq entrées (Accueil, Rakiré, +,
  Alertes, Profil), onglets « Abonnements · Pour toi » soulignés de jaune, badge de qualité
  (« Éco · 240p » : la piste **réellement** lue, pas la valeur décorative de la maquette),
  colonne de droite (avatar et « + » d'abonnement, compteurs en « 12,4k », commentaires,
  WhatsApp, Défier), son de la vidéo, mots-dièse en jaune, barre d'avancement. Le fil
  **s'arrête** quand on change d'onglet — il continuerait sinon de jouer et de consommer
  des données derrière un autre écran ; un onglet n'est construit qu'à sa première visite.
  Le partage ouvre **WhatsApp directement**, et la feuille du système s'il est absent.
  « Défier » ouvre la feuille de défi (voir « Duels rakiré »).

- Notifications : onglet « Alertes » avec pastille du nombre de non-lues, boîte paginée,
  arrivée **en temps réel** par l'abonnement `notificationReceived` — premier usage réel
  du WebSocket. La pastille part du compteur du compte : aucun octet tant que l'onglet
  n'est pas ouvert. Le serveur ne sait marquer lues que toutes les notifications à la fois :
  ouvrir l'onglet les marque lues, en gardant leur surlignage le temps de la consultation.
  Une notification reçue deux fois (reconnexion) ne compte qu'une fois. Le texte arrive
  rédigé par le serveur, dans la langue de l'utilisateur. L'envoi push (FCM) reste à faire.

- Duels rakiré : onglet « Rakiré » (défis reçus, puis duels ouverts au vote), écran de
  duel d'après la maquette, défi depuis le bouton « Défier » du fil. **L'alliance est le
  titre ; chaque côté porte un @pseudo**, et le vote dit « Voter @pseudo » — jamais un nom
  de groupe par côté (§4.1). Relever un défi exige d'engager **sa propre vidéo** : le
  consentement est un acte, pas un bouton. Seules les vidéos publiques et publiées sont
  proposées, les autres seraient refusées par le serveur. Les participants ne voient pas
  de bouton de vote, ni celui qui a déjà voté. **Une seule vidéo joue à la fois** : la
  première lance la seconde à sa fin, puis la lecture s'arrête au lieu de boucler.
  Scores en direct par `duelScoreUpdated`, qui ne transporte que les compteurs — `myVote`
  dépend de qui regarde et est conservé localement. Un duel annulé, refusé ou expiré
  s'affiche d'une phrase neutre, sans motif. Sans alliance active, « Défier » explique
  que le catalogue attend le comité (R31). Les notifications de duel ouvrent le duel.

- Recherche (la loupe du fil) : comptes et mots-dièse. La requête ne part qu'après une
  **pause de frappe** et à partir de deux caractères — chercher à chaque lettre paierait
  trois requêtes pour n'en lire qu'une —, et une réponse arrivée après une nouvelle
  frappe est **ignorée** : sur un réseau lent, « aw » revient parfois après « awa ». Le
  serveur ne cherche pas les mots-dièse : l'onglet propose celui qu'on a tapé, sans
  prétendre en connaître d'autres. Les mots-dièse du fil sont cliquables.
- Toute liste de vidéos se lit comme un fil : `FeedController.depuis(source)` et
  `VideoPager` servent l'accueil, un mot-dièse, bientôt un son — mêmes likes, partages et
  abonnements. `GrilleDeVideos` montre des **miniatures, jamais des lecteurs**, et ouvre
  le plein écran sur la vidéo touchée avec le même contrôleur.

- Sons : page d'un son (titre, créateur, nombre de reprises, grille de ses vidéos), ouverte
  depuis la ligne du son dans le fil ou depuis l'onglet « Sons » de la recherche, qui montre
  les tendances tant que rien n'est tapé. « Écouter » lit **l'extrait audio seul**, et
  seulement à l'appui : rien ne se télécharge en ouvrant la page. Comptes et sons sont
  cherchés en parallèle — une seule attente, et un échec de l'un ne laisse pas l'écran en
  suspens. « Utiliser ce son » attend un enregistrement avec bande son imposée.

- Classements (« Top créateurs », depuis son propre profil) : ma ville ou le pays, semaine
  ou mois ; podium aux couleurs de la marque, ma ligne mise en évidence. Par défaut sa
  ville si elle est connue, le pays sinon. Le pays vient de la **ville** déclarée — le type
  `User` n'en expose pas —, avec le Burkina en repli (`AppConfig.paysParDefaut`). Un
  palmarès déjà lu n'est pas retéléchargé en basculant semaine / mois. Les villes
  proposées viennent du serveur (migration V8 : les chefs-lieux régionaux du Burkina).

- Préchargement hors-ligne (téléchargement et réglages) : **désactivé par défaut** —
  occuper l'espace d'un téléphone se demande —, proposé une fois par une invitation en
  Wi-Fi, réglé dans les réglages (désactivé, 50, 100, 200 Mo). Uniquement **app ouverte et
  en Wi-Fi**, et le Wi-Fi est revérifié **avant chaque morceau** : s'il disparaît, tout
  s'arrête, pas un octet sur les données mobiles. La piste la plus légère est téléchargée
  morceau par morceau puis **mise bout à bout en un seul fichier MPEG-TS** — le format se
  concatène sans réencodage, et le lecteur le lit comme un fichier local, plus sûrement
  qu'une playlist reconstituée. Écriture en `.part`, renommé une fois complet. Le lot est
  renouvelé au plus toutes les six heures ; l'ancien n'est supprimé qu'après le nouveau,
  et l'espace reste dans le budget même après une interruption. Se déconnecter efface les
  vidéos : elles avaient été choisies pour ce compte.

- Lecture hors-ligne : proposée quand le fil échoue faute de réseau, par l'icône
  « hors connexion » du fil (avec le nombre de vidéos disponibles) et dans les réglages.
  Habillage réduit — auteur, légende — : j'aime, commentaires et partage exigent le
  serveur, les montrer pour qu'ils échouent serait pire. Les visionnages sont **gardés sur
  le téléphone** et remontés au retour du réseau, marqués `offline` — à l'inverse du fil,
  où un visionnage perdu ne vaut pas une file persistante : ici, **tous** seraient perdus.
  Envoi par lots de 200, abandon au-delà de trente jours (le serveur les refuse), accès à
  la file sérialisés pour qu'un visionnage signalé pendant un envoi ne soit pas effacé.

- Refus d'une vidéo : la **durée est vérifiée au choix de la vidéo**, galerie comprise,
  avant tout envoi — même maximum que le serveur (3 min). Le suivi du traitement passe par
  `videoStatusChanged` et affiche le **motif** du refus (`VideoUploadRules.motifDeRefus`,
  depuis le code du serveur). Un suivi interrompu ne vaut **jamais** publication : l'écran
  dit « en préparation », et où la retrouver. Sur son propre profil, les vidéos portent un
  badge « En préparation » ou « Refusée » ; toucher une vidéo refusée en donne le motif, et
  le plein écran ne reprend que les vidéos publiées.

- Signalement (règle 4.6) : vidéos (drapeau discret sous « Défier »), commentaires,
  comptes (menu du profil), sons et duels. Motifs dans un ordre voulu : la **mise en danger
  d'un enfant en premier**, traitée en priorité par le serveur, avec un avertissement ;
  harcèlement et haine ensuite, là où la rakiré peut déraper (taquinerie hors d'un duel
  accepté). La feuille dit, avant l'envoi, que la personne visée ne saura pas qui l'a
  signalée et qu'un humain examinera le cas. Pas de bouton sur ses propres contenus.

- Messagerie (texte) : l'onglet « Alertes » devient une boîte de réception à deux volets,
  « Notifications · Messages » — la barre du bas est pleine. Les conversations ne se
  chargent qu'à l'ouverture du volet ; seul l'abonnement `messageReceived` vit toute la
  session, et distribue chaque message à la conversation ouverte, qui le marque lu
  aussitôt. Un message envoyé s'affiche **tout de suite**, « Envoi… », puis prend son
  identifiant serveur ; un échec se voit sur le message, avec « Réessayer ». La
  conversation est désignée par **l'autre personne**, pas par son identifiant : elle peut
  ne pas exister encore, et naît au premier message. Un refus du serveur
  (`MESSAGING_NOT_ALLOWED`) ferme la saisie par une phrase **neutre**, sans motif — comme
  le bouton « Message » des profils, absent quand `canMessage` est faux : un blocage ne doit
  pas se deviner. « Qui peut m'écrire » dans les réglages. Les conversations en sourdine
  ne comptent pas dans la pastille.

- Messagerie (pièces jointes) : **partage de vidéo** par « Envoyer à un ami » — le menu
  « ⋯ » du fil remplace le drapeau, qu'il reprend (« Signaler »), sans allonger la
  colonne ; conversations récentes d'abord, puis recherche. **Photos** réduites sur le
  téléphone (1600 px, qualité 80), déposées directement sur le stockage par lien signé,
  montrées aussitôt depuis le téléphone pendant l'envoi ; le serveur en vérifie le format
  réel et ne les sert que par URL signée (bucket privé, R32). Les messages vocaux sont
  reportés : enregistrement audio, dépendance et permission micro.

- Événements (icône calendrier en haut du fil) : événements à venir d'une ville (la sienne
  par défaut), fiche — affiche, date, lieu, organisateur, tarifs et places restantes,
  vidéos de promotion, partage WhatsApp —, création **en brouillon** avec affiche
  facultative et 1 à 10 tarifs, publication et annulation confirmées (sans retour), « Mes
  événements ». Montants en francs CFA, **entiers** (`montantXof`), jamais de décimales. Le
  bouton « Acheter » est présent mais grisé, avec son explication : l'achat attend un
  opérateur Mobile Money (R37, R38 du serveur). `ListeController<T>` sert désormais toute
  liste paginée simple.

- Modération (bouclier dans son profil, **visible des seuls modérateurs** ; le serveur
  revérifie le rôle en base à chaque action) :
  - **Signalements** : file dans l'ordre du serveur, la mise en danger d'un enfant en tête
    et en rouge ; motif, nombre de signalements, pré-tri de l'IA (un avis, jamais une
    décision). La fiche montre **ce qui a été signalé** (`Report.preview`) — vidéo lisible
    même masquée, texte, photo, auteur — et, pour un message privé, **ce message seul**.
    Décisions confirmées ; suspendre et bannir exigent un **motif** (imposé aussi par le
    serveur). Un duel n'offre pas de sanction : deux personnes, le serveur ne choisirait
    pas. Rappel des codes de la rakiré sur les duels, le harcèlement et la haine.
  - **Alliances** (R31) : tout le catalogue (`allianceCatalog`), en attente d'abord ;
    création **toujours inactive**, sources obligatoires, groupes typés ; activation,
    suspension motivée à effet immédiat ; journal ; propositions de la communauté,
    qu'on retient ou écarte — retenir ne crée rien.
  - Les signalements **détectés automatiquement** à la publication (R42 du serveur, désactivé
    par défaut) portent un badge et un encart : un avis de l'analyseur, jamais une décision.

- Portefeuille (profil → icône portefeuille) : pièces et gains, historique tiré du grand
  livre, achat de pièces et retrait des gains. L'achat se conclut **plus tard**, quand le
  payeur valide sur son téléphone : l'écran le guette par l'abonnement temps réel **et** par
  une relecture régulière — une socket tombe vite sur un réseau mobile, et un achat payé ne
  doit jamais rester affiché « en attente ». Le retrait confirme le numéro avant d'envoyer :
  un versement parti ne se rattrape pas. En local, l'opérateur simulé du serveur valide
  tout seul (un numéro finissant par 99 simule un refus).
- Cadeaux : bouton « Cadeau » sous les vidéos des autres, cadeau **de réconciliation**
  entre les deux participants d'un duel (catégorie `RAKIRE`, la noix de kola). Icônes
  **embarquées** (emoji choisi par le `code` du cadeau) : rien à télécharger à l'ouverture
  du catalogue ; un cadeau ajouté après cette version retombe sur son image. Animation
  légère par-dessus l'écran (`jouerLeCadeau`), réutilisée par les directs. Solde affiché,
  « Recharger » ouvre l'achat de pièces. Dépenser exige 18 ans, vérifié par le serveur.
- Directs (icône « Directs » en haut du fil) : liste des directs dont l'image circule,
  lecture HLS avec reprise calme si le flux tarde ou se coupe, chat par-dessus l'image
  (derniers messages seulement), cadeaux animés pour tous, compteur de spectateurs,
  signalement. **L'abonnement à l'activité est la présence** : il vit le temps de l'écran,
  et le compteur baisse dès qu'on s'en va. Pour les comptes `liveEnabled` : diffusion
  depuis le téléphone par **notre propre passerelle native sur RootEncoder** (Apache 2.0,
  Kotlin pur ; `android/.../diffusion/Diffusion.kt`, `lib/features/live/data/diffusion.dart`),
  RTMP, **480p à 900 kbit/s**, débit adapté au réseau en cours de route — le
  serveur relaie le flux tel quel, c'est donc aussi ce que paient les spectateurs (~7 Mo
  par minute, affiché). Reconnexion automatique pendant le délai de grâce du serveur ;
  quitter l'écran termine le direct ; appui long sur un message pour bannir son auteur.
  `apivideo_live_stream` a été **écarté** : ses bibliothèques natives, alignées sur 4 Ko,
  seraient refusées par Google Play (pages de 16 Ko), et il échouait au démarrage sur une
  tablette MediaTek. **Toute bibliothèque native ajoutée doit être alignée sur 16 Ko** —
  vérifier dans l'APK avant de l'adopter. Android seulement pour diffuser ; iOS viendra.
  La caméra reste **facultative** dans le manifeste : seul l'hôte d'un direct en a besoin.
- Push FCM, **sans `google-services.json`** ni plugin Gradle : Firebase démarre avec quatre
  valeurs publiques passées par `--dart-define` (`FCM_API_KEY`, `FCM_APP_ID`,
  `FCM_SENDER_ID`, `FCM_PROJECT_ID`) ; sans elles, l'application se construit et tourne,
  sans push. À la connexion : permission (Android 13+), jeton envoyé au serveur, et à
  chaque renouvellement. **Le jeton suit le compte, pas le téléphone** : la déconnexion
  retire l'appareil côté serveur *avant* de fermer la session, et une session perdue
  autrement détruit le jeton sur le téléphone — sur un téléphone partagé, le compte
  précédent ne reçoit plus rien (`test/push`). Application ouverte : bandeau « Voir ».
  Toucher une notification ouvre le duel concerné, sinon les alertes. iOS demandera en
  plus une clé APNs dans Firebase.
- Langues : tous les écrans passent par `gen-l10n` (français de référence, mooré et
  dioula choisis dans Réglages, en français tant qu'ils ne sont pas traduits). Dates
  relatives, jours et mois suivent la langue. Tableur d'échange pour les traducteurs.

À faire (ordre indicatif) :
1. Essayer le push contre un vrai projet Firebase (R35 du serveur) : le créer, puis
   lancer avec les `--dart-define` FCM_… (voir `lib/features/push/data/messagerie.dart`)
2. Faire traduire les ~530 textes en mooré et en dioula par des locuteurs (tableur
   `tool/traductions.dart`) ; l'application est prête, seules les traductions manquent

Bloqué par le serveur, et hors périmètre tant que ce n'est pas levé :
- **Lives** : aucun serveur de diffusion branché (R33 du backend)
- **Paiements, cadeaux, billetterie, retraits** : aucun opérateur Mobile Money (R38)
- **Duels rakiré en production** : le catalogue des alliances est vide tant que le comité
  ne l'a pas saisi (R31). En local, une alliance **fictive** (« Groupe test A – Groupe
  test B ») permet de tester ; aucune alliance réelle n'est saisie par le code.

---

## 7. Manière de travailler

- Avant une tâche importante, propose un plan court et attends validation.
- Petites modifications cohérentes, faciles à relire ; pas de refactorisation non demandée.
- Ajoute des tests pour la logique sensible.
- Si une demande contredit une règle de ce fichier ou de celui du backend, dis-le clairement
  avant d'agir.
- Mets à jour la section « État d'avancement » quand une étape est terminée.
