# Risques et dette technique connus

Relevé initial du 23/09/2026, à la première revue complète du code.
À tenir à jour : quand un risque est traité, passer son statut à **Corrigé** et indiquer
l'étape qui l'a réglé. Quand un nouveau risque est identifié, l'ajouter à la suite
(R12, R13…) plutôt que de réutiliser un numéro.

Gravité : **Critique** (bloque ou expose la production) · **Élevée** · **Moyenne** ·
**Faible** (à surveiller).

## Tableau de suivi

| # | Risque | Gravité | Statut |
|---|--------|---------|--------|
| R1 | Configuration `app.auth` incomplète : NPE à l'authentification et contrôle d'âge inopérant | Critique | Corrigé |
| R2 | Secrets (`JWT_SECRET`, `OTP_PEPPER`) écrits en dur dans `application.yml` | Critique | Corrigé — **valeurs à régénérer** |
| R3 | Aucune limitation du débit par adresse IP sur `requestOtp` | Élevée | Corrigé |
| R4 | Statut du compte non revérifié sur les opérations authentifiées | Élevée | Partiel — opérations sensibles couvertes |
| R5 | GraphiQL exposé et requêtes GraphQL sans limite de profondeur ni de complexité | Élevée | Corrigé |
| R6 | N+1 sur les champs résolus utilisateur par utilisateur (pas de DataLoader) | Élevée | Traité — garde-fou en place |
| R7 | `view_events` : aucune partition pour le mois courant, tout tombe dans `DEFAULT` | Moyenne | Corrigé |
| R23 | Deux serveurs PostgreSQL écoutent sur 5432 : le conteneur perd silencieusement | Faible | Ouvert — piège d'environnement |
| R24 | Le fil « Pour toi » trie tout le mois à chaque page, sans index utilisable | Élevée | Traité — score matérialisé et indexé |
| R25 | Le fil « Pour toi » ne se souvient pas de ce qui a déjà été vu | Moyenne | Traité — si `app.redis.enabled` |
| R26 | Notifications diffusées en mémoire : un abonné d'une autre instance ne reçoit rien | Élevée | Corrigé — si `app.redis.enabled` |
| R27 | Une vidéo sans engagement obtient un score nul : le fil ne la montre jamais | Élevée | Corrigé — prime de fraîcheur |
| R28 | Basculer un like en boucle renotifie l'auteur à chaque fois | Moyenne | Corrigé — likes regroupés |
| R29 | Premières pages cassées par `:apresDate is null` (fils, commentaires) | Élevée | Corrigé |
| R30 | Une vidéo rendue publique après coup n'a pas de son original | Faible | Ouvert — cas peu courant |
| R31 | Le catalogue des alliances rakiré est vide : aucun duel possible | Élevée | Ouvert — gouvernance en place, liste à saisir |
| R32 | Les médias de message pointent vers l'URL publique alors qu'ils sont privés | Élevée | Corrigé — URL signée |
| R33 | Aucun serveur de diffusion : la vidéo d'un direct ne circule pas | Élevée | Traité en local — reste le déploiement |
| R34 | Les cadeaux d'un live ne sont pas diffusés dans son activité | Moyenne | Corrigé — annonce au direct |
| R35 | L'envoi push n'a jamais été essayé contre un vrai Firebase | Moyenne | Ouvert — à vérifier au branchement |
| R36 | Les cadeaux ne comptent pas dans les classements | Faible | Ouvert — décision produit |
| R37 | Aucun billet ne peut être acheté : l'émission suppose un paiement | Élevée | Corrigé |
| R38 | Aucun opérateur Mobile Money n'est branché : aucun franc ne circule | Élevée | Ouvert — bloquant au lancement |
| R39 | Un remboursement part vers le numéro du compte, pas vers celui qui a payé | Moyenne | Ouvert |
| R40 | Un versement bloqué en traitement demande une reprise à la main | Moyenne | Ouvert |
| R41 | Les messages privés ne sont pas soumis à l'analyse automatique | Faible | Assumé |
| R42 | Aucun contenu n'est analysé avant publication, seulement après signalement | Moyenne | Traité, désactivé par défaut |
| R43 | L'auteur d'une proposition d'alliance est conservé en base | Faible | Assumé |
| R44 | La liste des conversations fait trois requêtes par conversation | Moyenne | Traité |
| R45 | Offrir un cadeau ne vérifiait ni les comptes, ni les blocages, ni le contexte | Élevée | Corrigé |
| R46 | Le camp choisi dans un salon rakiré touche à l'appartenance | Élevée | Encadré — avis CIL avant production |
| R8 | `unreadNotificationCount` fait un `COUNT(*)` à chaque lecture du profil | Faible | Ouvert — à surveiller |
| R9 | `Me.wallet` lève une exception technique quand le portefeuille est absent | Moyenne | Corrigé |
| R10 | Calcul d'âge sur le fuseau du serveur alors que la base est en UTC | Faible | Ouvert |
| R11 | Deux rafraîchissements concurrents déconnectent l'utilisateur | Moyenne | Ouvert |
| R12 | `@PreAuthorize` inopérant sur le transport WebSocket (contexte de sécurité anonyme) | Élevée | Traité — règle d'architecture |
| R13 | Spring GraphQL 1.4.0 : toute connexion WebSocket anonyme se ferme en erreur (NPE) | Élevée | Corrigé — contournement local |
| R14 | Compteurs de débit en mémoire : quota multiplié par le nombre de réplicas | Moyenne | Corrigé — si `app.redis.enabled` |
| R15 | L'envoi du SMS a lieu pendant une transaction ouverte | Moyenne | Ouvert — atténué par des délais courts |
| R16 | Données personnelles hébergées hors du Burkina Faso (Cloudflare R2) | Élevée | Ouvert — **à valider avec la CIL avant le lancement** |
| R17 | Le bucket public ne sait pas protéger une vidéo privée ou réservée aux abonnés | Élevée | Traité — bucket privé dédié |
| R18 | Le format réel des fichiers envoyés n'est pas vérifié | Moyenne | Corrigé — tous les usages |
| R19 | Enums écrits en dur dans le JPQL : requêtes qui échouent à l'exécution | Moyenne | Corrigé |
| R20 | Les segments HLS d'une vidéo non publique ne sont pas signés | Élevée | Corrigé — MP4 unique signé |
| R21 | Le transcodage est mono-instance : deux réplicas traiteraient la même vidéo | Moyenne | Ouvert — bloquant avant mise à l'échelle |
| R22 | L'audio des vidéos est envoyé à OpenAI : transfert de données personnelles hors du Burkina | Élevée | Ouvert — **à valider avec la CIL avant le lancement** |

---

## Détail

### R1 — Configuration `app.auth` incomplète · Critique · Corrigé

Le bloc `app.auth` d'`application.yml` ne définissait que `jwt-secret`, `otp-pepper` et
`issuer` ; une ligne de commentaire mal indentée (`# ... le reste du bloc auth`) tenait
lieu des sept propriétés restantes.

Conséquences : `accessTokenTtl`, `refreshTokenTtl`, `otpTtl` et `otpResendDelay` valaient
`null` et provoquaient un `NullPointerException` dès le premier `requestOtp` — donc
authentification totalement inopérante, avec une erreur `INTERNAL_ERROR` opaque côté
client ; `otpMaxAttempts` et `otpMaxPerHour` valaient `0` ; surtout, `minAge` valait `0`,
ce qui **désactivait le contrôle des 13 ans** exigé par la règle 4.1 du CLAUDE.md.

Correctif appliqué : bloc complété (`access-token-ttl: 15m`, `refresh-token-ttl: 30d`,
`otp-ttl: 5m`, `otp-max-attempts: 5`, `otp-resend-delay: 60s`, `otp-max-per-hour: 5`,
`min-age: 13`), conformément au CLAUDE.md et au README.

Suite à donner : un test de démarrage vérifiant qu'aucune propriété d'`AuthProperties`
n'est nulle, pour que la régression ne puisse pas se reproduire silencieusement.

### R2 — Secrets en dur dans `application.yml` · Critique · Corrigé, valeurs à régénérer

`jwt-secret` et `otp-pepper` étaient écrits en clair dans un fichier destiné au dépôt, en
violation directe de la règle 4.4. Les mêmes valeurs figuraient à l'identique dans `.env`.

Un `JWT_SECRET` divulgué permet de forger n'importe quel jeton d'accès, y compris avec
`roles: ["ADMIN"]`, et donc de prendre le contrôle complet de la plateforme. Un
`OTP_PEPPER` divulgué permet de retrouver par force brute un code OTP à six chiffres à
partir de son empreinte.

Correctif appliqué : `${JWT_SECRET}` et `${OTP_PEPPER}` sans valeur par défaut, donc
démarrage impossible s'ils manquent ; `.env` chargé en local via
`spring.config.import: optional:file:./.env[.properties]` ; `.gitignore` créé, excluant
`.env` et `application-dev.yml`.

Suite à donner : **régénérer les deux secrets** (`openssl rand -base64 32`). Ils ont
circulé en clair dans un fichier du projet et doivent être considérés comme compromis,
même si le projet n'a jamais été placé sous git. Changer `JWT_SECRET` invalide tous les
jetons d'accès en circulation, donc impose une reconnexion ; changer `OTP_PEPPER` invalide
les codes OTP en cours de validité, sans autre conséquence.

À noter : `spring.datasource.password` conserve une valeur par défaut (`admin`) pour le
développement local. Acceptable tant qu'aucun environnement partagé ne s'y fie, mais à
supprimer avant le premier déploiement.

### R3 — Pas de limitation par adresse IP · Élevée · Planifié (étape 2)

`OtpService.requestOtp` limite le débit par numéro de téléphone — délai de renvoi et quota
horaire — mais rien n'empêche un attaquant de balayer des milliers de numéros différents
depuis une même adresse. Chaque appel déclenchera un SMS facturé dès qu'un vrai
fournisseur sera branché : le risque est autant financier que technique. Permet aussi
d'énumérer les numéros actifs.

Correctif proposé : limitation par IP et par plage, avec compteurs Redis, appliquée avant
la création du défi OTP. Prévu à l'étape 2 de l'état d'avancement.

### R4 — Statut du compte non revérifié · Élevée · Ouvert

`TokenService.refresh` vérifie bien `UserStatus.ACTIVE`, mais aucune opération
authentifiée ne le fait : un compte suspendu ou banni conserve tous ses droits jusqu'à
l'expiration de son jeton d'accès, soit **quinze minutes**. La règle 4.4 du CLAUDE.md
l'anticipe explicitement pour les paiements, les retraits et la modération.

Correctif proposé : relecture du statut en base dans les opérations sensibles, au moment
de leur implémentation (étapes 6 et 8). Pour les abonnements WebSocket, dont la durée de
vie dépasse largement celle du jeton, la vérification est intégrée à l'étape 1.

### R5 — GraphiQL exposé et requêtes non bornées · Élevée · Partiellement corrigé

Deux problèmes distincts.

`spring.graphql.graphiql.enabled` était à `true` en dur, alors que le CLAUDE.md et le
README annoncent un pilotage par `GRAPHIQL_ENABLED` : l'interface de test aurait été
accessible en production. **Corrigé** : `${GRAPHIQL_ENABLED:false}`, donc désactivée par
défaut.

Aucune limite de profondeur ni de complexité n'est posée sur les requêtes GraphQL. Le
schéma comporte des cycles (`user → videos → author → videos…`) : une requête profondément
imbriquée de quelques lignes suffit à saturer la base. **Ouvert.**

Correctif proposé : `MaxQueryDepthInstrumentation` et `MaxQueryComplexityInstrumentation`
(fournies par graphql-java), à brancher avant l'ouverture de l'API à des clients tiers.

### R6 — N+1 sur les champs résolus individuellement · Élevée · Traité

`UserFieldsController.city()` exécute un `findById` par utilisateur rendu. Sur un fil de
dix vidéos, c'est dix requêtes supplémentaires ; le même schéma se reproduira pour
`isFollowedByMe`, `followsMe`, `canMessage` et `likedByMe`.

La désactivation d'`open-in-view` (règle 4.2) est le bon choix, mais elle impose
d'accompagner chaque champ de ce type d'un chargement par lots.

**Correctif appliqué avec le module utilisateurs.** `UserRelationsLoaderConfig` enregistre
trois chargeurs par lots : les relations entre le visiteur et les profils affichés, les
villes, et les utilisateurs par identifiant. `isFollowedByMe`, `followsMe` et `canMessage`
partagent le même chargeur, puisqu'ils se déduisent des mêmes informations.

Mesuré : une page de dix profils coûte le même nombre de requêtes qu'une page de deux.

**Garde-fou** : `UserFieldsBatchingTest` compte les requêtes SQL via les statistiques
Hibernate et échoue si leur nombre croît avec la taille de la page. Vérifié dans les deux
sens — en rétablissant volontairement une résolution profil par profil, la page de dix
passe de 9 à 33 requêtes et le test échoue.

**Ce qui reste à faire** : la règle vaut pour tout nouveau champ dépendant du visiteur.
`likedByMe` sur les vidéos, à l'étape du fil, devra être ajouté au même mécanisme — le
test actuel ne couvre que le type `User`.

### R7 — Partitions manquantes sur `view_events` · Moyenne · Corrigé

`V1` ne crée que `view_events_2026_10` et `view_events_default`. Nous sommes en septembre
2026 : **tous les visionnages enregistrés aujourd'hui tombent dans la partition par
défaut**, ce qui annule le bénéfice du partitionnement. Plus gênant encore, PostgreSQL
refusera de créer la partition d'octobre si des lignes de cette période se trouvent déjà
dans `DEFAULT` : il faudra les déplacer à la main.

Aucun mécanisme de création des partitions des mois suivants n'est prévu.

**Corrigé par V5**, juste avant que `recordViews` ne commence à écrire. La migration crée
les partitions du mois courant et de cinq mois d'avance, et **déplace au passage les lignes
qui seraient déjà dans `DEFAULT`** : PostgreSQL refuse d'attacher une partition dont les
lignes s'y trouvent, donc l'ordre compte. En pratique il n'y en avait aucune —
`ViewEventRecorder` n'avait jamais été appelé — mais la migration reste correcte là où il y
en aurait.

`ViewPartitionJob` crée ensuite chaque jour les partitions des six mois à venir, pour que le
problème ne puisse pas revenir : une application arrêtée quelques semaines retrouve des
partitions valides au redémarrage.

**Reste à faire** : le détachement des partitions anciennes. Elles s'accumulent
indéfiniment, ce qui est sans gravité à court terme mais devra être traité avec la politique
de conservation des visionnages.

### R8 — `COUNT(*)` sur les notifications non lues · Faible · Ouvert

`Me.unreadNotificationCount` exécute un `COUNT(*)` à chaque lecture du profil. L'index
partiel `idx_notifications_unread` rend l'opération acceptable aujourd'hui, et il ne s'agit
pas du fil, que la règle 4.2 vise explicitement. À basculer sur un compteur Redis quand les
volumes le justifieront.

### R9 — Exception technique quand le portefeuille est absent · Moyenne · Ouvert

`MeController.wallet()` appelle `orElseThrow()` : un utilisateur sans ligne dans `wallets`
provoque une `NoSuchElementException`, traduite en `INTERNAL_ERROR` générique. Le client ne
dispose d'aucun code exploitable et la cause reste invisible côté serveur.

Le cas ne devrait pas se produire — `AuthService.register` crée le portefeuille dans la
même transaction que l'utilisateur — mais tout compte créé autrement, par reprise de
données ou par script d'administration, déclencherait le problème.

Correctif proposé : `ApiException(ErrorCode.NOT_FOUND, …)` avec un message en français, ou
création paresseuse du portefeuille.

### R10 — Fuseau horaire du calcul d'âge · Faible · Ouvert

`User.getAge()` et `AuthService.register` utilisent `LocalDate.now()`, donc le fuseau du
serveur, alors qu'Hibernate est configuré en UTC. Selon l'heure et le lieu d'hébergement,
l'âge calculé peut différer d'un jour. Sans incidence pratique, sauf exactement au
treizième anniversaire.

Correctif proposé : `LocalDate.now(ZoneOffset.UTC)`, ou une `Clock` injectée — ce qui
rendrait aussi ces règles testables.

### R11 — Rafraîchissements concurrents et déconnexion · Moyenne · Ouvert

La réutilisation d'un jeton de rafraîchissement déjà consommé révoque toute la famille de
jetons, donc la session de l'appareil. C'est la bonne réponse face à un vol de jeton, et le
code la documente.

Mais sur les réseaux lents et chers visés par le produit, deux appels concurrents partis de
la même application — cas banal avec des reconnexions automatiques — produisent le même
symptôme : l'utilisateur est déconnecté sans raison apparente. Le commentaire du code
reporte la charge sur l'app mobile, qui devra sérialiser ses rafraîchissements.

Correctif proposé : une fenêtre de grâce de quelques secondes pendant laquelle le jeton
précédent est encore accepté et renvoie le jeton de remplacement déjà émis, au lieu de
révoquer la famille. Conserve la protection contre le vol tout en absorbant les doublons de
bonne foi. À décider avec l'équipe mobile.

### R12 — `@PreAuthorize` inopérant sur WebSocket · Élevée · Traité

Découvert en implémentant l'étape 1, par un test qui échouait alors que le jeton était
valide.

Sur le transport WebSocket, `SecurityContextHolder` est alimenté à partir du contexte du
**handshake HTTP**, où aucun jeton ne circule — c'est précisément la raison d'être de
`connection_init`. Le ThreadLocal contient donc un `AnonymousAuthenticationToken`.
Conséquence : **`@PreAuthorize` refuse tous les abonnements, y compris authentifiés**, avec
un `AuthorizationDeniedException`.

`@AuthenticationPrincipal` n'est pas affecté : il lit le contexte réactif de la session,
où le jeton de `connection_init` est correctement présent. Le jeton est donc bien validé,
et l'authentification de la connexion fonctionne — seul le ThreadLocal est faux.

**Les requêtes et mutations HTTP ne sont pas concernées** : le filtre Spring Security
alimente normalement le ThreadLocal sur le fil de la requête.

**Correctif retenu : un point de contrôle explicite, rendu obligatoire par un test.**

`SubscriptionAuthorizer` (paquet `security`) est le point d'entrée unique du contrôle
d'accès des abonnements :

- `requireUser(jwt)` — exige un compte connecté et actif, renvoie son identifiant ;
- `requireRole(jwt, UserRole.MODERATOR)` — exige en plus un rôle minimum, la hiérarchie
  suivant l'ordre de déclaration de `UserRole` ;
- `publicAccess()` — ne contrôle rien, mais **déclare l'intention** pour les abonnements
  publics (`liveActivity`), de sorte qu'un oubli ne puisse pas se faire passer pour un
  choix délibéré.

Le statut du compte est relu en base **à chaque abonnement**, et non seulement à
l'ouverture de la connexion : une connexion WebSocket peut avoir été établie des heures
plus tôt, et un compte banni entre-temps ne doit pas pouvoir ouvrir un nouvel abonnement
dessus. Cela répond aussi, pour ce chemin, à la préoccupation de R4.

La règle est vérifiée mécaniquement par `SubscriptionAuthorizationRuleTest`, qui lit le
bytecode compilé de toutes les classes du projet, relève les méthodes
`@SubscriptionMapping` et échoue si l'une d'elles n'invoque pas `SubscriptionAuthorizer`.
Le test refuse aussi de passer « à vide » s'il ne trouve aucun abonnement, et un second
cas éprouve le détecteur lui-même sur une classe volontairement non conforme — sans quoi
un détecteur cassé afficherait un test vert.

Documenté dans la règle 4.4 du CLAUDE.md.

**Ce qui reste ouvert** : la cause première n'est pas corrigée, seulement contournée de
manière contrôlée. `@PreAuthorize` reste inutilisable sur les abonnements, et
`SecurityContextHolder` y reste anonyme — donc tout code appelé depuis un abonnement et
qui s'appuierait sur `SecurityContextHolder` se croirait anonyme. À garder en tête pour
les services partagés entre HTTP et WebSocket. La piste de fond reste de faire primer le
contexte de `connection_init` dans le ThreadLocal au moment de l'exécution des data
fetchers (propagation de contexte Micrometer).

### R13 — Connexion WebSocket anonyme impossible (défaut de Spring GraphQL 1.4.0) · Élevée · Corrigé

Découvert par le test `refuseUnAbonnementAnonyme`, qui échouait avec une fermeture de
session en code 1011 au lieu de l'erreur attendue.

`AuthenticationWebSocketInterceptor` de Spring GraphQL 1.4.0 relit le contexte de sécurité
mémorisé à l'ouverture de la connexion, puis l'écrit dans le contexte réactif **sans
vérifier qu'il existe** :

```
java.lang.NullPointerException: value
  at reactor.util.context.Context.of(Context.java:59)
  at ...webmvc.AuthenticationWebSocketInterceptor.getContextToWrite(...:57)
  at ...support.AbstractAuthenticationWebSocketInterceptor.intercept(...:85)
```

Sur une connexion anonyme, aucun contexte n'a été mémorisé : l'appel devient
`Context.of(clé, null)`, qui lève l'exception, et le décorateur WebSocket ferme la session
avec le code 1011 dès la première opération.

Portée : **toute connexion WebSocket sans jeton est inutilisable**. Cela condamnerait les
abonnements publics prévus au schéma — `liveActivity` est explicitement marqué « Public. » —
et rendrait impossible le scénario d'un visiteur qui regarde un live avant de se connecter.

Correctif appliqué : `GraphQlWebSocketAuthenticationInterceptor` reprend le comportement de
la classe d'origine, qui est `final` et ne peut donc pas être sous-classée, en renvoyant un
contexte vide quand il n'y a pas d'authentification. La connexion anonyme reste alors
ouverte, et c'est `SubscriptionAuthorizer` qui refuse les abonnements privés avec un code
exploitable par le client.

Suite à donner : signaler le défaut en amont, et retirer notre classe dès qu'une version
corrigée de Spring GraphQL est disponible. La clé du contexte
(`SecurityContext.class.getName()`) est reprise telle quelle de la bibliothèque : si elle
changeait, `@AuthenticationPrincipal` cesserait silencieusement de fonctionner sur
WebSocket. Le test `WebSocketConnectionAuthTest` couvre ce scénario.

### R14 — Limitation de débit en mémoire, donc par instance · Moyenne · Corrigé

`InMemoryRateLimiter` tient ses compteurs dans la mémoire du processus. Tant que
l'application tourne en **une seule instance**, c'est exact et suffisant.

Dès qu'un deuxième réplica sera déployé, chaque instance tiendra ses propres compteurs et
**le quota effectif sera multiplié par le nombre d'instances** : avec trois réplicas
derrière un répartiteur de charge, une même adresse obtiendrait 60 demandes de code par
heure au lieu de 20. Le budget global de SMS subirait le même sort — 1 500 envois par
heure au lieu de 500 — ce qui est le plus coûteux des deux.

C'est donc **bloquant avant toute mise à l'échelle horizontale**, y compris un simple
déploiement sans interruption qui ferait cohabiter deux versions quelques minutes.

**Correctif appliqué** : `RedisRateLimiter` partage les compteurs entre toutes les
instances. L'interface `RateLimiter` avait été introduite pour cela : ni `AuthRateLimiter`,
ni `UploadService`, ni `ViewService` n'ont changé d'une ligne.

L'incrément et la pose de l'expiration tiennent dans un **seul script Lua**, donc une seule
opération atomique. Envoyées séparément, un incident entre les deux commandes laisserait
une clé sans expiration : le compteur ne redescendrait jamais et l'adresse — ou le budget
global de SMS, qui est une clé unique pour toute la plateforme — resterait bloquée
indéfiniment. C'est le mode de panne le plus coûteux de ce composant, et il ne se serait
manifesté qu'en production, longtemps après.

**Si Redis est injoignable**, on bascule sur les compteurs locaux plutôt que de choisir
entre tout laisser passer et tout refuser. Laisser passer ouvrirait la porte à la fraude au
SMS surtaxé pendant toute la panne ; tout refuser empêcherait quiconque de se connecter. Un
quota par instance est imparfait, mais c'est exactement la protection dont disposait
l'application jusqu'ici.

**Condition** : tout ceci suppose `app.redis.enabled` à vrai. À faux avec plusieurs
réplicas, le défaut d'origine est intégralement de retour, sans le moindre signal.

### R15 — Appel au fournisseur de SMS pendant une transaction ouverte · Moyenne · Ouvert

`OtpService.requestOtp` est `@Transactional`, et l'envoi du SMS a lieu à l'intérieur. Tant
que l'implémentation écrivait dans les journaux, c'était instantané et sans conséquence.
Avec un vrai fournisseur, c'est désormais **un appel réseau qui retient une connexion à la
base pendant toute sa durée**.

Sous une lenteur du fournisseur, les connexions du pool se retrouvent immobilisées à
attendre un tiers, et l'indisponibilité se propage à des requêtes qui n'ont rien à voir
avec l'authentification.

Atténuation en place : `spring.http.client.connect-timeout` à 5 s et `read-timeout` à 10 s.
La connexion est donc retenue au pire une dizaine de secondes, contre une attente
potentiellement illimitée par défaut.

Correctif proposé : sortir l'envoi de la transaction, soit en le déclenchant après la
validation (`TransactionSynchronization.afterCommit`), soit en découpant la méthode. Un
envoi après validation change toutefois la sémantique actuelle — aujourd'hui, un échec du
fournisseur annule le défi OTP et l'utilisateur peut réessayer immédiatement — donc à
trancher en même temps que la politique de réessai.

À noter : les compteurs de débit ne sont pas transactionnels. Une panne du fournisseur
consomme quand même le quota de l'utilisateur et le budget global. Volumes faibles, effet
limité, mais à revoir avec le correctif ci-dessus.

### R16 — Données personnelles hébergées hors du Burkina Faso · Élevée · À valider avec la CIL

Le stockage retenu pour la production est **Cloudflare R2**. Les vidéos, avatars et médias
de messagerie — donc des données à caractère personnel, dont l'image et la voix des
utilisateurs, y compris des mineurs dès 13 ans — seront hébergés sur une infrastructure
située hors du Burkina Faso, opérée par une société de droit américain.

La loi burkinabè sur la protection des données à caractère personnel encadre le transfert
hors du territoire national et confie à la **Commission de l'Informatique et des Libertés
(CIL)** le soin de l'autoriser. Une plateforme grand public qui stocke les visages et les
voix de mineurs est exactement le cas où la question sera posée.

Ce n'est pas un problème technique : le code ne changerait pas si l'on hébergeait
ailleurs, l'interface `ObjectStorage` et la configuration par propriétés y pourvoient. Mais
**c'est un préalable au lancement public**, pas un détail à régler après coup.

À faire avant l'ouverture au public :
- saisir la CIL et documenter la base légale du transfert ;
- décrire dans la politique de confidentialité le lieu d'hébergement et le sous-traitant ;
- vérifier la durée de conservation effective, y compris des fichiers bruts (7 jours ici) ;
- garder ouverte l'option d'un hébergement régional : c'est précisément pour cela que le
  fournisseur est confiné derrière une interface et une configuration.

### R17 — Le bucket public ne protège pas les vidéos privées · Élevée · Traité

`rakire-media` est en lecture publique, servi par le CDN. Or le schéma prévoit
`VideoVisibility.PRIVATE` et `FOLLOWERS` : une vidéo non publique y serait accessible à
quiconque connaît son URL.

Les clés sont des UUID, donc indevinables. Mais « indevinable » n'est pas « protégé » : une
URL partagée une fois reste valable indéfiniment, et rien ne la révoque si l'auteur change
la visibilité de sa vidéo.

**Correctif appliqué** : un troisième bucket, `rakire-media-private`, reçoit les versions
traitées des vidéos `PRIVATE` et `FOLLOWERS`. Il n'est pas servi par le CDN ; l'accès passe
par une URL signée de deux heures, donc révocable, contrairement à un lien public partagé
une fois pour toutes. `PlaybackUrls` choisit le bucket et la forme de l'URL selon la
visibilité, et la miniature suit la même règle — une vignette révèle souvent l'essentiel.

Les propriétés refusent de démarrer si les trois buckets ne sont pas distincts.

**Conséquence à traiter** : voir R20, les segments HLS ne sont pas couverts par cette
signature.

### R18 — Le format réel des fichiers n'est pas vérifié · Moyenne · Traité pour la vidéo

Seul le `Content-Type` déclaré par le client est contrôlé, contre une liste blanche. C'est
une simple chaîne de caractères, qu'un client modifié choisit librement : un fichier
quelconque annoncé `video/mp4` franchit tous les contrôles actuels.

Portée limitée pour l'instant : ces fichiers restent dans le bucket **privé**, ne sont
jamais servis au public, et sont supprimés au bout de sept jours s'ils ne sont pas
utilisés.

**Traité pour la vidéo.** `VideoProcessingJob` fait lire le fichier par ffprobe avant toute
publication : une vidéo sans flux vidéo — un fichier audio ou quelconque renommé en `.mp4` —
passe en `REJECTED` et n'atteint jamais le bucket public. La durée et les dimensions sont
contrôlées au passage. Un test le vérifie avec un vrai fichier audio déguisé.

**Reste ouvert pour les images et l'audio** : avatars et médias de messagerie ne sont
toujours validés que sur leur taille. C'est aussi pourquoi l'avatar vérifié n'est pas encore
recopié vers le bucket public (voir README). Une vérification par octets d'en-tête — JPEG
`FFD8FF`, PNG `89504E47`, WebP `RIFF....WEBP` — suffirait et reste à faire.

### R19 — Enums écrits en dur dans le JPQL · Moyenne · Corrigé

`VideoRepository.followingFeed` comparait le statut et la visibilité à des littéraux :

```java
where v.status = com.rakire.domain.enums.VideoStatus.PUBLISHED
```

Hibernate rend alors `'PUBLISHED'::VideoStatus`, alors que le type PostgreSQL s'appelle
`video_status` : la requête échoue à l'exécution avec `type "videostatus" does not exist`.
Le même piège avait déjà frappé la recherche d'utilisateurs.

Rien ne l'avait détecté parce qu'aucun code n'appelait encore cette requête — elle aurait
échoué au premier affichage du fil « Abonnements ».

Corrigé en liant les enums par paramètres. **Règle à retenir** : dans ce projet, un enum
PostgreSQL ne s'écrit jamais en littéral JPQL, il passe toujours par un paramètre.

### R20 — Les segments HLS d'une vidéo non publique ne sont pas signés · Moyenne · Atténué

Conséquence directe du choix retenu pour R17.

Une URL signée porte sur **un seul objet**. Signer la playlist maître ne signe pas les
playlists de qualité qu'elle référence, ni les segments `.ts` qu'elles listent : le lecteur
les demanderait sans signature et recevrait un refus. Une vidéo privée serait illisible,
alors même que son URL paraît valide.

**Ce qui a été fait** : `VideoProcessingJob` ne produit du HLS que pour les vidéos
publiques. Pour les autres, il génère un **MP4 par qualité**, chacun servi par sa propre
URL signée. Une vidéo privée est donc lisible, et la gravité retombe : ce n'est plus une
fonction cassée mais un compromis.

**Le compromis** : le changement de qualité n'est plus automatique. Sur les réseaux lents
et facturés que vise la plateforme, l'adaptation du débit compte — mais elle ne manque que
pour les vidéos privées ou réservées aux abonnés, qui ne sont pas le gros du trafic.

Pour retrouver le HLS sur ces visibilités, deux pistes restent ouvertes :
- **générer les playlists à la volée** derrière un point REST authentifié, chaque segment
  étant signé au moment de la demande. Conserve le HLS, au prix d'un endpoint à écrire et
  d'une playlist qui expire ;
- **URL signées de répertoire** côté CDN, si Cloudflare le permet pour un bucket privé —
  à vérifier.

### R21 — Transcodage mono-instance · Moyenne · Ouvert

`VideoProcessingJob` reprend les vidéos restées en `PROCESSING` toutes les trente
secondes. Un verrou en mémoire empêche deux passages de se chevaucher **dans la même
instance**, mais rien n'empêche deux réplicas de saisir la même vidéo et de la transcoder
en double : travail perdu, écritures concurrentes sur `video_renditions`, et deux fois le
coût de calcul.

Même famille que R14 et que la diffusion des notifications : une limite assumée tant que
l'application tourne en une seule instance, **bloquante avant toute mise à l'échelle**.

Correctif prévu : un verrou partagé — verrou consultatif PostgreSQL (`pg_try_advisory_lock`
sur l'identifiant de la vidéo) ou passage par une file Redis. Le verrou PostgreSQL a
l'avantage de ne rien ajouter à l'infrastructure existante.

Mesure d'atténuation en place : le traitement reprend seul après un redémarrage, puisque
l'état vit dans la colonne `videos.status` et non dans la mémoire du processus.

### R22 — L'audio des vidéos part chez OpenAI · Élevée · À valider avec la CIL

La transcription automatique extrait la piste audio de chaque vidéo en français et
l'envoie à l'API d'OpenAI, société de droit américain. **C'est un transfert de données à
caractère personnel hors du Burkina Faso**, distinct de celui déjà consigné en R16 pour
l'hébergement chez Cloudflare — autre sous-traitant, autre finalité, autre base légale à
établir.

Ce qui part n'est pas anodin : la **voix** des utilisateurs, donc une donnée biométrique au
sens large, et le contenu de leurs propos. Y compris ceux de mineurs, l'âge minimum étant
de 13 ans.

Comme pour R16, ce n'est pas un problème technique : l'interface `TranscriptionProvider`
existe précisément pour qu'un fournisseur auto-hébergé prenne le relais sans toucher au
reste du code. La phase 2 (Omnilingual ASR de Meta, Apache 2.0, auto-hébergé pour le mooré
et le dioula) ferait d'ailleurs disparaître ce transfert pour les langues concernées.

Mesures déjà en place, qui réduisent l'exposition sans la supprimer :
- seule la **piste audio** est envoyée, jamais la vidéo — pas d'image, pas de visage ;
- elle est ramenée en mono 16 kHz à 32 kbit/s, le minimum utile à la transcription ;
- le fichier temporaire est supprimé immédiatement après l'appel ;
- la durée transcrite par vidéo et le volume mensuel sont plafonnés ;
- aucune vidéo en mooré ou en dioula n'est envoyée, faute de fournisseur.

À faire **avant l'ouverture au public**, en même temps que R16 :
- inclure ce traitement dans la saisine de la CIL, en le distinguant de l'hébergement ;
- mentionner le sous-traitant et la finalité dans la politique de confidentialité ;
- vérifier la politique de conservation d'OpenAI pour les données d'API, et décider si
  l'option de non-conservation doit être contractualisée ;
- envisager de **demander le consentement du créateur** pour la transcription automatique,
  ou de la rendre désactivable — aujourd'hui elle est systématique pour le français.

### R23 — Deux PostgreSQL sur le port 5432 · Faible · Ouvert

Sur la machine de développement, un PostgreSQL 17 installé nativement **et** le conteneur
du `docker-compose.yml` écoutent tous deux sur 5432. Le natif l'emporte ; le conteneur
perd silencieusement sa liaison de port.

Conséquence : on croit travailler sur la base du conteneur alors que l'application parle à
l'autre. Constaté concrètement — `docker exec … psql` montrait une base vide pendant que
Flyway appliquait ses migrations sur la base native.

Sans gravité en soi, mais c'est un piège : un `docker compose down -v` ne remet pas à zéro
la base réellement utilisée, et deux personnes suivant le même README peuvent travailler
sur des bases différentes.

Correctifs possibles, à trancher : publier le conteneur sur **5433** et le documenter, ou
retirer PostgreSQL du `docker-compose.yml` si l'installation native est la référence. Le
conteneur reste utile pour une machine neuve, donc le port distinct paraît préférable.

### R24 — Le fil « Pour toi » trie tout le mois à chaque page · Élevée · Traité

Le score combinait engagement et décroissance temporelle **à la lecture** : aucun index ne
pouvait le porter, donc chaque page lisait toutes les vidéos publiques des 30 derniers
jours, calculait un score pour chacune, puis triait. Le coût croissait avec le catalogue et
était payé à nouveau à chaque page — la pagination par curseur économise le transfert, pas
le tri.

**Correctif appliqué** (migration V6) : le score vit dans `videos.feed_score`, écrit par
`FeedScoreJob` toutes les `app.feed.rescore-interval`, et l'index partiel
`idx_videos_feed_score (feed_score DESC, id DESC)` porte le tri. PostgreSQL parcourt
l'index dans l'ordre voulu et s'arrête à `app.feed.head-size` lignes.

Matérialiser ne fausse rien : la décroissance divise le score par l'âge en heures élevé à
la puissance 1,5, si bien que quelques minutes d'écart ne déplacent aucun classement.

**Ce qui reste ouvert.** Le bonus « même ville » dépend du spectateur, donc il ne peut pas
entrer dans le score indexé : il s'applique en mémoire sur la tête de liste. Deux
conséquences assumées :

- une vidéo de la ville du spectateur classée **au-delà de la tête de liste** ne remonte
  jamais, faute d'avoir été lue ;
- le fil **s'arrête** au bout de cette tête : il n'est plus infini.

Élargir `head-size` repousse les deux frontières au prix de chaque page. Les lever pour de
bon demande un classement par ville tenu à part — une liste triée Redis par ville, fusionnée
avec la liste globale à la lecture. À faire quand le catalogue d'une ville dépassera la
tête de liste.

### R25 — Le fil « Pour toi » ne se souvient pas de ce qui a déjà été vu · Moyenne · Traité

Aucune exclusion des vidéos déjà visionnées : un spectateur qui revenait retrouvait le même
haut de classement tant que les scores n'avaient pas bougé.

**Correctif appliqué** : `RedisSeenVideos` tient, par spectateur, un ensemble ordonné des
vidéos vues, alimenté par `ViewService` au moment où le visionnage est enregistré — le seul
signal fiable. Borné dans les deux dimensions : expiration après `app.feed.seen-retention`,
et seules les `app.feed.max-seen` plus récentes sont gardées.

Hors Redis, `AucuneMemoireDesVues` ne retient rien. Une mémoire locale à l'instance serait
pire qu'aucune : le spectateur changerait de serveur d'une page à l'autre et le fil se
contredirait, cachant une vidéo puis la remontrant.

**Limite** : le filtrage s'applique **après** la lecture de la tête de liste, pas avant. Un
spectateur qui a vu l'essentiel du haut du classement reçoit donc une page plus courte,
voire vide, au lieu de la suite du classement. Même correctif de fond que R24.

### R26 — Notifications diffusées dans une seule instance · Élevée · Corrigé

Les notifications étaient diffusées dans un flux Reactor vivant en mémoire. Derrière un
répartiteur de charge, quelle instance porte quelle connexion WebSocket est le fruit du
hasard : une notification publiée par l'instance A n'atteignait jamais un abonné de
l'instance B. Le défaut ne se serait pas vu en développement, et aurait été pénible à
diagnostiquer en production — des notifications qui arrivent « parfois ».

**Correctif appliqué** : `RedisNotificationPublisher` publie sur un canal Pub/Sub. Le
message ne transporte que l'identifiant et le destinataire ; l'instance qui a l'abonné
recharge la ligne en base. Sérialiser la notification entière aurait figé le schéma JPA
dans un format d'échange entre instances, qu'on ne pourrait plus faire évoluer sans les
redéployer toutes en même temps.

Redis renvoyant le message à toutes les instances, y compris l'émettrice, il n'existe qu'un
seul chemin de distribution — donc un seul à devoir être correct.

### R27 — Une vidéo sans engagement n'apparaît jamais dans le fil · Élevée · Corrigé

Le numérateur du score était `likes × 3 + commentaires × 2 + partages × 5 + ln(vues + 1)`.
Pour une vidéo qui venait d'être publiée, tous ces compteurs valaient zéro, et `ln(1)` vaut
zéro : **son score était nul**, quelle que soit sa fraîcheur. Elle était classée dernière,
à égalité avec les vidéos les plus anciennes.

Autrement dit, le fil ne montrait que ce qui avait déjà été vu ailleurs — par la page du
créateur, par le fil « Abonnements », par un partage. Un créateur sans audience n'en
obtenait jamais, ce qui contredisait la promesse de la plateforme : **payer les créateurs
locaux**.

Le défaut préexistait à la matérialisation du score ; R24 l'avait seulement rendu plus
visible, la tête de liste écartant les scores nuls au lieu de les reléguer en fin de fil.

**Correctif appliqué** : une **prime de fraîcheur** (`app.feed.freshness-bonus`, 10 par
défaut) est ajoutée au numérateur. Une vidéo neuve part donc du rang d'une vidéo
modestement appréciée — 10 points, soit un peu plus de trois likes — puis la prime
s'efface au même rythme que le reste, la décroissance portant sur tout le numérateur.
Une vidéo qui ne prend pas retombe d'elle-même en quelques heures ; une vidéo qui prend a
eu le temps d'accumuler de l'engagement.

Elle est exprimée dans l'unité de l'engagement, et non comme un traitement à part : il n'y
a toujours qu'une seule formule, qu'un seul tri, et rien à réserver dans la page.

**Pourquoi pas une part d'exploration** — réserver quelques positions de chaque page à des
vidéos récentes tirées au sort. Un tirage aléatoire rend l'ordre instable entre deux pages,
donc le curseur faux : c'est exactement le défaut corrigé sur la pagination du fil. Il
faudrait un tirage reproductible par session, ce qui est un chantier à part. L'exploration
sert d'ailleurs à **mesurer** ce que vaut une vidéo neuve, pas à réparer ce défaut-ci ; elle
reste pertinente le jour où l'on voudra régler la prime sur des données plutôt qu'au
jugé.

**À surveiller** : la prime est le seul réglage qui décide de la visibilité d'un créateur
sans audience. Trop basse, le défaut revient ; trop haute, le fil se remplit de vidéos que
personne n'apprécie. À revoir dès qu'on aura de vrais chiffres d'usage.

### R28 — Le like bascule, et chaque bascule renotifie · Moyenne · Ouvert

Retirer son like supprime la ligne ; le like suivant en crée une nouvelle, donc une
nouvelle notification. Aimer et désaimer en boucle permet ainsi d'inonder la boîte d'un
créateur, sans limite et sans trace.

Le comportement est défendable pris isolément — c'est bien un nouveau like — mais il crée
un moyen de nuisance gratuit, contre les comptes que la plateforme a le plus intérêt à
protéger : ceux qui publient.

Correctifs possibles, à trancher :

- ne pas notifier si une notification de même type, même acteur et même cible existe déjà
  dans une fenêtre récente. Une requête d'existence de plus par like, à indexer — l'index
  actuel `idx_notifications_inbox` est sur `(recipient_id, created_at DESC)` et ne
  couvrirait pas ce filtre ;
- regrouper les likes d'une même vidéo en une seule notification (« 12 personnes ont aimé
  votre vidéo »), qui règle en même temps le volume et la nuisance ;
- limiter le débit des likes par utilisateur, ce qui ne traite que le symptôme.

Le regroupement est probablement le bon investissement : il sera de toute façon nécessaire
quand une vidéo commencera à marcher.

### R29 — Premières pages cassées par `:apresDate is null` · Élevée · Partiel

`followingFeed` et `videosByHashtag` échouaient à **chaque appel sans curseur**,
c'est-à-dire toujours au premier chargement. La requête employait
`(:apresDate is null or ...)` : sans valeur, PostgreSQL ne peut pas déduire le type du
paramètre et refuse la requête — *could not determine data type of parameter*.

Le défaut n'a été découvert qu'en écrivant le même motif pour la boîte de notifications.
Deux des quatre fils de la plateforme n'avaient jamais fonctionné, et **aucun test ne les
appelait** : ils avaient été livrés sur la seule foi de la compilation.

**Correctif appliqué** : une requête pour la première page, une autre pour les suivantes.
La séparation supprime au passage un `OR` que l'optimiseur ne pouvait pas porter par
l'index. Des tests appellent désormais la première page des quatre fils.

**À noter** : `UserRepository.search` emploie le même motif avec un curseur `Integer` et
fonctionne — il est couvert par `UserFieldsBatchingTest`, qui l'appelle sans curseur. Seuls
les paramètres `Instant` posaient problème. Inutile donc de « corriger » celui-là.

**Leçon** : une requête JPQL ne prouve rien tant qu'elle n'a pas été exécutée contre
PostgreSQL. Toute nouvelle requête paginée doit être appelée au moins une fois sans
curseur dans un test.

**Récidive — commentaires.** `video.comments` et `Comment.replies` portaient le même motif,
et la leçon ci-dessus n'avait pas été appliquée : la première page des commentaires n'a
**jamais fonctionné**, même sur une vidéo sans commentaire. Corrigé de la même façon ;
`CommentsGraphQlTest` appelle désormais ces pages par un vrai appel GraphQL, vu en échec
avant le correctif.

**Reste ouvert** : `UserRepository` emploie encore `:apresDate is null` pour `followers` et
`following` (paramètre `Instant`, donc concerné). Ces requêtes exigent une connexion et
n'ont pas pu être vérifiées de l'extérieur ; le correctif est le même, deux requêtes.

### R30 — Une vidéo rendue publique après coup n'a pas de son original · Faible · Ouvert

Le son original est extrait au moment du transcodage, et **seulement si la vidéo est
publique**. Extraire celui d'une vidéo privée le rendrait réutilisable, donc audible par
n'importe qui : le contenu fuirait par sa bande son.

Conséquence : une vidéo publiée en privé, puis rendue publique par `updateVideo`, n'aura
jamais de son original. Elle reste lisible, mais personne ne peut reprendre sa bande son,
et son auteur n'a aucun moyen de s'en apercevoir.

Correctif prévu : extraire le son au passage en public, dans `VideoService.update`, en
repassant par le worker — l'extraction demande le fichier source, que le service n'a pas
sous la main. À faire quand le cas se présentera vraiment ; publier en privé puis ouvrir
est un usage peu courant.

### R31 — Le catalogue des alliances est vide · Élevée · Ouvert — bloquant au lancement

`rakire_groups` et `rakire_alliances` ne contiennent aucune ligne, et **aucune migration ne
les remplira**. Tant qu'elles sont vides, `rakireAlliances` renvoie une liste vide et aucun
duel ne peut être lancé : le mécanisme fonctionne, la fonction qui fait l'identité de la
plateforme reste inerte.

C'est délibéré, et ça le reste. Quels groupes entretiennent une parenté à plaisanterie, et
sous quels noms les désigner, relève de gens qui connaissent les codes — ce que dit la
règle 4.6, et ce que le schéma annonce depuis V1. Inventer cette liste serait le plus sûr
moyen de se tromper, et se tromper ici n'est pas un bug : c'est une maladresse envers les
personnes concernées.

**Ce qui a été construit** (migration V7) pour que le comité puisse la saisir :

- un **type de groupe** — `ETHNIE`, `PATRONYME`, `LOCALITE` : la rakiré ne lie pas que des
  ethnies, et les confondre rendrait certaines alliances inexprimables ;
- des **sources** obligatoires à l'activation, des **sujets interdits** publics, le
  validateur et sa date ;
- un **journal en ajout seul** (`rakire_alliance_events`) : qui, quand, quoi, pourquoi. Une
  alliance suspendue puis réactivée laisse voir les deux ;
- une **file de propositions** ouverte à la communauté, dont l'acceptation **ne crée
  rien** : un modérateur crée ensuite l'alliance à la main ;
- une **suspension à effet immédiat** : duels en attente annulés, duels en cours masqués et
  leur vote fermé, message neutre aux participants.

Une alliance naît **inactive** et le reste jusqu'à validation explicite. Aucun chemin du
code ne publie automatiquement une alliance.

**Ce qu'il reste à faire, et que seul le comité peut faire** : établir la liste et la
saisir par les mutations de modération. Aucune donnée en dur ne sera ajoutée au code.

### R32 — Les médias de message étaient servis par l'URL publique · Élevée · Corrigé

`Message.mediaUrl` construisait son URL avec `MediaUrls`, qui préfixe la clé par l'adresse
publique du CDN. Or une image ou un message vocal envoyé en privé reste dans le bucket
`rakire-uploads`, qui est **privé** : l'URL rendue était soit morte — la pièce jointe ne
s'affichait pas — soit ouverte à qui la devine, c'est-à-dire un contenu privé confié à un
secret d'URL.

**Correctif appliqué** : l'URL est signée à la demande sur le bucket privé, pour la durée
de `app.storage.playback-ttl`. Elle est donc **révocable** : un lien transmis à un tiers
cesse de fonctionner, contrairement à une URL publique partagée une fois pour toutes.

Le droit d'accès, lui, était déjà correct : on n'obtient un `Message` qu'en étant membre de
la conversation, et l'abonnement ne livre qu'au destinataire.

**Ce qui reste** : la clé n'est vérifiée qu'en taille à l'envoi (R18), donc le fichier servi
est du brut non validé. Le format réel n'est pas contrôlé, et rien n'empêche d'envoyer un
fichier dont le type déclaré ment. C'est le même point ouvert que pour la vidéo, et il se
traitera au même endroit.

### R33 — Aucun serveur de diffusion n'est branché · Élevée · Traité en local — reste le déploiement

Tout le pourtour d'un direct fonctionne : ouverture, clé de diffusion, chat, spectateurs,
sanctions, clôture. **La vidéo, elle, ne circule pas.** Il manque le serveur de streaming
qui reçoit le flux poussé par l'hôte, valide la clé et publie une lecture.

Concrètement, trois choses restent à faire :

- déployer un serveur d'ingestion (RTMP ou WHIP) et renseigner `app.live.ingest-url`, qui
  pointe aujourd'hui sur `localhost` ;
- lui faire valider la clé en interrogeant `LiveStreamRepository.findByStreamKeyHash` sur
  le condensat, par un endpoint REST dédié — la méthode existe et n'a pas d'appelant ;
- écrire `playback_key` au démarrage du flux, sans quoi `playbackUrl` reste nul et aucun
  spectateur n'a rien à lire.

Tant que ce n'est pas fait, `createLive` rend une clé que rien n'accepte : la fonction est
annonçable mais pas utilisable.

**Correctif appliqué, en local** : **MediaMTX** (licence MIT) dans le `docker compose`
(`docker/mediamtx.yml`). L'hôte pousse en RTMP vers `{ingestUrl}?key={clé}` — une adresse
par direct, `live/{id}`, la clé passée à part pour ne jamais figurer dans le chemin de
lecture, qui est public. MediaMTX soumet chaque publication à `/api/live/hooks/auth`
(secret partagé, refus par défaut, clé comparée en temps constant, hôte revérifié en
base), puis prévient quand l'image arrive (`playback_key` écrit, direct lisible et listé)
et quand elle se perd (V10, `signal_lost_at`). `LiveSignalJob` termine un direct dont le
signal ne revient pas dans `app.live.signal-grace` (60 s), ou qui n'a jamais reçu
d'image (`abandon-after`, 5 min). `liveNow` ne liste plus que les directs dont l'image
circule. Essayé de bout en bout avec un vrai flux (ffmpeg → RTMP → HLS) : autorisation,
lecture, fausse clé refusée, fin automatique après la coupure.

Reste ouvert :

- **déployer** MediaMTX en production, derrière TLS (RTMPS, HLS en HTTPS), avec
  `LIVE_INGEST_URL`, `LIVE_PLAYBACK_BASE_URL` et `LIVE_HOOK_SECRET` ;
- **une seule qualité** : le flux est relayé tel que le téléphone l'envoie, sans
  déclinaison 240p/480p. L'application de l'hôte doit donc envoyer léger (480p) ; une
  déclinaison demanderait un transcodage par direct, coûteux en calcul ;
- terminer un direct (hôte ou modération) ferme le salon mais **ne coupe pas le flux**
  déjà connecté à MediaMTX : il faudra l'expulser par l'API de MediaMTX. En attendant,
  l'application de l'hôte arrête d'envoyer, et plus aucune publication n'est acceptée.

### R34 — Les cadeaux d'un live ne sont pas diffusés · Moyenne · Corrigé

`LiveActivityType` déclarait un type `GIFT` que rien n'émettait.

**Correctif appliqué** : `sendGift` annonce le cadeau aux spectateurs quand il est offert
pendant un direct. L'annonce est **silencieuse en cas d'échec** : le cadeau est déjà
enregistré et le grand livre écrit, faire échouer un don parce que l'animation n'a pas pu
être diffusée serait absurde — et coûteux, puisque l'argent a bougé.

Seul l'identifiant de l'envoi circule ; l'abonné recharge le cadeau en base. Un montant
recopié dans un message d'animation n'aurait aucune valeur probante, et le grand livre
reste la seule référence.

**Reste ouvert** : `live_streams.gift_total_xof` n'est pas alimenté. Ce compteur ne sert
qu'aux statistiques d'après-coup et sera rempli au même endroit le jour où l'on en aura
besoin.

### R35 — L'envoi push n'a jamais été essayé contre Firebase · Moyenne · Ouvert

`FcmPushSender` est écrit, compilé et branché derrière le profil `fcm`, mais **il n'a
jamais tourné contre le vrai service** : cela demande un projet Firebase et un compte de
service, qui n'existent pas encore. Les tests couvrent l'aiguillage — qui reçoit un push,
et ce qu'on fait d'un jeton refusé — avec une doublure, pas le dialogue avec FCM.

Ce qui reste donc à vérifier au premier branchement réel :

- la forme exacte du corps `messages:send` et la lecture du code d'erreur, prise dans
  `error.details[].errorCode` ;
- que les trois codes traités comme définitifs (`UNREGISTERED`, `INVALID_ARGUMENT`,
  `SENDER_ID_MISMATCH`) sont bien les bons. **Se tromper ici fait oublier des appareils
  valides**, et l'utilisateur cesse silencieusement de recevoir ses notifications ;
- le rafraîchissement du jeton d'accès sur une application qui tourne plusieurs jours.

Rien de tout cela n'empêche l'application de fonctionner : sans profil `fcm`, `NoPushSender`
se contente de ne rien envoyer.

### R36 — Les cadeaux ne comptent pas dans les classements · Faible · Ouvert — décision produit

Le score d'un classement est purement de l'engagement : vues, likes, commentaires. Les
cadeaux reçus n'y entrent pas, alors que `gift_sends` est daté et se prêterait au même
découpage par période.

C'est délibéré. Un classement où les cadeaux comptent est un classement **achetable** :
il suffirait d'acheter des pièces et de se les offrir depuis un second compte pour monter
au palmarès de sa ville. Pour une plateforme dont l'argument est de mettre en avant les
créateurs locaux, ce serait un défaut d'entrée de jeu.

À trancher côté produit, si l'on veut quand même reconnaître le soutien reçu :
- un **classement séparé** des créateurs les plus soutenus, affiché comme tel, qui ne se
  confond pas avec le palmarès d'audience ;
- ou l'inclusion dans le score, avec un plafond par donateur et l'exclusion des cadeaux
  entre comptes liés — ce qui suppose de savoir les détecter.

Les partages sont eux aussi absents, mais pour une raison technique et non de principe :
`share_count` est un compteur sans ligne datée, donc impossible à rattacher à une période.
Les faire compter demanderait une table d'événements de partage.

### R37 — On ne peut pas acheter de billet · Élevée · Corrigé

`tickets.payment_id` est obligatoire : aucun billet ne pouvait exister sans paiement, et
la mutation `buyTickets` n'était pas implémentée.

**Correctif appliqué** : `PaymentService.acheterDesBillets` réserve les places sous verrou,
lance le paiement, et `prendreActe` émet un billet par place à la confirmation de
l'opérateur. La vente est inscrite au grand livre au nom de l'organisateur, qui encaisse.

**Le remboursement est désormais engagé** à l'annulation d'un événement : un versement
sortant par *paiement* — qui a pris trois places a payé une fois et doit être remboursé une
fois. Il est exempté du minimum de retrait : bloquer un petit remboursement reviendrait à
garder l'argent de quelqu'un.

### R38 — Aucun opérateur Mobile Money n'est branché · Élevée · Ouvert — bloquant au lancement

Le circuit complet fonctionne — réservation, lancement, callback, crédit, idempotence —
mais **aucun franc ne circule**. `MobileMoneyGateway` n'a que deux implémentations : un
simulateur de développement et un refus franc hors développement.

Les API d'Orange Money et de Moov Money sont propriétaires, sous contrat opérateur, sans
spécification publique. Les brancher demande, pour chacun :

- le contrat et les identifiants marchands ;
- une classe implémentant `MobileMoneyGateway`, activée par un profil — rien d'autre à
  changer dans le reste du code ;
- le **format réel de leur callback**, que `PaymentCallbackController` devra accepter : il
  attend aujourd'hui `{externalRef, status}` et un en-tête `X-Callback-Secret`, choisis par
  nous. Les opérateurs imposeront le leur, souvent avec une signature plutôt qu'un secret
  partagé.

Le choix d'échouer franchement hors développement est volontaire : laisser croire à un
acheteur que son paiement est lancé alors que rien n'a quitté le serveur le ferait attendre
une confirmation qui n'arriverait jamais.

**Avant toute mise en production** : renseigner `app.payment.callback-secret`. Sans lui,
l'endpoint refuse tout — c'est le bon défaut, mais il rend la billetterie muette.

### R39 — Un remboursement ne retourne pas à sa source · Moyenne · Ouvert

`payments` ne conserve pas le numéro qui a payé : seul le compte est connu. Un
remboursement part donc vers le **numéro du compte**, et non vers celui qui a été débité.

Dans l'immense majorité des cas c'est le même. Mais quelqu'un qui paie avec le Mobile Money
d'un proche verrait le remboursement arriver sur son propre numéro, pas sur celui qui a
avancé l'argent. La plateforme s'acquitte de sa dette ; le règlement entre les deux
personnes lui échappe.

Deux façons d'y remédier, à trancher :
- **conserver le numéro payeur** sur le paiement. Une colonne de plus, et une donnée
  personnelle supplémentaire à justifier auprès de la CIL (R16) — elle n'a d'usage que pour
  le remboursement ;
- **demander le numéro au moment du remboursement**, ce qui suppose que l'acheteur revienne
  sur l'application, alors qu'un événement annulé est précisément ce qui l'en éloigne.

La première paraît meilleure : l'information existe déjà au moment du paiement, et la
redemander plus tard échoue souvent.

### R40 — Un versement bloqué en traitement demande une reprise à la main · Moyenne · Ouvert

`PayoutService.engager` passe le versement en `PROCESSING` **avant** d'appeler l'opérateur,
et le job ne reprend que les `REQUESTED`. C'est volontaire : si l'appel échoue à mi-chemin —
la requête est partie, la réponse s'est perdue —, reprendre le versement risquerait de
l'envoyer deux fois. Or verser deux fois est l'erreur qu'on ne peut pas rattraper.

Conséquence : un versement dont la réponse s'est perdue reste en `PROCESSING` indéfiniment,
et la somme reste débitée des gains du créateur. **Il faut alors aller voir chez
l'opérateur** si l'argent est parti, puis conclure à la main.

Ce qu'il manque pour l'automatiser : une **requête d'état** auprès de l'opérateur
(`MobileMoneyGateway.etat(reference)`), interrogée par un job pour les versements en
traitement depuis trop longtemps. Impossible à écrire sans la documentation d'un opérateur
réel (R38). En attendant, une alerte sur les versements anciens en `PROCESSING` est le
minimum à prévoir en exploitation.

### R41 — Les messages privés ne sont pas analysés automatiquement · Faible · Assumé

`ModerationScreeningJob` n'envoie au fournisseur d'analyse que des contenus **déjà
publics** : légende et transcription d'une vidéo, commentaire, titre d'un son. Un message
privé signalé n'est jamais soumis.

C'est délibéré. Envoyer des conversations privées à un service tiers serait un transfert de
données personnelles hors du Burkina (même famille que R16 et R22), sans commune mesure
avec le gain : un modérateur lira le message s'il le faut, ce qui reste une intrusion mais
interne, tracée, et décidée par un humain.

Conséquence : la file n'est pas pré-triée pour ce type de signalement. Les messages y
figurent, au même rang que le reste, et ne sont donc ni ignorés ni priorisés
automatiquement. Si l'expérience montre que le harcèlement en messagerie exige mieux, la
bonne réponse sera un analyseur **auto-hébergé**, comme celui envisagé pour le mooré et le
dioula (R22), et non l'envoi à un tiers.

### R42 — Aucun contenu n'est analysé avant publication · Moyenne · Traité, désactivé par défaut

L'analyse automatique ne se déclenche qu'**après un signalement**. Rien n'est examiné à la
publication : une vidéo ou un commentaire est visible tant que personne ne le signale.

Pour l'essentiel des contenus, c'est un choix défendable — modérer a priori coûte cher,
retarde la publication, et se trompe souvent. Mais il laisse passer sans délai les cas les
plus graves, ceux qu'un signalement met parfois des heures à faire remonter.

Correctif prévu, par ordre d'utilité :
- analyser **les commentaires à l'écriture**, le texte étant déjà là et l'appel court ;
- analyser **légende et transcription d'une vidéo** à la fin du transcodage, où un appel de
  plus ne coûte rien ;
- laisser le reste au signalement.

Dans tous les cas la règle 4.6 tient : l'analyse ne bloque pas, elle place le contenu en
tête de la file des modérateurs. Bloquer automatiquement une taquinerie rakiré serait
exactement l'erreur que cette règle existe pour empêcher.

**Traité** (le 2026-09-26), derrière `app.moderation.screen-on-publish`, **désactivé par
défaut**. La tâche de pré-tri reprend toutes les 30 secondes, dans une fenêtre de 24 h et
par lots bornés, les commentaires visibles, les légendes des vidéos publiques puis leurs
transcriptions quand elles arrivent. Aucun appel externe pendant la publication elle-même,
et un fournisseur indisponible ne perd rien : le contenu est repris au passage suivant. Un
avis inquiétant crée un signalement **automatique** (sans auteur, `Report.automatic`), dont
le motif suit la catégorie — un contenu sexuel impliquant un mineur devient une mise en
danger d'un enfant, donc en tête de file. Rien n'est bloqué.

**Reste à décider** : l'activation en production. Elle envoie à OpenAI, hors du Burkina,
**tous** les commentaires et légendes et transcriptions publics, et non plus seulement les
contenus signalés — à porter à la saisine de la CIL (R16) avant d'activer.

### R43 — L'auteur d'une proposition d'alliance est conservé · Faible · Assumé

`rakire_alliance_suggestions.suggested_by` garde l'identifiant de qui propose. Proposer une
alliance n'est pas en déclarer l'appartenance — on peut proposer celle de ses voisins, ou
celle qu'on a entendue à un mariage. Mais rapprocher une personne de deux noms de groupes
**peut se lire comme un indice**, et c'est exactement ce que la règle 4.1 protège.

Trois garde-fous ont été retenus plutôt que de renoncer à l'information :

- le type GraphQL `AllianceSuggestion` **n'expose aucun auteur**, y compris aux
  modérateurs via l'API ; il n'est lisible qu'en base ;
- `ON DELETE SET NULL` : un compte supprimé emporte le lien, la proposition demeure ;
- une seule proposition en attente par personne, ce qui limite l'accumulation d'indices.

L'alternative examinée était de rendre les propositions **anonymes**. Elle colle au plus
près de la règle, mais retire toute lutte anti-spam et toute possibilité de demander une
précision à qui propose — or une alliance mal formulée se corrige en parlant à son auteur.
Le choix a été fait en connaissance de cause ; il se révise si l'usage montre un risque.

À porter à la saisine de la CIL (R16) au même titre que le reste.

### R44 — La liste des conversations fait trois requêtes par conversation · Moyenne · Traité

`MessagingService.mesConversations` relit, pour **chaque** conversation de la page, la
conversation elle-même, la part du lecteur (dernière lecture, sourdine) et le compte de
ses non-lus : soixante requêtes pour une page de vingt. Même famille que R6, sur un écran
que l'on rouvre souvent.

Sans effet visible aujourd'hui, avec quelques conversations par compte. Au lancement, c'est
l'écran « Messages » de chaque utilisateur actif, à chaque ouverture.

Correctif prévu : une seule requête pour les parts du lecteur (`where conversation_id in
(...) and user_id = :moi`), une seule pour les conversations, et un décompte des non-lus
**groupé** (`group by conversation_id`) — trois requêtes par page au lieu de trois par
conversation. Un test comptant les requêtes, sur le modèle de `UserFieldsBatchingTest`,
empêchera la régression.

**Traité** (le 2026-09-26). C'était en réalité **quatre** requêtes par conversation (la
conversation, ma part, l'autre membre, les non-lus). La page coûte désormais cinq requêtes
au total, quelle que soit sa taille : les identifiants, les membres de toutes les
conversations, les conversations, les derniers messages et les non-lus **groupés** — chaque
message y est comparé à la dernière lecture de sa propre conversation, par une jointure
sur ma part. `ConversationListBatchingTest` échoue si le nombre de requêtes croît avec la
taille de la page, et vérifie l'exactitude des compteurs regroupés.

### R45 — Offrir un cadeau ne vérifiait ni les comptes, ni les blocages, ni le contexte · Élevée · Corrigé

Relevé en branchant les cadeaux dans l'application (le 2026-09-26). Le cœur de `sendGift`
était juste — verrous dans un ordre fixe, grand livre, une transaction —, mais tout ce qui
précède le mouvement d'argent manquait :

- **statut des comptes** : un compte banni, dont le jeton reste valide quinze minutes,
  pouvait encore offrir, et l'on pouvait offrir à un compte banni (règle 4.4) ;
- **blocages** : quelqu'un de bloqué pouvait continuer d'envoyer des cadeaux, donc des
  notifications — un moyen de harcèlement ;
- **contexte** : `videoId`, `liveId`, `duelId` n'étaient pas rapprochés du destinataire.
  On pouvait annoncer un cadeau dans le **direct d'un autre** que celui qui le recevait ;
- **quantité** sans plafond, et **aucune notification** au destinataire ;
- **âge** : ni l'achat de pièces ni l'envoi de cadeaux n'exigeaient d'âge, alors que la
  règle 4.1 prévoit des restrictions pour les paiements ;
- `Gift.iconUrl`, champ obligatoire, **n'avait pas de résolveur** : la requête `gifts`
  aurait échoué dès le premier cadeau en base, invisible tant que le catalogue était vide.

**Correctif** : comptes relus et exigés actifs, blocages dans les deux sens (`USER_BLOCKED`),
contexte rapproché du destinataire (vidéo publiée de lui, direct en cours de lui, duel où
il figure), quantité de 1 à 100, notification `GIFT` après validation. Nouvel âge
`app.auth.min-spending-age` (**18 ans**, décision produit) pour acheter des pièces et
offrir, avec un code dédié `AGE_RESTRICTED` — `UNDERAGE` désigne l'âge d'inscription et
s'affichait comme tel. L'achat relit aussi le statut du compte. Résolveurs `iconUrl` et
nouveau champ `code`. `GiftServiceTest`, `GiftCatalogGraphQlTest`.

### R46 — Le camp choisi dans un salon rakiré touche à l'appartenance · Élevée · Encadré — avis CIL avant production

Décidé le 2026-09-28 : dans un **salon rakiré** (deux hôtes, un par côté d'une alliance, un
modérateur), chaque personne peut dire de quel côté elle se range. C'est une exception à la
règle 4.1, voulue par le responsable du projet : la fierté d'appartenance fait partie de la
culture, et c'est elle que la rakiré met en jeu.

Le risque est double :

- **juridique** : l'origine ethnique est une donnée sensible pour la loi burkinabè sur les
  données personnelles (loi 001-2021/AN), dont le traitement est en principe interdit hors
  exceptions encadrées. Même éphémère, afficher un camp est un traitement ;
- **de sécurité** : une liste des utilisateurs par groupe, si elle venait à exister, serait
  dangereuse en cas de fuite, de piratage ou de réquisition, dans un contexte où certaines
  communautés sont stigmatisées.

Garde-fous, tous obligatoires :

- choix **facultatif**, « juste écouter » toujours proposé, jamais présélectionné ;
- **aucune conservation** : le camp vit en mémoire le temps du salon, n'est écrit ni en
  base, ni dans les journaux, ni dans les événements diffusés au-delà du salon ; il n'est
  pas rattaché au compte après le direct, ni rappelé au salon suivant ;
- **aucune statistique par personne**, aucun historique ; seuls des totaux par camp,
  pendant le salon ;
- un salon n'ouvre que sur une **alliance active** du catalogue (R31), avec le
  **consentement des deux hôtes** et un **modérateur** présent ;
- signalement possible de tout propos, comme partout (règle 4.6).

Reste à faire : **avis de la CIL** sur ce traitement avant toute mise en production. Un test
automatique devra vérifier qu'aucune table, aucun journal ni aucun événement persistant ne
contient le camp.

## Revue du 26/09/2026

Relecture complète du registre contre le code.

- **R3 corrigé** : `AuthRateLimiter` limite `requestOtp` et `verifyOtp` par adresse IP et
  par numéro, avec des compteurs partagés par Redis (R14).
- **R4 partiel** : le statut du compte est relu en base à l'ouverture des connexions
  WebSocket (`ActiveAccountAuthenticationManager`), aux paiements, aux retraits, et à toute
  décision de modération ou de gouvernance (`ModeratorGuard`). Les autres opérations
  (publier, commenter, écrire) restent possibles jusqu'à l'expiration du jeton, soit quinze
  minutes au plus : acceptable tant que la durée de vie du jeton reste courte.
- **R18 corrigé** : `SignatureMediaValidator` vérifie le format réel, par signature, pour
  **tous** les usages — vidéo, avatar, affiche d'événement, photo et son de la messagerie —,
  et c'est le type réel qui est confronté à la liste blanche de l'usage.
- **R20 corrigé** : une vidéo non publique est produite en un **MP4 unique**, servi par URL
  signée, et non en HLS ; il n'y a plus de segments à signer.

Reste à traiter : R21, avant toute mise à l'échelle. Les préalables au lancement hors du code : saisine de la CIL (R16, R22, R42),
régénération des secrets (R2), catalogue des alliances (R31), opérateur Mobile Money (R38),
serveur de diffusion (R33).
- **R29 corrigé** (même jour) : `followers` et `following` séparent à leur tour première page
  et page suivante. `FollowListsGraphQlTest` parcourt les deux listes page par page par de
  vrais appels GraphQL ; l'ancien code y répondait `INTERNAL_ERROR` dès la première page.
  Seul reste un `:apresCompte is null` dans la recherche de comptes : il porte sur un
  entier, que PostgreSQL sait typer, et la recherche fonctionne.
- **R5 corrigé** (même jour) : profondeur maximale 15 et complexité maximale 5 000
  (`app.graphql.*`, `GraphQlLimitsConfig`). La complexité est **pondérée par la taille des
  listes** — chaque champ portant `first` compte autant de fois qu'il demande d'éléments —,
  sans quoi trois `videos(first: 50)` imbriqués, peu profonds, passeraient. Les requêtes de
  l'application restent sous 12 niveaux et vers 2 300 au plus. `GraphQlLimitsTest` vérifie
  qu'une page de vingt duels passe, et que les deux attaques sont refusées pour la bonne
  raison.
- **R9 corrigé** (même jour) : `NOT_FOUND` avec un message en français au lieu d'une
  `NoSuchElementException`. Pas de création à la volée : une lecture ne doit pas écrire,
  surtout dans ce qui touche à l'argent. Le champ restant non nul dans le schéma, l'erreur
  remonte jusqu'à `me` — acceptable pour un cas qui ne doit pas se produire.
- **R28 corrigé** (même jour) : `NotificationService.notifierUnLike`. Tant que la
  notification n'est pas lue, les likes d'une même vidéo s'y **regroupent** (« Kouka et
  2 autres personnes ont aimé votre vidéo »), sans nouveau push ; une même personne n'y
  compte qu'une fois et ne relance pas de notification pour la même vidéo avant 24 heures,
  même après lecture. Le groupe garde sa place dans la boîte. `LikeNotificationGroupingTest`.

