# Rakiré

Plateforme de vidéos courtes pour le Burkina Faso, dont la **rakiré** — la parenté à
plaisanterie — fait l'identité. Backend Java 21 / Spring Boot, API GraphQL.

Le projet s'est d'abord appelé « tiktak ». Il n'en reste rien : base `rakire_db`,
préfixe Redis `rakire`, notifications push titrées « Rakiré ».

Backend Spring Boot 3.5 / Java 21 / PostgreSQL de la plateforme de vidéos courtes.

## Démarrage

1. Créer une base PostgreSQL (13+) vide.
2. Variables d'environnement :
   - `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
   - `JWT_SECRET` et `OTP_PEPPER` : chacun généré avec `openssl rand -base64 32`
     (obligatoires, l'application refuse de démarrer sans eux)
   - `SPRING_PROFILES_ACTIVE=dev` en local : les SMS OTP sont alors écrits dans les logs
   - `GRAPHIQL_ENABLED=true` en local pour tester sur `/graphiql`
3. `mvn spring-boot:run` : Flyway applique les migrations au démarrage.

## Authentification

1. `requestOtp(phone)` : code à 6 chiffres envoyé par SMS (valable 5 min).
2. `verifyOtp(phone, code, registration?)` : pour un nouveau numéro, la première tentative
   sans `registration` renvoie `REGISTRATION_REQUIRED` ; on renvoie alors la même requête
   avec le profil. Réponse : jeton d'accès (15 min) + jeton de rafraîchissement (30 j).
3. Appels suivants : en-tête `Authorization: Bearer <accessToken>`.
4. `refreshToken(refreshToken)` avant expiration ; chaque jeton de rafraîchissement
   ne sert qu'une fois (rotation). L'app doit sérialiser ses rafraîchissements.
5. `logout` révoque la session de l'appareil.

## Stockage des fichiers

Trois buckets, aux rôles volontairement séparés :

| Bucket | Accès | Contenu |
|---|---|---|
| `rakire-uploads` | **privé** | fichiers bruts envoyés par l'app, supprimés au bout de 7 jours s'ils ne servent pas |
| `rakire-media` | **public** (CDN) | fichiers traités et validés, visibles de tous |
| `rakire-media-private` | **privé** | fichiers traités des contenus à accès restreint, servis par URL signée |

Un fichier brut n'est jamais servi au public. Un bucket est public ou ne l'est pas : une
vidéo privée ne peut donc pas cohabiter avec celles que sert le CDN.

### En local

```
docker compose up -d
```

Un seul conteneur pour le stockage — SeaweedFS, API S3 sur le port 8333 — plus PostgreSQL.
Les trois buckets sont créés automatiquement au démarrage. Les identifiants locaux
(`rakire-local` / `rakire-local-secret`) sont factices et ne servent qu'ici ; il faut
malgré tout les déclarer dans `application-dev.yml` :

```yaml
app:
  storage:
    access-key: rakire-local
    secret-key: rakire-local-secret
```

### En production (Cloudflare R2)

Seules les valeurs changent, aucun code :

```
S3_ENDPOINT=https://<identifiant-de-compte>.r2.cloudflarestorage.com
S3_REGION=auto
S3_ACCESS_KEY=... 
S3_SECRET_KEY=...
MEDIA_BASE_URL=https://<domaine-du-cdn>
```

Penser à configurer côté R2 une règle de cycle de vie sur `rakire-uploads` (suppression
au-delà de 7 jours), en doublon du job planifié de l'application.

### Envoi d'un fichier

1. `requestVideoUpload(contentType, sizeBytes)` — ou `requestAvatarUpload` /
   `requestMessageMediaUpload` — renvoie un `UploadTicket`.
2. L'app envoie le fichier en **PUT** directement sur `uploadUrl`, avec le même
   `Content-Type` et **exactement** la taille annoncée : elle est signée dans l'URL, une
   taille différente est refusée par le stockage.
3. L'app renvoie `objectKey` dans la mutation de création, qui revérifie tout côté serveur.

L'URL est valable 15 minutes. Les tailles maximales par défaut — 25 Mo pour une vidéo,
5 Mo pour un avatar, 10 Mo pour un média de message — sont calées sur ce délai : au-delà,
l'envoi ne tiendrait pas dans la fenêtre sur un lien mobile. **L'application doit compresser
avant d'envoyer.**

*Limite connue : l'avatar vérifié n'est pas encore visible publiquement. La recopie du
bucket privé vers le bucket public attend la validation du format réel (R18).*

## Traitement des vidéos

`createVideo` crée la vidéo en `PROCESSING` ; un job reprend toutes les 30 secondes les
vidéos en attente, puis les publie.

1. **ffprobe** lit le fichier réel. Une vidéo sans flux vidéo — un fichier audio ou
   quelconque renommé en `.mp4` — passe en `REJECTED` : le type annoncé par le client ne
   prouve rien. Durée et dimensions sont contrôlées au passage.
2. **ffmpeg** produit les qualités `240p / 480p / 720p`, jamais au-dessus de la définition
   d'origine. Débits volontairement bas (400 / 800 / 1500 kbit/s) : le public vise des
   connexions lentes et chères.
3. La miniature et les qualités partent dans le bucket que dicte la visibilité.
4. La vidéo passe en `PUBLISHED`.

**HLS pour les vidéos publiques, MP4 unique pour les autres.** Une URL signée ne couvre
qu'un objet : les segments d'une playlist HLS ne seraient pas signés et la vidéo serait
illisible (R20). Les visibilités non publiques échangent l'adaptation du débit contre le
simple fait d'être lisibles.

ffmpeg et ffprobe doivent être installés et atteignables. Leur chemin se configure :

```
FFMPEG_PATH=/usr/bin/ffmpeg
FFPROBE_PATH=/usr/bin/ffprobe
```

Sous Windows après `winget install Gyan.FFmpeg`, un terminal déjà ouvert n'a pas le PATH à
jour — pointer alors sur le raccourci `ffmpeg.exe` créé par WinGet dans son dossier `Links`.

Le traitement est **mono-instance** : deux réplicas transcoderaient la même vidéo en double
(R21 dans `docs/RISQUES.md`).

## Sous-titres automatiques

Après publication, un job transcrit la piste audio et dépose un fichier WebVTT. La vidéo
**reste publiée même si la transcription échoue** : les sous-titres sont un plus, jamais
une condition.

| | |
|---|---|
| Fournisseur | OpenAI `whisper-1`, pour le **français** uniquement |
| Langues sans fournisseur | mooré, dioula — ces vidéos ne sont pas inscrites |
| Source enregistrée | `AUTO` — le créateur peut corriger |
| Budget | durée max par vidéo et plafond mensuel, tous deux en base |
| Échecs | 4 tentatives, recul doublé à chaque fois (5, 10, 20, 40 min) |

**Pourquoi whisper-1 et non un modèle gpt-4o** : c'est le seul modèle OpenAI qui renvoie du
WebVTT horodaté. Les modèles gpt-4o de transcription ne rendent que du texte — utile pour
`videos.transcript`, mais sans timings il n'y a pas de sous-titre affichable. Le modèle
reste configurable (`OPENAI_TRANSCRIBE_MODEL`) et le code s'adapte : sans horodatage, il
enregistre la transcription et n'écrit aucun sous-titre.

Clé API dans `application-dev.yml` en local, `OPENAI_API_KEY` en production :

```yaml
app:
  transcription:
    openai:
      api-key: sk-...
```

Sans clé, le fournisseur est simplement inactif — l'application démarre normalement et
aucune vidéo n'est inscrite.

Seule la **piste audio** part chez le fournisseur, en mono 16 kHz, et le fichier temporaire
est supprimé aussitôt. Ce transfert de données personnelles hors du Burkina est consigné en
**R22** et doit être validé avec la CIL avant le lancement public.

## Les fils

Quatre requêtes, toutes paginées par curseur (`first` plafonné à 50) :

| Requête | Accès | Classement |
|---|---|---|
| `forYouFeed` | public, personnalisé si connecté | score |
| `followingFeed` | authentifié | date de publication |
| `videosByHashtag` | public | date de publication |
| `offlineBundle` | authentifié | score, borné par un budget d'octets |

Le score de « Pour toi » combine trois choses :

- **l'engagement** — likes ×3, commentaires ×2, partages ×5, et le logarithme des vues,
  qui sont trop nombreuses pour peser autant que le reste ;
- **la prime de fraîcheur** — quelques points accordés à toute vidéo du seul fait d'être
  publiée. Sans elle, une vidéo neuve a tous ses compteurs à zéro, donc un score nul, et
  n'entre jamais dans le fil : seul ce qui a déjà été vu ailleurs y serait visible, et un
  créateur sans audience n'en obtiendrait jamais ;
- **la récence** — une décroissance qui divise le score par l'âge en heures, sans quoi le
  fil se figerait sur les succès du mois ;
- **le bonus « même ville »** — ×1,5 quand la vidéo vient de la ville du spectateur. C'est
  ce qui distingue la plateforme : sans lui, le fil serait générique.

Sont exclues : les vidéos du spectateur lui-même, celles des comptes bloqués dans un sens
ou dans l'autre, et tout ce qui n'est pas `PUBLISHED` + `PUBLIC`.

**Le score est matérialisé**, dans `videos.feed_score`, et rafraîchi par `FeedScoreJob`.
Calculé à la lecture, il n'aurait pu être porté par aucun index, et chaque page aurait trié
tout le mois. Le décalage entre deux recalculs ne se voit pas : la décroissance divise le
score par l'âge en heures élevé à la puissance 1,5, si bien que quelques minutes ne
déplacent rien.

**Le bonus « même ville » échappe à l'index** : il dépend du spectateur, pas de la vidéo.
La base remonte donc les `app.feed.head-size` meilleures selon le score matérialisé, et le
bonus est appliqué en mémoire sur cette tête de liste. Conséquence assumée : une vidéo
locale classée au-delà ne remonte jamais, et le fil s'arrête au bout de la tête.

Les vidéos déjà vues sont écartées quand Redis est actif, à partir des visionnages
enregistrés — le seul signal fiable.

`offlineBundle` sert l'économie de données : il remplit un budget d'octets avec les vidéos
les mieux classées, en comptant la **qualité la plus légère** — la seule qui ait un sens
pour du préchargement en Wi-Fi. Une vidéo dont la taille est inconnue est écartée plutôt
que comptée pour zéro : sur une connexion facturée au mégaoctet, dépasser le budget sans
prévenir coûte de l'argent à l'utilisateur.

La prime de fraîcheur s'efface au même rythme que le reste, la décroissance portant sur
tout le numérateur : une vidéo qui ne prend pas retombe d'elle-même en quelques heures,
une vidéo qui prend a eu le temps d'accumuler de l'engagement. C'est le seul réglage qui
décide de la visibilité d'un créateur sans audience — trop bas, il est invisible ; trop
haut, le fil se remplit de vidéos que personne n'apprécie (R27).

## Directs

Ouvrir un direct demande deux choses, vérifiées côté serveur : un compte autorisé à
diffuser (`liveEnabled`) et `app.auth.min-live-age`, fixé à 18 ans. Ce seuil est plus élevé
que partout ailleurs, et c'est délibéré : **un direct ne se rattrape pas**. Ce qui y est dit
est vu avant qu'un modérateur puisse intervenir, et rien ne permet de le retirer après coup.

La clé de diffusion est **rendue une seule fois**, à l'ouverture, et seul son condensat est
conservé. Qui la perd en redemande une : personne, pas même nous, ne peut la retrouver.

Le chat **n'est pas persisté** — le schéma l'annonce dès V1 : seuls l'essentiel et les
sanctions vont en base. Le persister ferait grossir sans fin une table que personne ne
relit. Les bannissements, eux, sont conservés.

Les spectateurs sont comptés par les abonnements eux-mêmes : l'arrivée et le départ
encadrent le flux, ce qui est la seule mesure fiable — un spectateur qui ferme
l'application ne prévient jamais. Chaque mouvement est annoncé aux autres, et le pic n'est
écrit en base que lorsqu'il est battu, pour ne pas mettre la table sous pression pendant
les gros directs.

`liveActivity` est un abonnement **public** : un direct se regarde sans compte. Écrire dans
le chat, en revanche, est une mutation et demande un compte.

Avec Redis, le chat et le compteur de spectateurs sont partagés entre toutes les instances.
Sans lui, le salon est coupé en autant de morceaux qu'il y a de serveurs et le nombre
affiché ne compte que les spectateurs du sien. Contrairement aux notifications et aux
messages privés, l'événement voyage **entier** sur le canal : le chat n'est pas persisté,
il n'y a rien à recharger — et il est public, donc rien de confidentiel n'y transite.

> **La vidéo ne circule pas encore.** Aucun serveur de diffusion n'est branché : `createLive`
> rend une clé que rien n'accepte, et `playbackUrl` reste nul (R33). Les cadeaux ne sont pas
> non plus émis dans l'activité du direct, faute de module monétisation (R34).

## Messagerie

Des conversations à deux, créées au premier message. Une **clé de paire ordonnée**, unique
en base, garantit qu'il n'en existe qu'une par couple : deux premiers messages simultanés,
un dans chaque sens, créeraient sinon deux conversations parallèles que plus rien ne
réunirait — chacun verrait la moitié de l'échange.

**Le droit d'écrire est revérifié à chaque message**, pas seulement à l'ouverture. Une
conversation déjà ouverte ne donne pas un droit acquis : un blocage, un changement de
préférence ou un anniversaire peuvent survenir entre deux messages.

`MessagingPolicy` superpose deux règles, la plus stricte l'emportant : sous
`app.auth.min-messaging-age`, seul un abonnement réciproque autorise l'échange, quelle que
soit la préférence du destinataire ; au-dessus, c'est `dmPolicy` qui décide. Un blocage,
dans un sens ou dans l'autre, ferme tout avant le reste.

Le défaut de `dmPolicy` est **MUTUAL** : deux inconnus ne peuvent pas s'écrire. C'est un
choix protecteur, verrouillé par un test.

Les trois motifs de refus — blocage, préférence, âge — renvoient **le même code**
`MESSAGING_NOT_ALLOWED`. Les distinguer dirait au client si sa cible l'a bloqué, ce qu'il
n'a pas à savoir. De même, un tiers qui tente de lire une conversation reçoit le code d'une
conversation inexistante : révéler qu'elle existe dirait déjà que ces deux personnes se
parlent.

Le compteur de non-lus ignore ses propres messages, et la sourdine est un réglage
personnel — elle ne s'impose pas à l'autre participant.

`messageReceived` déduit le destinataire du jeton et jamais d'un argument : sans cela, il
suffirait de demander le flux de quelqu'un d'autre pour lire ses conversations. Les
messages traversent les instances par Redis, et le canal ne transporte que des
identifiants — le contenu d'une conversation privée n'a pas à circuler sur un canal
partagé.

> **Pièces jointes (image, vocal) : pas utilisables en l'état.** Leur URL est construite
> avec l'adresse publique du CDN alors que le fichier reste dans le bucket privé (R32). Le
> texte et le partage de vidéo, eux, sont complets.

## Duels rakiré

C'est la fonction qui distingue la plateforme, et la plus encadrée.

**Un duel n'existe que si les deux parties l'acceptent.** Il naît en attente : tant que
l'adversaire n'a pas répondu, il n'y a qu'une proposition. Accepter demande de fournir sa
propre vidéo de réponse — le consentement se matérialise par un acte, pas par un bouton.
Passé `app.rakire.invitation-ttl`, l'invitation expire : **le silence ne vaut jamais
accord**.

**Un duel référence une alliance, jamais l'appartenance de quiconque.** Aucune table, aucun
champ, aucune requête de ce module ne touche à l'ethnie ou à l'appartenance d'un
utilisateur. Le défieur choisit l'alliance sous laquelle il place la taquinerie ; son
adversaire accepte ou refuse ce cadre.

Un seul défi en attente à la fois vers la même personne : sans cette limite, l'exigence de
consentement se retournerait en moyen de harcèlement, puisqu'il suffirait de redéfier sans
fin. Les vidéos engagées doivent être publiques — un duel est regardé et voté, et y
engager une vidéo privée la rendrait visible par ce détour.

Le vote : une voix par personne, garantie par la clé primaire `(duel, votant)` et non par
une lecture préalable, qui laisserait passer deux votes simultanés. Les participants ne
votent pas. **L'égalité ne désigne aucun gagnant** — la rakiré est un jeu de taquineries,
pas un classement.

`RakireDuelJob` fait avancer ce que plus personne ne touche : il expire les invitations
sans réponse et clôture les votes terminés. Sans lui, les deux états resteraient figés sans
que l'utilisateur comprenne pourquoi.

`duelScoreUpdated` est un abonnement **public** : exiger un compte pour suivre un score
écarterait précisément le public qu'un duel rassemble. Il ne transporte que des
identifiants et traverse les instances par Redis — un duel très suivi répartit ses
spectateurs sur tous les serveurs.

> **Avant tout lancement** : les tables `rakire_groups` et `rakire_alliances` sont
> **vides**, donc aucun duel n'est possible. Ce catalogue est une donnée culturelle, à
> établir par des modérateurs locaux qui connaissent les codes, pas à inventer ici (R31).

## Duels rakiré

C'est la fonction qui distingue la plateforme, et la plus encadrée.

**Un duel n'existe que si les deux parties l'acceptent.** Il naît en attente : tant que
l'adversaire n'a pas répondu, il n'y a qu'une proposition. Accepter demande de fournir sa
propre vidéo de réponse — le consentement se matérialise par un acte, pas par un bouton.
Passé `app.rakire.invitation-ttl`, l'invitation expire : **le silence ne vaut jamais
accord**.

**Un duel référence une alliance, jamais l'appartenance de quiconque.** Aucune table, aucun
champ, aucune requête de ce module ne touche à l'ethnie ou à l'appartenance d'un
utilisateur. Le défieur choisit l'alliance sous laquelle il place la taquinerie ; son
adversaire accepte ou refuse ce cadre.

Un seul défi en attente à la fois vers la même personne : sans cette limite, l'exigence de
consentement se retournerait en moyen de harcèlement. Les vidéos engagées doivent être
publiques — un duel est regardé et voté.

Le vote : une voix par personne, garantie par la clé primaire `(duel, votant)`. Les
participants ne votent pas. **L'égalité ne désigne aucun gagnant** — la rakiré est un jeu
de taquineries, pas un classement.

`duelScoreUpdated` est un abonnement **public** et traverse les instances par Redis.

### Le catalogue des alliances

Le catalogue est une **donnée culturelle**, tenue par des modérateurs locaux. Le code
fournit la gouvernance, jamais le contenu.

Un groupe porte un **type** — `ETHNIE`, `PATRONYME`, `LOCALITE` : la parenté à plaisanterie
ne lie pas que des ethnies, et les confondre rendrait certaines alliances inexprimables.

Une alliance porte ses **sources** — sans provenance, ce n'est qu'une affirmation — et ses
**sujets interdits**, publics : on doit savoir où s'arrête la taquinerie avant de publier,
pas après avoir été signalé.

| Mutation | Qui | Effet |
|---|---|---|
| `proposeRakireAlliance` | tout compte | entre dans une file, **ne publie rien** |
| `reviewAllianceSuggestion` | modérateur | retient ou écarte — retenir **ne crée rien** |
| `createRakireAlliance` | modérateur | crée, toujours **inactive**, sources exigées |
| `activateRakireAlliance` | modérateur | met en service après validation du comité |
| `suspendRakireAlliance` | modérateur | retire, **motif obligatoire** |

Créer et valider sont deux actes distincts, même pour un modérateur : les confondre
rendrait la relecture impossible. Chaque décision est journalisée en **ajout seul** — une
alliance suspendue puis réactivée laisse voir les deux.

**Suspendre a un effet immédiat.** Les duels en attente sont annulés : leur cadre a disparu
et personne n'a encore consenti. Les duels en cours sont **masqués** et leur vote fermé —
les annuler effacerait un échange déjà public, et laisser voter donnerait un résultat bâti
sur les seuls votes antérieurs à la suspension. La ligne demeure : une décision contestée
doit pouvoir être réexaminée sur pièces.

Les participants reçoivent un message **neutre** : un duel a été retiré. Jamais pourquoi,
jamais au nom de quel groupe — ce serait désigner des personnes pour une décision qui porte
sur un catalogue.

> **Le catalogue est vide** (R31), et aucune migration ne le remplira. La liste initiale
> est à établir et à saisir par le comité de modération. Aucune donnée en dur ne sera
> ajoutée au code.

## Sons réutilisables

La bande son de chaque vidéo **publique** est extraite au transcodage et devient un `Sound`
que d'autres peuvent reprendre. La vidéo d'origine est rattachée à son propre son, et
compte comme première reprise : un son à zéro n'apparaîtrait jamais dans les tendances.

Elle est extraite en AAC 128 kbit/s stéréo, et non avec `extractAudio` qui sert à la
transcription — celle-ci produit du mono 16 kHz, inécoutable. Un son que d'autres vont
reprendre doit rester agréable à l'oreille.

**Rien n'est extrait dans deux cas** : d'une vidéo qui n'est pas publique, car le contenu
fuirait par sa bande son ; et d'une vidéo qui reprend déjà le son de quelqu'un d'autre, ce
qui reviendrait à le republier sous un nouveau nom. Un échec d'extraction n'empêche jamais
la publication : la vidéo est l'essentiel, le son réutilisable est un bonus.

| Requête | Accès | Classement |
|---|---|---|
| `trendingSounds` | public | nombre de reprises |
| `searchSounds` | public | nombre de reprises |
| `sound` | public | — |
| `renameSound` | propriétaire | — |

`useCount` est dénormalisé — c'est lui qui classe les tendances, jamais un `COUNT(*)`. Il
est ajusté quand une vidéo reprend un son et quand elle est retirée, et ne descend jamais
sous zéro : une suppression rejouée ne doit pas fausser durablement le classement.

Le renommage est réservé au propriétaire **et aux seuls sons originaux** : le titre d'un
morceau sous licence ou fourni par un artiste partenaire vient du contrat. Un tiers reçoit
le même code qu'un son inexistant, pour ne pas révéler qui possède quoi.

La recherche compare un **préfixe** en minuscules : sans index adapté, un `%terme%`
imposerait un parcours complet de la table à chaque frappe. Un terme d'un seul caractère ne
déclenche rien.

## Modération

Tout compte peut signaler n'importe quel contenu — c'est la condition pour que chacun
puisse l'être (règle 4.6). Lire la file et trancher sont réservés aux modérateurs.

**L'auteur d'un signalement n'est jamais exposé.** Il est conservé en base pour l'enquête,
mais aucun champ GraphQL ne le rend : le révéler exposerait à des représailles qui
décourageraient tout signalement.

Signaler deux fois la même chose ne compte qu'une fois. Sans ce garde-fou, signaler en
boucle ferait remonter n'importe quoi en tête de file, et le signalement deviendrait une
arme.

La file est ordonnée **`CHILD_SAFETY` d'abord**, puis par ancienneté. Ce n'est pas une
préférence d'affichage mais une règle.

### Les décisions

| Action | Effet |
|---|---|
| `NO_ACTION` | le signalement est clos, le contenu reste |
| `HIDE_CONTENT` | masqué, la ligne demeure |
| `REMOVE_CONTENT` | retiré, la ligne demeure |
| `SUSPEND_USER` / `BAN_USER` | vise **l'auteur** du contenu, pas le contenu |
| `TERMINATE_LIVE` | coupe un direct en cours |

**Rien n'est effacé.** Les signalements font référence au contenu, et une décision
contestée doit pouvoir être réexaminée sur pièces. Chaque décision est consignée dans
`moderation_results` au nom de son auteur : l'historique doit dire qui a décidé quoi, pas
seulement ce qu'il en est résulté.

Trancher une fois clôt tous les signalements visant la même cible — vingt personnes qui
signalent la même vidéo ne demandent pas vingt décisions.

### L'assistance automatique

`ContentModerator` analyse le texte d'un contenu signalé et **place le signalement dans la
file**. Elle ne supprime rien, ne suspend personne, ne bannit personne.

Cette limite n'est pas une précaution de principe : la plateforme repose sur la **rakiré**,
et une taquinerie rituelle entre alliances reconnues a toutes les apparences du harcèlement
pour un classificateur généraliste, entraîné ailleurs et sur d'autres usages. Le suivre
aveuglément reviendrait à supprimer ce qui fait l'identité du service. Seuls des modérateurs
locaux qui en connaissent les codes peuvent faire la différence.

L'implémentation OpenAI réutilise la clé de la transcription. Sans clé, `NoContentModerator`
prend sa place : la file n'est pas pré-triée, et la modération humaine fonctionne seule.

L'analyse tourne dans un **job**, pas dans la mutation : signaler un contenu ne doit pas
attendre la réponse d'un service tiers, sur un réseau lent comme sur un bon.

> **Les messages privés ne sont jamais soumis** à un service externe (R41), et rien n'est
> analysé avant publication (R42).

## Retraits et remboursements

C'est le sens où **l'argent quitte la plateforme**, et le seul endroit où une erreur ne se
rattrape pas par une écriture inverse : il faudrait redemander la somme à quelqu'un qui l'a
déjà reçue. Deux principes en découlent.

**Les gains sont débités dès la demande**, pas au versement. Sans cela, un créateur
demanderait trois retraits de tout son solde avant que le premier n'aboutisse.

**Un versement raté rend la somme** par une écriture au grand livre, jamais en effaçant la
précédente : le grand livre est en ajout seul, et l'historique doit montrer que l'argent est
parti puis revenu.

Le passage en `PROCESSING` **précède** l'appel à l'opérateur, et le job ne reprend que les
`REQUESTED`. Si l'appel échoue à mi-chemin, le versement reste bloqué et se règle à la main
(R40). C'est délibéré : un versement bloqué est un ennui, un versement double est une perte.

Conditions d'un retrait, toutes vérifiées côté serveur :

| Contrôle | Pourquoi |
|---|---|
| Statut du compte **relu en base** | un jeton reste valide un quart d'heure après un bannissement, et ce quart d'heure suffirait à vider un solde |
| `app.payout.min-age` (18 ans) | un paiement sortant engage la plateforme |
| `app.payout.min-amount-xof` | chaque versement coûte des frais ; en dessous d'un seuil, il coûterait plus qu'il ne rapporte |

L'annulation d'un événement engage un remboursement **par paiement** et non par billet :
qui a pris trois places a payé une fois. Le minimum de retrait ne s'y applique pas —
bloquer un petit remboursement reviendrait à garder l'argent de quelqu'un.

> Le remboursement part vers le **numéro du compte**, pas vers celui qui a payé : ce dernier
> n'est pas conservé (R39).

## Paiements Mobile Money

L'achat se fait en **deux temps**, parce que les opérateurs travaillent ainsi : on lance la
demande, l'utilisateur valide sur son téléphone, l'opérateur nous rappelle plus tard.
**Rien n'est crédité avant ce rappel** — la mutation rend un paiement en attente, jamais
des pièces.

**Les places de spectacle sont réservées dès le lancement**, sous verrou sur le tarif, et
non à la confirmation. Sans cela, deux acheteurs peuvent partir sur la dernière place et le
second échouerait *après* avoir payé. Mieux vaut refuser avant de prendre l'argent. Une
tentative abandonnée est rendue par `PaymentExpiryJob`, dont le délai est volontairement
large : expirer trop tôt laisserait un acheteur débité par l'opérateur sans rien recevoir.

### Le callback, point le plus exposé

`POST /api/payments/callback` est appelé depuis l'extérieur et crédite de l'argent. Trois
protections, toutes nécessaires :

- **secret partagé** dans `X-Callback-Secret`, comparé en **temps constant** — une
  comparaison ordinaire s'arrête au premier caractère différent et laisse deviner le secret
  caractère par caractère ;
- **idempotence** par `external_ref`, avec verrou sur le paiement : les opérateurs rejouent
  leurs appels jusqu'à recevoir un accusé, et deux rappels simultanés ne doivent pas lire
  tous deux un paiement « en attente » ;
- **refus par défaut** : sans `app.payment.callback-secret` configuré, l'endpoint refuse
  tout plutôt que de s'ouvrir.

Une référence inconnue reçoit quand même un `200` : un opérateur qui n'obtient pas d'accusé
réessaie indéfiniment. L'anomalie est journalisée pour enquête.

### Écritures

Tout mouvement suit `GiftService` (règle 4.3) : verrou sur les portefeuilles **dans un
ordre fixe par UUID** — ce qui empêche deux échanges croisés de s'attendre sans fin —, mise
à jour des soldes et écritures au grand livre, dans une seule transaction. Le grand livre
est en **ajout seul** : une correction s'y fait par une écriture inverse, jamais en
réécrivant l'historique.

Si le portefeuille de l'acheteur manque au moment de créditer, il est **ouvert** plutôt que
de faire échouer l'opération : l'argent a déjà quitté son compte, et refuser le crédit le
laisserait débité sans rien recevoir.

> **Aucun opérateur n'est branché** (R38). `MobileMoneyGateway` n'a qu'un simulateur de
> développement et un refus franc hors développement — laisser croire qu'un paiement est
> lancé alors que rien n'est parti serait pire qu'un refus lisible. Brancher Orange Money
> ou Moov Money demande leur contrat, leurs identifiants, et le format réel de **leur**
> callback, que l'endpoint devra accepter.

## Événements et billetterie

Un événement naît **en brouillon**, jamais en vente. L'organisateur doit pouvoir relire ses
tarifs : une erreur de prix sur un événement déjà en vente ne se rattrape qu'en
remboursant. `publishEvent` le met en vente, sans retour en arrière — des billets peuvent
partir aussitôt.

La liste publique d'une ville ne montre que les événements **publiés et à venir** : un
brouillon appartient à son organisateur, et l'affiche d'un événement passé n'intéresse
personne.

Les places restantes sont **calculées** à partir de `quantity` et `sold`, jamais stockées :
une troisième colonne à tenir à jour finirait par contredire les deux autres.

Le contrôle à l'entrée scanne le code du billet, qui est aléatoire et non devinable. **Un
billet ne se valide qu'une fois** — accepter un second passage laisserait entrer deux
personnes avec la même capture d'écran — et seul l'organisateur de l'événement concerné
peut valider. Un code inconnu et le billet d'un autre organisateur renvoient le même code
d'erreur.

Annuler un événement invalide les billets vendus. C'est volontairement fait avant tout
remboursement : laisser entrer avec le billet d'un événement annulé serait pire que de
rembourser en retard.

> **On ne peut pas encore acheter de billet** (R37). `tickets.payment_id` est obligatoire et
> `buyTickets` rend un `Payment` : l'émission appartient au module Mobile Money. Le
> remboursement des billets annulés en dépend également — un billet annulé non remboursé
> reste une dette envers l'acheteur.

## Classements

Par ville et par pays, sur la semaine ou sur le mois. `RankingJob` les recalcule une fois
par heure.

**Pourquoi un job et pas une requête à la lecture** : le score d'une période s'obtient en
agrégeant trois tables d'événements, dont `view_events`, la plus volumineuse de la base. Le
faire à chaque consultation d'un classement public mettrait la base à genoux ; une fois par
heure suffit largement pour un palmarès.

**Pourquoi pas les compteurs des vidéos** : ils sont cumulatifs depuis la publication,
alors qu'un classement hebdomadaire ne veut que la semaine. Seules les tables datées
permettent de découper le temps.

Le score se lit comme une échelle : une vue vaut 1, un like 10, un commentaire 20. Plus
l'acte coûte d'effort à celui qui le fait, plus il compte. Les trois poids sont réglables
dans `application.yml`.

| Portée | Regroupement |
|---|---|
| Ville | la **ville de publication de la vidéo** (`videos.city_id`) |
| Pays | le pays déclaré par le créateur — une vidéo n'en porte pas |

Un créateur qui publie depuis deux villes peut figurer dans les deux palmarès : ses vidéos
y ont bien été vues.

Chaque recalcul **efface puis réinsère** la période. Une mise à jour ligne à ligne
laisserait en place les créateurs sortis du palmarès, figés à leur ancien rang.

> **Les cadeaux n'entrent pas dans le score** (R36). Un classement où ils comptent est un
> classement achetable : il suffirait d'acheter des pièces et de se les offrir depuis un
> second compte. Les partages en sont absents aussi, mais pour une raison technique —
> `share_count` est un compteur sans ligne datée.

## Notifications push

L'envoi passe par l'interface `PushSender`, une implémentation par fournisseur — le même
principe que `SmsSender` : brancher un autre service revient à ajouter une classe.

**La différence est le traitement des échecs.** Un SMS d'authentification qui ne part pas
empêche de se connecter et doit échouer bruyamment ; un push manqué ne fait perdre qu'un
rappel. Sans fournisseur configuré, `NoPushSender` se tait, là où `UnconfiguredSmsSender`
lève une exception. Aucune erreur de push ne remonte à qui vient d'aimer une vidéo.

`FcmPushSender`, activé par le profil `fcm`, appelle FCM HTTP v1 :

```yaml
app:
  push:
    title: Rakiré              # PUSH_TITLE
    project-id: ${FCM_PROJECT_ID:}
    credentials-path: ${FCM_CREDENTIALS_PATH:}
    timeout: 10s
```

Seule l'obtention du jeton d'accès passe par la bibliothèque Google ; l'envoi lui-même est
un POST ordinaire, comme pour Twilio et OpenAI. Le SDK Firebase complet apporterait gRPC et
la moitié de Google Cloud pour un unique appel HTTP.

**Le fichier de compte de service n'est jamais commité** : chemin local en développement,
secret monté en production (règle 4.4).

Un jeton refusé **définitivement** — application désinstallée, jeton révoqué — est oublié.
Un échec passager, lui, ne fait jamais oublier un appareil : confondre les deux
déconnecterait silencieusement des utilisateurs valides. Le motif précis est lu dans
`error.details[].errorCode`, pas déduit du code HTTP.

La charge utile ne transporte que des identifiants — type, cible, numéro de notification —
de quoi ouvrir le bon écran. Elle traverse les serveurs de Google : le contenu reste dans
l'application.

**Le push suit l'application.** Une catégorie coupée dans la boîte ne produit aucune
notification, donc aucun push : recevoir sur son téléphone l'annonce d'un événement absent
de sa boîte serait incompréhensible. Le réglage `push` ne fait que retirer l'alerte sur
l'appareil, il n'ajoute jamais.

> Cette implémentation **n'a jamais tourné contre un vrai Firebase** (R35) : les tests
> couvrent l'aiguillage avec une doublure, pas le dialogue avec le service.

## Notifications

Une notification est écrite en base, puis diffusée aux abonnements WebSocket ouverts —
**après la validation de la transaction**. Une autre instance recharge la ligne en base
pour la distribuer et ne la trouverait pas encore si l'on publiait depuis la transaction
ouverte : le défaut serait invisible sur une seule instance.

`NotificationService.notifier` est **silencieuse par conception** : elle ne lève rien. Elle
est appelée depuis des opérations métier — s'abonner, aimer, commenter — dont le succès ne
doit pas dépendre d'elle. Faire échouer un like parce qu'une notification n'a pas pu être
écrite serait absurde. Deux cas sont écartés sans bruit : se notifier soi-même, et un
destinataire qui a coupé la catégorie.

**Le texte n'est pas stocké.** Il est composé à la lecture, dans la langue du destinataire,
à partir du type et du contenu JSONB. L'écrire à la création figerait la langue — que
l'utilisateur peut changer ensuite — et la formulation, qu'on ne pourrait plus corriger
sans réécrire l'historique de tout le monde.

Les libellés sont dans `src/main/resources/messages.properties`. Ajouter le mooré ou le
dioula est un fichier `messages_mos.properties` ou `messages_dyu.properties` de plus, sans
toucher au code ; une langue sans traduction retombe sur le français.

Sont branchés aujourd'hui : nouvel abonné, like, commentaire, réponse. Une réponse ne
produit qu'une notification par personne, même lorsque l'auteur de la vidéo est aussi celui
du commentaire.

Les jetons d'appareil sont conservés (`registerDevice`), mais **l'envoi push n'est pas
branché** : ce sera une implémentation de plus, sur le modèle de `SmsSender`.

## Redis

```bash
docker compose up -d redis
```

Trois usages, tous facultatifs et tous derrière la même propriété :

| Usage | Sans Redis | Avec Redis |
|---|---|---|
| Limitation de débit | compteurs par instance | compteurs partagés (R14) |
| Notifications temps réel | abonnés de l'instance émettrice | toutes les instances (R26) |
| Vidéos déjà vues | aucune mémoire | écartées du fil (R25) |

```yaml
app:
  redis:
    enabled: true          # REDIS_ENABLED
    key-prefix: rakire      # préfixe de toutes les clés
```

**À `false`, l'application fonctionne exactement comme avant** : c'est le défaut, pratique
en développement et utile comme porte de sortie si Redis tombe en production.

**Mais à `false` au-delà d'un seul réplica, trois choses deviennent fausses en silence** :
le quota de débit est multiplié par le nombre d'instances, le budget global de SMS avec
lui, et une notification n'atteint que les abonnés de l'instance qui l'a émise. Rien ne le
signale dans les journaux — d'où l'interrupteur unique plutôt qu'un par fonctionnalité, qui
laisserait déployer une combinaison à moitié correcte.

Ce que Redis contient est **reconstructible** : des compteurs, des identifiants, des
scores. Le conteneur local tourne donc sans persistance, en `allkeys-lru`. Une perte de
cache remontre quelques vidéos et remet des quotas à zéro ; elle ne perd aucune donnée, la
base restant la seule source de vérité.

Si Redis devient injoignable, la limitation de débit repart sur des compteurs locaux et les
notifications sont servies aux abonnés de l'instance. Ni ouverture complète, ni blocage
complet : laisser passer ouvrirait la porte à la fraude au SMS surtaxé, tout refuser
empêcherait quiconque de se connecter.

## Fournisseurs de SMS

L'envoi passe par l'interface `SmsSender`. Une implémentation par fournisseur, choisie par
profil, et **aucun autre fichier du projet ne connaît le fournisseur** :

| Profils actifs | Implémentation | Comportement |
|---|---|---|
| `dev` | `DevLoggingSmsSender` | le code est écrit dans les journaux, aucun SMS |
| `dev,twilio` ou `twilio` | `TwilioSmsSender` | vrai SMS par l'API Twilio |
| aucun des deux | `UnconfiguredSmsSender` | échoue volontairement |

Les trois conditions sont exclusives, donc un seul bean existe quelle que soit la
combinaison. Pour brancher l'opérateur local, il suffira d'ajouter une classe sur le même
modèle : rien d'autre ne bouge.

Test sur un vrai téléphone :

```
mvn spring-boot:run "-Dspring-boot.run.profiles=dev,twilio"
```

avec, dans `application-dev.yml` (jamais commité) :

```yaml
app:
  sms:
    twilio:
      account-sid: AC...
      auth-token: ...
      from: "+1..."
```

En version d'essai, Twilio n'envoie qu'aux numéros vérifiés dans sa console. Le contenu du
message n'est jamais journalisé — il porte le code OTP — et le numéro l'est masqué.

## Protection des envois de SMS

Un SMS coûte de l'argent : quatre garde-fous encadrent `requestOtp`, tous réglables dans
`application.yml` sous `app.sms` et `app.rate-limit`.

| Garde-fou | Défaut | Erreur renvoyée |
|---|---|---|
| Pays desservis | `+226` uniquement | `SMS_COUNTRY_NOT_SUPPORTED` |
| Par adresse IP | 20 / heure | `TOO_MANY_REQUESTS` (avec `retryAfterSeconds`) |
| Par réseau (/24 en IPv4, /64 en IPv6) | 200 / heure | `TOO_MANY_REQUESTS` |
| Budget global d'envoi | 500 / heure, alerte à 80 % | `SMS_BUDGET_EXHAUSTED` |

`verifyOtp` est limité à 60 appels par heure et par adresse.

Le quota par réseau est volontairement plus large : chez les opérateurs mobiles, de
nombreux abonnés partagent une même adresse publique derrière le NAT. En IPv6 c'est
l'inverse — un seul abonné dispose d'un /64 entier — d'où le regroupement par préfixe.

**Derrière un CDN ou un proxy**, renseigner `app.rate-limit.trusted-proxies` avec ses
plages d'adresses. Sans cela l'en-tête `X-Forwarded-For` est ignoré et tout le trafic
paraît venir du proxy, donc partage un quota unique. À l'inverse, ne jamais y mettre de
plages en accès direct : n'importe qui pourrait alors annoncer une adresse différente à
chaque requête et vider les quotas de leur sens.

Les compteurs sont **en mémoire, donc propres à chaque instance** : avec plusieurs
réplicas, les quotas sont multipliés d'autant. Passer à Redis avant toute mise à l'échelle
(R14 dans `docs/RISQUES.md`).

## Abonnements temps réel (WebSocket)

Endpoint : `ws://<hôte>/graphql-ws`, protocole `graphql-transport-ws`.

Un navigateur ne peut pas poser d'en-tête `Authorization` sur une connexion WebSocket :
le jeton se transmet donc dans le **message `connection_init`**, avant tout abonnement.

```json
{ "type": "connection_init",
  "payload": { "Authorization": "Bearer <accessToken>" } }
```

- Jeton absent, malformé, expiré, ou compte suspendu / banni : la connexion est fermée
  avec le code **`4401`**, et aucun abonnement n'est possible.
- Le jeton n'est validé qu'à l'ouverture. Le statut du compte est relu en base à ce
  moment-là ; la connexion n'est donc pas coupée automatiquement si le jeton expire
  ensuite. L'application doit rafraîchir son jeton et **rouvrir la connexion**
  périodiquement.
- Un ping serveur est envoyé toutes les 30 s pour traverser les NAT des opérateurs
  mobiles, qui coupent vite les connexions inactives.

Le contrôle d'accès des abonnements passe par `SubscriptionAuthorizer`, **pas** par
`@PreAuthorize` : sur ce transport, `SecurityContextHolder` est alimenté par le handshake
HTTP, où aucun jeton ne circule (R12 dans `docs/RISQUES.md`). Les requêtes et mutations
HTTP, elles, continuent d'utiliser `@PreAuthorize`.

## Organisation

- `domain/<module>` : entités JPA (user, video, sound, rakire, live, messaging,
  notification, ranking, moderation, monetization, event, common) et `domain/enums`.
- `repository` : dépôts Spring Data.
- `service` : `GiftService` (modèle de référence pour tout mouvement d'argent)
  et `ViewEventRecorder` (insertion par lots dans la table partitionnée `view_events`).

## Règles

- Le schéma n'évolue que par de nouvelles migrations Flyway (`V2__...sql`), jamais par Hibernate.
- Tout changement de solde passe par un verrou sur le portefeuille et une écriture
  dans `ledger_entries`, dans la même transaction.
- Aucune ethnie n'est stockée sur les utilisateurs : seuls les duels rakiré acceptés
  référencent une alliance.
