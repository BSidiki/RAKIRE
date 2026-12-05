# CLAUDE.md — Rakiré, plateforme de vidéos courtes

Ce fichier est lu au début de chaque session. Il contient la vision du produit et les
règles non négociables. En cas de doute entre une demande et ce fichier, signale le
conflit au lieu de trancher seul.

Langue : réponds en **français**. Code, noms de classes et commits en anglais ;
commentaires, messages d'erreur utilisateur et documentation en français.

---

## 1. Vision produit

Plateforme de vidéos courtes (type TikTok) centrée sur le **divertissement local** pour
l'Afrique de l'Ouest, en commençant par le **Burkina Faso**.

Ce qui nous différencie de TikTok :
- **La rakiré (parenté à plaisanterie)** est l'identité de la plateforme : duels de
  taquineries entre alliances reconnues, cadeaux « de réconciliation ».
- **Les créateurs locaux sont payés** : cadeaux virtuels achetés et retirés en Mobile Money.
- **Contenu local en priorité** : humour, musique, danse, langues nationales
  (mooré, dioula…), sous-titres traduits automatiquement.
- **Économie de data** : qualités 240p/480p/720p, mode économie, préchargement hors-ligne en Wi-Fi.
- **Classements par ville et par pays**, billetterie d'événements payée en Mobile Money.

Public : jeunes et grand public, majoritairement sur Android, avec des connexions lentes
et chères. Toute fonctionnalité doit rester légère en données.

---

## 2. Stack et commandes

- Java 21, Spring Boot 3.5, Maven, package racine `com.rakire`, classe principale
  `RakireApplication`
- PostgreSQL 13+, migrations **Flyway** (`src/main/resources/db/migration`)
- API **GraphQL** (Spring for GraphQL), schéma dans `src/main/resources/graphql/*.graphqls`
- Spring Security + JWT (resource server), Lombok
- Stockage objet compatible S3 : **Cloudflare R2** en production, **SeaweedFS** en local
  (`docker compose up -d`). Jamais MinIO. SDK AWS v2, configuration par propriétés
  uniquement : changer de fournisseur ne doit toucher aucun code.
- **ffmpeg / ffprobe** pour le transcodage, invoqués comme processus externes. Chemins
  configurables (`app.media.ffmpeg-path`) : l'image de production les installe, un poste de
  développement peut les avoir ailleurs.
- **Redis** (`docker compose up -d`) : compteurs de débit partagés, diffusion des
  notifications, mémoire des vidéos vues. Tout passe par `app.redis.enabled` ; à faux,
  l'application retombe sur des implémentations en mémoire, correctes sur **une seule
  instance** et fausses au-delà (R14, R25, R26).
- **MediaMTX** (`docker compose up -d`) : serveur de diffusion des directs, RTMP en
  entrée, HLS en sortie. Il demande au serveur Rakiré l'autorisation de publier et le
  prévient du début et de la fin de chaque flux (`/api/live/hooks/*`, secret partagé).
- **LiveKit** (`docker compose up -d`, `docker/livekit.yaml`) : conférence en temps réel des
  salons rakiré — deux hôtes et un modérateur qui se parlent, des spectateurs qui reçoivent.
  Les jetons d'accès sont signés par le serveur Rakiré (`LiveKitTokens`) et portent les
  droits du rôle : c'est LiveKit qui les applique.
- À venir : CDN, app mobile Flutter

Commandes :
- Compiler : `mvn compile`
- Lancer en local : `mvn spring-boot:run -Dspring-boot.run.profiles=dev`
- Tests : `mvn test`
- Interface de test : http://localhost:8080/graphiql (si `GRAPHIQL_ENABLED=true`)

Après chaque modification de code, **compile** et corrige les erreurs avant de rendre la main.

---

## 3. Organisation du code

- `domain/<module>/` : entités JPA (user, video, sound, rakire, live, messaging,
  notification, ranking, moderation, monetization, event, auth, common)
- `domain/enums/` : enums, identiques aux types ENUM PostgreSQL
- `repository/` : dépôts Spring Data
- `service/`, `auth/` : logique métier
- `graphql/` : contrôleurs GraphQL (`@QueryMapping`, `@MutationMapping`, `@SchemaMapping`)
- `security/` : JWT, configuration Spring Security, jetons
- `error/` : `ApiException`, `ErrorCode`, résolveur d'erreurs GraphQL
- `config/` : scalaires GraphQL (`DateTime`, `Date`, `Long`)

---

## 4. Règles non négociables

### 4.1 Données personnelles et rakiré
- **Ne jamais stocker l'ethnie, la religion ou l'appartenance d'un utilisateur**, ni la
  demander, même en option cachée. Un duel rakiré référence une **alliance**, jamais
  l'appartenance des participants.
  **Seule exception, décidée le 2026-09-28 : le camp d'un salon rakiré.** En entrant dans
  un salon, chacun peut dire de quel côté de l'alliance il se range **pour ce salon** —
  comme on lève la main dans une foule. Ce choix est **facultatif** (« juste écouter »
  toujours proposé), **affiché dans le salon le temps du direct seulement**, et **jamais
  enregistré** : ni en base, ni dans les journaux, ni sur le profil, ni rattaché au compte
  après le salon. Aucun historique, aucune statistique par personne. Tout ce qui
  conserverait ce choix au-delà du salon retombe sous l'interdiction ci-dessus. Avis de la
  CIL requis avant la mise en production (R46).
- Le **catalogue des alliances** est une donnée culturelle, tenue par des modérateurs
  locaux : groupes typés (`ETHNIE`, `PATRONYME`, `LOCALITE`), sources obligatoires,
  sujets interdits publics, journal en ajout seul. Une alliance **naît inactive** et le
  reste jusqu'à validation ; une proposition de la communauté n'est **jamais publiée
  automatiquement**. **Aucune liste en dur dans le code** : elle est saisie par le comité
  (R31). Le catalogue qualifie des groupes, jamais des personnes — personne n'y est
  rattaché.
- Suspendre une alliance a un **effet immédiat** : duels en attente annulés, duels en cours
  masqués et vote fermé, message **neutre** aux participants — ni motif ni nom de groupe,
  la décision porte sur un catalogue et non sur des personnes.
- Un duel n'existe que si **les deux parties l'acceptent** (consentement). Une taquinerie
  publique hors duel accepté, ou visant un groupe non allié, est traitée comme du contenu
  offensant.
- Le type GraphQL public `User` n'expose **jamais** le téléphone ni la date de naissance :
  ces champs ne sont que dans `Me`.
- Âge minimum : 13 ans à l'inscription. Messagerie, lives et paiements ont des
  restrictions d'âge supplémentaires, vérifiées côté serveur.

### 4.2 Base de données
- Le schéma n'évolue **que** par une nouvelle migration Flyway `V<n>__description.sql`.
  **Ne jamais modifier une migration déjà appliquée** (V1, V2…) ; Hibernate est en
  `ddl-auto: none`.
- Toute nouvelle colonne NOT NULL a une valeur par défaut, en SQL **et** dans l'entité Java.
- Les compteurs (vues, likes…) sont dénormalisés ; pas de `COUNT(*)` dans le fil.
- `view_events` est partitionnée par mois, sans clé primaire : elle n'est pas mappée en JPA,
  on y écrit par lots via `ViewEventRecorder` (JdbcTemplate).
- `open-in-view` est désactivé : dans les `@SchemaMapping`, ne pas naviguer dans des relations
  lazy ; recharger explicitement via un dépôt.

### 4.3 Argent (pièces, gains, billets)
- Montants en **XOF**, type `long` / `BIGINT`. Jamais de `double` ni de `float`.
- Tout mouvement d'argent suit le modèle de `GiftService` : **verrou** sur les portefeuilles
  (dans un ordre fixe par UUID), mise à jour des soldes **et** écritures dans
  `ledger_entries`, dans **une seule transaction**.
- `ledger_entries` est en ajout seul : jamais de mise à jour ni de suppression.
- Les paiements Mobile Money sont idempotents grâce à `external_ref` unique. Les callbacks
  des opérateurs arriveront sur un endpoint REST dédié, pas en GraphQL.

### 4.4 Sécurité
- Les secrets (`JWT_SECRET`, `OTP_PEPPER`, mots de passe) ne sont **jamais** commités ni
  écrits en dur. `.env` et `application-dev.yml` sont dans `.gitignore`.
- Codes OTP stockés hachés (HMAC + pepper), jetons de rafraîchissement stockés hachés
  (SHA-256), clé de diffusion des lives stockée hachée et montrée une seule fois.
- Comparaisons de secrets en temps constant (`Hashing.constantTimeEquals`).
- Hors profil `dev`, aucun code OTP ne doit apparaître dans les logs.
- Contrôle d'accès opération par opération avec `@PreAuthorize` ; l'endpoint `/graphql`
  est ouvert au niveau HTTP car certaines opérations sont publiques.
- **Exception : les abonnements (`@SubscriptionMapping`) n'utilisent pas `@PreAuthorize`.**
  Sur WebSocket, `SecurityContextHolder` est alimenté par le contexte du handshake HTTP,
  où aucun jeton ne circule : `@PreAuthorize` y refuserait tout, même authentifié.
  Toute méthode `@SubscriptionMapping` doit donc **commencer par un appel à
  `SubscriptionAuthorizer`** — `requireUser(jwt)`, `requireRole(jwt, ...)`, ou
  `publicAccess()` pour déclarer explicitement un abonnement public. Aucune exception :
  `SubscriptionAuthorizationRuleTest` lit le bytecode et fait échouer la construction si
  un abonnement oublie cet appel. Voir R12 dans `docs/RISQUES.md`.
- Opérations sensibles (paiements, retraits, modération) : revérifier le statut du compte
  en base, le JWT pouvant rester valide jusqu'à 15 minutes après un bannissement.

### 4.5 Stockage des fichiers
- **Deux buckets, jamais confondus** : `rakire-uploads` est **privé** et ne reçoit que du
  brut envoyé par l'app ; `rakire-media` est **public via le CDN** et ne doit contenir que
  des fichiers traités et validés. Un fichier brut n'est jamais servi au public.
- **Les clés d'objet sont générées par le serveur**, jamais par le client :
  `uploads/{userId}/{usage}/{uuid}`. L'identifiant du propriétaire est dans la clé, ce qui
  rend la vérification d'appartenance immédiate. Un client ne peut référencer que ses
  propres clés.
- Toute clé reçue du client est revérifiée auprès du stockage : existence, appartenance,
  **taille réelle** — jamais celle annoncée (`UploadService.verifyOwnedObject`).
- Le `Content-Type` déclaré par le client ne prouve rien. La vérification du format réel
  passe par `MediaValidator` ; tant qu'elle se limite à la taille, **rien n'est recopié du
  bucket privé vers le bucket public** (R18).
- Les identifiants du stockage ne sont jamais écrits en dur : `application-dev.yml` en
  local, variables d'environnement en production.

### 4.6 Modération
- Chaque contenu (vidéo, commentaire, message, son, live) doit pouvoir être signalé.
- L'IA assiste la modération mais un humain tranche les cas contestés ; la rakiré est
  modérée par des modérateurs locaux qui connaissent les codes.
- Les signalements `CHILD_SAFETY` sont traités en priorité.
- Les appels aux API d'IA partent **toujours du backend**, jamais de l'app mobile.

---

## 5. Conventions

### Code Java
- Entités : Lombok `@Getter @Setter @NoArgsConstructor`, jamais `@Data`.
- Enums PostgreSQL : `@Enumerated(EnumType.STRING)` + `@JdbcType(PostgreSQLEnumJdbcType.class)`.
- Les règles métier vivent dans les entités quand c'est possible (ex. `RakireDuel.accept()`,
  `Wallet.debitCoins()`), les services orchestrent.
- Injection par constructeur, pas de `@Autowired` sur les champs.
- **Une méthode `@Transactional` n'est jamais appelée depuis sa propre classe.** Spring
  applique la transaction dans un proxy : un appel interne le contourne, l'annotation
  devient décorative et la méthode s'exécute sans transaction — silencieusement si elle ne
  fait que lire, sur « No EntityManager with actual transaction available » sinon, ou pire,
  en n'écrivant simplement rien. Un job planifié met donc ses étapes dans un bean séparé
  (`XxxSteps`), qu'il appelle ; quand c'est le travail qui porte les dépendances et la
  boucle qui est courte, on extrait la boucle à la place (`VideoProcessingScheduler`).
  `ScheduledJobsTest` exécute réellement toutes les tâches `@Scheduled` du contexte et
  échoue si l'une d'elles ne passe pas son premier tour.

### GraphQL
- Pagination par curseur partout : arguments `(first, after)`, réponse
  `XxxPage { items, nextCursor, hasMore }`, `first` plafonné à 50 côté serveur.
- Les fichiers binaires ne passent jamais par GraphQL : URL présignée (`UploadTicket`),
  puis mutation de création avec `objectKey`.
- Toute modification du schéma doit rester compatible avec les clients déjà publiés
  (ajouter des champs, ne pas en supprimer ni en renommer sans migration planifiée).
- **Tout champ dont la valeur dépend du visiteur connecté passe par un `DataLoader`**
  (`isFollowedByMe`, `canMessage`, plus tard `likedByMe`…). Résolu profil par profil, il
  ajoute une requête par élément de la page. `UserFieldsBatchingTest` compte les requêtes
  SQL et échoue si leur nombre croît avec la taille de la page (R6).
- **Aucune relation paresseuse n'est laissée au résolveur par défaut de GraphQL.** Il lit
  le champ de l'entité après la fermeture de la transaction (`open-in-view` désactivé) :
  un `@ManyToOne` paresseux y échoue sur `LazyInitializationException`. Le défaut a frappé
  l'auteur des vidéos, celui des commentaires, puis le son des vidéos, sans qu'aucun test de
  service le voie — ils lisent dans la transaction. Toute relation vers un seul objet passe
  donc par un `@BatchMapping` de `RelationBatchController`, qui la recharge par lot, ou par
  un `DataLoader`. **Un résolveur qui renvoie la relation telle quelle
  (`return video.getAuthor()`) ne vaut pas mieux qu'aucun** : il suppose que la requête
  d'origine l'a chargée, vrai dans les fils et faux ailleurs — c'est ce qui a cassé
  `likeVideo`. `LazyRelationsRuleTest` confronte le schéma au métamodèle JPA et fait échouer
  la construction si une relation n'est pas rechargée ; une relation exposée sous un autre
  nom que celui de l'entité doit être ajoutée à sa table `RENOMMEES`.

### Erreurs
- Erreur métier = `throw new ApiException(ErrorCode.X, "message en français")`.
- Le client s'appuie sur `extensions.code`, jamais sur le texte du message.
- Nouveau cas d'erreur = nouvelle valeur dans `ErrorCode`, avec son `ErrorType`.
- Aucune trace technique ni détail interne dans les messages renvoyés au client.

---

## 6. État d'avancement

Risques connus, dette technique et incohérences relevées : voir **`docs/RISQUES.md`**
(R1 à R46, avec gravité, statut et correctif proposé). Consulte ce fichier avant de
commencer une étape et tiens-le à jour en même temps que cette section.

Fait :
- Schéma PostgreSQL complet (V1) et authentification (V2)
- Entités JPA, dépôts, schéma GraphQL de tous les modules
- Authentification : OTP par SMS, JWT (15 min), jetons de rafraîchissement avec rotation (30 j)
- Requête `me` et champs de base de `User` (`avatarUrl`, `city`)
- Limitation du débit par IP sur `requestOtp` / `verifyOtp`, destinations SMS restreintes
  par pays et budget global d'envoi. Compteurs **en mémoire, donc par instance** : passer
  à Redis avant toute mise à l'échelle (R14).
- Envoi de SMS derrière l'interface `SmsSender`, une implémentation par profil :
  `dev` (journaux), `twilio` (vrai envoi), sinon échec volontaire. Brancher l'opérateur
  local = ajouter une classe, rien d'autre.
- Module utilisateurs : profils, recherche, abonnements, blocages, `isFollowedByMe`,
  `followsMe`, `canMessage`, pagination par curseur, chargement par lots (R6 traité).
  Bloquer supprime les abonnements dans les deux sens ; en dessous de
  `app.auth.min-messaging-age` (16 ans), la messagerie est limitée aux abonnements mutuels.
  `requestAvatarUpload` et `deleteMyAccount` restent à faire.
- Abonnements WebSocket sur `/graphql-ws` : jeton JWT dans `connection_init`, statut du
  compte revérifié en base à l'ouverture puis à chaque abonnement. Le contrôle d'accès y
  passe par `SubscriptionAuthorizer`, **pas** par `@PreAuthorize`, inopérant sur ce
  transport (R12). `notificationReceived` est implémenté en version **mono-instance**
  (diffusion en mémoire via `NotificationPublisher`) ; à basculer sur Redis Pub/Sub.

- Interactions : likes (vidéos et commentaires), commentaires sur deux niveaux avec
  suppression logique, partages, enregistrement des visionnages par lots. Tous les
  compteurs sont dénormalisés ; les likes sont idempotents (`ON CONFLICT DO NOTHING`),
  le partage ne l'est pas à dessein. Les partitions de `view_events` sont créées six mois
  à l'avance par `ViewPartitionJob`, pour que R7 ne se reproduise pas.
- Fils : `forYouFeed`, `followingFeed`, `videosByHashtag`, `offlineBundle`. Le classement
  « Pour toi » combine récence, engagement et bonus « même ville », en excluant les auteurs
  bloqués et ses propres vidéos. **L'instant de référence est figé dans le curseur** :
  calculé à chaque page, il ferait réapparaître la dernière vidéo de la page précédente.
  Le lot hors-ligne remplit un budget d'octets avec la qualité la plus légère et écarte
  les vidéos dont la taille est inconnue.
- Redis : compteurs de débit partagés entre instances (R14), notifications diffusées par
  Pub/Sub (R26), score du fil matérialisé et indexé (R24, migration V6), mémoire des
  vidéos vues (R25). Chaque fonctionnalité existe en deux versions, mémoire et Redis,
  derrière la même interface ; `app.redis.enabled` tranche au démarrage, et aucun service
  métier ne sait laquelle il utilise. Si Redis tombe, les compteurs de débit et les
  notifications se replient sur la version mémoire plutôt que de s'ouvrir ou de bloquer.
- Démarrage à froid du fil (R27) : une **prime de fraîcheur** au numérateur du score
  (`app.feed.freshness-bonus`). Sans elle, une vidéo neuve a tous ses compteurs à zéro,
  donc un score nul, et n'entre jamais dans le fil — seul ce qui a déjà été vu ailleurs y
  serait visible. Elle s'efface au même rythme que le reste. C'est le seul réglage qui
  décide de la visibilité d'un créateur sans audience : à revoir sur de vrais chiffres.

- Notifications : `NotificationService` écrit puis diffuse, **après validation de la
  transaction** — une autre instance recharge la ligne en base pour la distribuer et ne la
  trouverait pas encore autrement. Boîte de réception paginée, tout marquer lu, préférences
  par catégorie, jetons d'appareil. Le **texte n'est pas stocké** : il est composé à la
  lecture depuis `messages*.properties`, dans la langue du destinataire — ajouter le mooré
  ou le dioula sera un fichier, pas une ligne de code. Branché sur les actions existantes :
  nouvel abonné, like, commentaire, réponse. L'**envoi push** lui-même (FCM) reste à faire :
  seuls les jetons sont conservés.

- Sons réutilisables : la bande son de chaque vidéo **publique** est extraite au
  transcodage et devient un `Sound` réutilisable, rattaché à sa vidéo d'origine. Rien n'est
  extrait d'une vidéo privée — le contenu fuirait par son audio (R30) — ni d'une vidéo qui
  reprend déjà le son d'autrui. Tendances, recherche par préfixe, renommage réservé au
  propriétaire et aux seuls sons originaux. `useCount` est dénormalisé, ajusté à la reprise
  et au retrait d'une vidéo, et ne descend jamais sous zéro.

- Duels rakiré : défi, consentement, vote, clôture. Un duel naît **en attente** et
  n'existe qu'une fois accepté par l'adversaire, qui doit fournir sa propre vidéo de
  réponse ; l'absence de réponse expire l'invitation, elle ne vaut jamais accord (règle
  4.1). Un seul défi en attente à la fois vers la même personne, sinon le consentement
  exigé se retournerait en moyen de harcèlement. Les vidéos engagées doivent être
  publiques. Un seul vote par personne, tenu par la clé primaire ; les participants ne
  votent pas ; l'égalité ne désigne aucun gagnant. `RakireDuelJob` expire les invitations
  et clôture les votes. L'abonnement `duelScoreUpdated` est **public** et traverse les
  instances par Redis. **Le catalogue des alliances est vide** et doit être établi par des
  modérateurs locaux avant tout lancement (R31).

- Messagerie : conversations à deux, créées au premier message. Le droit d'écrire est
  revérifié **à chaque message** par `MessagingPolicy` — une conversation ouverte ne donne
  pas un droit acquis, un blocage ou un changement de préférence prend effet aussitôt. Une
  clé de paire unique garantit une seule conversation par couple. Le compteur de non-lus
  ignore ses propres messages, la sourdine est propre à chaque participant, et un tiers
  reçoit le même code qu'une conversation inexistante. `messageReceived` déduit le
  destinataire du jeton, jamais d'un argument. Les pièces jointes sont servies par une
  **URL signée** sur le bucket privé, révocable, et non par le CDN public (R32).
  La liste des conversations se charge **par lots** — cinq requêtes par page, quelle que
  soit sa taille, non-lus regroupés compris (R44, `ConversationListBatchingTest`).

- Lives : ouverture réservée aux comptes `liveEnabled` ayant `app.auth.min-live-age`
  (18 ans) — un direct ne se rattrape pas. La clé de diffusion n'est montrée **qu'une
  fois** et n'est conservée que hachée. Chat non persisté, diffusé aux spectateurs ;
  bannissement du salon réservé à l'hôte ; comptage des spectateurs par les abonnements
  eux-mêmes, avec mémorisation du pic. `liveActivity` est **public**.
  **Diffusion par MediaMTX** (R33, V10) : une adresse RTMP par direct, la clé passée à part
  et vérifiée par le serveur à chaque publication ; le direct n'est lisible et listé qu'une
  fois son image arrivée ; une coupure plus courte que `app.live.signal-grace` (60 s) ne le
  termine pas, au-delà `LiveSignalJob` le clôt — comme un direct resté sans image.
  Essayé de bout en bout en local ; reste à le déployer (R33). Les cadeaux offerts pendant
  un direct sont annoncés dans son activité (R34).

- Notifications push : interface `PushSender`, une implémentation par fournisseur, sur le
  modèle de `SmsSender`. Différence assumée : un push manqué ne casse **rien** — sans
  fournisseur, `NoPushSender` se tait, là où `UnconfiguredSmsSender` échoue volontairement.
  `FcmPushSender` (profil `fcm`) appelle FCM HTTP v1 ; seul le jeton d'accès passe par la
  bibliothèque Google, l'envoi est un POST ordinaire. Les jetons refusés **définitivement**
  sont oubliés, jamais ceux d'un échec passager. Le push suit l'application : une catégorie
  coupée dans la boîte ne produit pas de push non plus. Jamais essayé contre un vrai
  Firebase (R35).

- Classements par ville et par pays, semaine et mois, calculés par `RankingJob` une fois
  par heure. Le score agrège les **tables d'événements datées** — vues, likes, commentaires
  — car les compteurs dénormalisés des vidéos sont cumulatifs et ne savent pas découper le
  temps. Une ville classe sur la **ville de publication de la vidéo** (`videos.city_id`,
  son sens depuis V1), un pays sur celui déclaré par le créateur. Chaque recalcul efface
  puis réinsère la période, sinon les créateurs sortis du palmarès y resteraient figés.
  Les cadeaux sont volontairement exclus : ils rendraient le classement achetable (R36).

- Événements et billetterie : création en **brouillon** — l'organisateur relit ses tarifs
  avant que quiconque puisse acheter —, publication, annulation. La liste publique d'une
  ville ne montre que les événements publiés et à venir. Un billet ne se valide **qu'une
  fois**, et seulement par l'organisateur de l'événement concerné. Annuler invalide les
  billets vendus, pour que personne n'entre avec le billet d'un événement annulé.
  Nouvel usage d'envoi `EVENT_COVER` et mutation `requestEventCoverUpload` (ajout
  compatible). **L'achat n'existe pas** : un billet exige un paiement (R37).
  L'affiche est **publiée** comme l'avatar — format réel vérifié, copie dans le bucket
  public — : garder la clé du brut donnait une adresse publique vers le bucket privé, donc
  une affiche jamais affichée. Un brouillon n'est visible que de son organisateur, qui
  retrouve tous ses événements par `myEvents`.

- Paiements entrants Mobile Money : achat de pièces et de billets. En **deux temps**,
  comme travaillent les opérateurs — on lance, l'utilisateur valide sur son téléphone,
  l'opérateur rappelle. Rien n'est crédité avant ce rappel. Les places sont réservées
  **dès le lancement**, sous verrou : sinon deux acheteurs partiraient sur la dernière et
  le second échouerait après avoir payé. Le callback arrive sur un endpoint REST
  (règle 4.3), protégé par un secret partagé comparé en temps constant, **idempotent** par
  `external_ref` — un opérateur rejoue ses appels, et un rejeu ne doit jamais créditer deux
  fois. `PaymentExpiryJob` rend les places des tentatives abandonnées. Aucun opérateur
  n'est branché (R38).
  **En profil `dev`, un opérateur simulé** (`DevMobileMoneyGateway`) rappelle tout seul,
  quelques secondes après, par le vrai callback HTTP et avec le secret — l'essai traverse
  la même porte qu'en production ; un numéro finissant par `99` simule un refus.
  **Catalogue de départ** (V11) : 1 pièce = 1 F CFA, lots de 200 à 5 000 F, +5 % et +10 %
  sur les deux plus gros ; dix cadeaux au thème local — sans rien d'ethnique ni d'alcoolisé
  —, dont deux « de réconciliation » (catégorie `RAKIRE`) ; **60 %** du prix d'un cadeau
  revient au créateur. Un lot ou un cadeau se retire en le désactivant, jamais en le
  supprimant.
  **Dépenser exige 18 ans** (`app.auth.min-spending-age`, erreur `AGE_RESTRICTED`) : acheter
  des pièces, offrir des cadeaux. Offrir relit les deux comptes en base, refuse entre
  comptes qui se bloquent, et rapproche le contexte du destinataire — sa vidéo, son direct,
  son duel — sans quoi un cadeau s'annoncerait dans le direct d'un autre (R45).

- Retraits et remboursements : le sens où **l'argent quitte la plateforme**, et le seul
  endroit où une erreur ne se rattrape pas par une écriture inverse. Les gains sont
  **débités dès la demande**, pas au versement — sinon trois retraits du même solde
  partiraient avant que le premier n'aboutisse. Un versement raté **rend** la somme par une
  écriture au grand livre, jamais en effaçant la précédente. Le passage en traitement
  précède l'appel à l'opérateur : mieux vaut un versement bloqué (R40) qu'un versement
  double. Statut du compte relu en base, âge minimum, montant minimum. L'annulation d'un
  événement rembourse par paiement, exempté du minimum.

- Modération : signalement ouvert à tout compte, sur tous les contenus ; file priorisée
  **CHILD_SAFETY d'abord**, puis par ancienneté ; décisions réservées aux modérateurs, avec
  leur auteur consigné dans `moderation_results`. Rien n'est effacé — masqué ou retiré, les
  signalements y font référence. Trancher une fois clôt tous les signalements de la même
  cible. L'auteur d'un signalement n'est **jamais** exposé. L'analyse automatique
  (`ContentModerator`, OpenAI avec la clé de la transcription) ne fait que **pré-trier la
  file** : elle ne supprime rien, ne suspend personne, et ne voit jamais un message privé
  (R41). Rien n'est analysé avant publication (R42).
  Le modérateur voit **ce qui a été signalé** (`Report.preview`, chargé par lots) : une
  vidéo même masquée, un texte, une photo — et pour un message privé, **ce message seul**,
  jamais la conversation. Toute décision de modération ou de gouvernance du catalogue passe
  par `ModeratorGuard`, qui relit en base le statut et le rôle du modérateur (règle 4.4) ;
  suspendre ou bannir exige une note. `allianceCatalog` rend tout le catalogue au comité,
  alliances inactives comprises — sans quoi une alliance à valider était introuvable.
  **Analyse à la publication** (R42) : commentaires, légendes puis transcriptions des vidéos
  publiques, repris par la tâche de pré-tri, sans rien ralentir ni bloquer ; un avis
  inquiétant crée un signalement **automatique** (`Report.automatic`). **Désactivée par
  défaut** (`app.moderation.screen-on-publish`) : elle envoie tous les contenus publics
  hors du Burkina, et attend l'avis de la CIL.

- Salons rakiré, étape 1 (migration V12) : deux hôtes, un de chaque côté d'une alliance
  **active**, et un **modérateur de la plateforme** obligatoire. Proposition, consentement
  de l'invité (le silence expire l'invitation), une seule invitation en attente vers la même
  personne, blocages respectés, hôtes `liveEnabled` et majeurs. Les modérateurs prennent les
  salons acceptés dans une file (un seul par salon, jamais un hôte), ouvrent et closent ; tout
  modérateur peut clore un salon qui dérape. Jetons LiveKit par rôle : hôtes et modérateur
  entrent en coulisses 30 min avant l'horaire, les spectateurs une fois le salon ouvert, et
  ne peuvent que recevoir. Suspendre l'alliance retire ses salons sur-le-champ, message
  neutre. **R46** : le salon ne connaît que qui propose et qui est invité, jamais de quel côté
  chacun se tient — `RakireRoomServiceTest` échoue si une colonne ressemblant à un camp
  apparaît. Essayé en réel : parcours complet, jetons acceptés par LiveKit.
  Reste : l'écran du salon (étape 2), les camps éphémères (3), les commandes du modérateur
  et les événements LiveKit (4), les cadeaux (5).

- Gouvernance du catalogue rakiré (migration V7) : création, activation, suspension et
  journal des alliances, réservés aux modérateurs ; file de propositions ouverte à la
  communauté mais sans publication automatique. Le catalogue reste **vide** : la liste
  initiale est à saisir par le comité (R31).

- Villes (migration V8) : les chefs-lieux des treize régions historiques du Burkina. La
  table était vide, ce qui neutralisait **sans erreur** le choix de la ville, le classement
  par ville, le bonus « même ville » du fil et la liste des événements d'une ville. Donnée
  géographique neutre, à la différence du catalogue des alliances ; la liste s'étend par
  de nouvelles migrations.

- Refus du traitement vidéo (migration V9) : chaque refus **technique** porte un motif
  (`TOO_LONG`, `NO_VIDEO_STREAM`, `UNREADABLE`, `PROCESSING_FAILED`), exposé à l'auteur
  seul (`Video.rejectionReason`). `videoStatusChanged` est implémenté : réservé à l'auteur,
  il commence par l'état courant — un refus immédiat survient parfois avant l'ouverture de
  l'abonnement — et diffuse après validation de la transaction, par Redis entre instances.
  L'auteur voit sur son profil ses vidéos refusées **avec motif**. La modération masque
  aussi avec `REJECTED`, mais **sans motif** : ces vidéos-là ne réapparaissent pour
  personne et ne passent pas par l'abonnement — une décision de modération ne se
  contourne pas en regardant son propre profil.

À faire (ordre indicatif) :
1. **Transcription, phase 2** : pilote d'**Omnilingual ASR** (Meta, Apache 2.0),
   auto-hébergé, pour le **mooré** et le **dioula** — aucun fournisseur commercial ne les
   couvre. Une classe implémentant `TranscriptionProvider` suffit ; elle ferait aussi
   disparaître le transfert d'audio hors du Burkina pour ces langues (R22).
2. Déployer MediaMTX en production, derrière TLS (R33)
3. Brancher un opérateur Mobile Money réel (R38), ce qui permettra aussi d'interroger
   l'état d'un versement bloqué (R40)
4. Activer l'analyse à la publication en production (`MODERATION_SCREEN_ON_PUBLISH`)
   après avis de la CIL (R42, R16)

---

## 7. Manière de travailler

- Avant une tâche importante, propose un plan court et attends validation.
- Petites modifications cohérentes, faciles à relire ; pas de refactorisation non demandée.
- Ajoute des tests pour la logique métier sensible (argent, duels, authentification).
- Si une demande contredit une règle de ce fichier, dis-le clairement avant d'agir.
- Mets à jour la section « État d'avancement » quand une étape est terminée.
