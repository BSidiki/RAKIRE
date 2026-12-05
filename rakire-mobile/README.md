# Rakiré — application mobile

Application Flutter de **Rakiré**, plateforme de vidéos courtes centrée sur le
divertissement local du Burkina Faso. Elle consomme l'API GraphQL du backend
(`../plateforme-video/plateforme-video`).

## Démarrer

### Sur un émulateur Android

```bash
flutter pub get
flutter run
```

Rien à configurer : l'adresse par défaut est `http://10.0.2.2:8080`, l'alias par lequel
l'émulateur désigne le poste de développement.

### Sur un téléphone réel : par le câble USB

C'est la bonne façon de faire, et pas seulement la plus simple.

```powershell
.\scripts
un-device.ps1
```

Le script vérifie que le téléphone est branché, que le serveur et le stockage répondent,
repose les deux tunnels, puis lance l'application. À la main, cela donne :

```bash
cd ../plateforme-video/plateforme-video && docker compose up -d && cd -
adb reverse tcp:8080 tcp:8080
adb reverse tcp:8333 tcp:8333
flutter run --dart-define=RAKIRE_API=http://localhost:8080
```

**Les tunnels tombent** au moindre débranchement, à un redémarrage d'`adb`, parfois à une
mise en veille du téléphone. L'application affiche alors « Pas de connexion » alors que
tout fonctionne côté serveur, et rien ne distingue ce cas d'une vraie panne réseau.

Il n'y a pas de correctif définitif : un tunnel `adb reverse` est attaché à la session
adb, et disparaît avec elle. C'est une limite de l'outil. Le script contourne le problème
en surveillant les tunnels toutes les trois secondes et en les reposant dès qu'ils
manquent — supprimés à la main, ils reviennent en moins de six secondes. La surveillance
s'arrête avec `flutter run`.

Sans le script, le réflexe est `adb reverse --list` : s'il ne renvoie rien, c'est ça.

Les ports passent par le câble déjà branché pour `flutter run` : le téléphone croit
parler à son propre `localhost`, et c'est le poste qui répond.

**Le second tunnel n'est pas optionnel.** Publier une vidéo touche deux serveurs : l'API
sur 8080 pour obtenir le lien signé, puis le stockage sur 8333, où le fichier part
**directement** sans passer par l'API. Sans le tunnel 8333, la connexion réussit, le fil
s'affiche, et seul l'envoi d'une vidéo échoue.

Trois ennuis disparaissent d'un coup :

- **rien à ouvrir dans le pare-feu**, puisque rien ne passe par le réseau ;
- **aucune adresse IP à tenir à jour**, alors qu'elle change à chaque bail DHCP ;
- **rien ne circule en clair sur le Wi-Fi.** Sur un réseau partagé, le serveur de
  développement étant en HTTP, les jetons de session seraient lisibles par toute personne
  connectée au même point d'accès, et l'API joignable par n'importe qui.

Le tunnel disparaît si le câble est débranché ou `adb` redémarré : relancez la première
commande.

### Sur un téléphone réel : par le Wi-Fi

À réserver aux tests qui exigent vraiment de se passer du câble, sur un réseau de
confiance.

```bash
# 1. Relever l'adresse du poste (« Adresse IPv4 » de la carte Wi-Fi)
ipconfig

# 2. La passer a l'application, en remplacant VOTRE-IP
flutter run --dart-define=RAKIRE_API=http://VOTRE-IP:8080
```

Windows bloque les connexions entrantes sur un réseau classé « Public ». Il faut alors une
règle, dans un PowerShell **administrateur**, limitée à votre sous-réseau :

```powershell
New-NetFirewallRule -DisplayName "Rakire dev 8080" -Direction Inbound -Protocol TCP `
  -LocalPort 8080 -Action Allow -Profile Public,Private -RemoteAddress 192.168.X.0/24
```

À retirer après les tests : `Remove-NetFirewallRule -DisplayName "Rakire dev 8080"`.

### « Pas de connexion »

C'est presque toujours l'adresse du serveur. En mode debug, l'écran de connexion affiche
en bas le serveur réellement appelé : comparez-le à ce que vous attendiez. Pour vérifier
que le serveur répond, depuis le poste :

```bash
curl -X POST http://VOTRE-IP:8080/graphql -H "Content-Type: application/json" -d "{\"query\":\"{__typename}\"}"
```

Si ce `curl` réussit depuis le poste mais que le téléphone échoue, la cause est le réseau
— pare-feu ou adresse — et non l'application.

Côté serveur :

```bash
cd ../plateforme-video/plateforme-video
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

En profil `dev`, le code OTP est écrit dans les journaux du serveur plutôt qu'envoyé par
SMS : c'est là qu'il faut le lire pour se connecter.

## Vérifier

```bash
flutter analyze
flutter test
```

Les deux doivent passer avant tout commit.

## Ce qui marche aujourd'hui

- Connexion par code SMS, inscription d'un nouveau numéro
- Fils « Pour toi » et « Abonnements », défilement vertical plein écran
- Like, compteurs, remontée des visionnages par lots
- Choix automatique de la qualité selon le coût des données

## Ce qui n'est pas encore là

Publication de vidéos, profils, commentaires, notifications, sons, recherche et
classements — voir la section « État d'avancement » du `CLAUDE.md`.

Trois familles d'écrans attendent le serveur et ne sont pas commencées : les **lives**
(aucun serveur de diffusion), les **paiements** (aucun opérateur Mobile Money branché) et
les **duels rakiré** (le catalogue des alliances doit d'abord être saisi par le comité de
modérateurs locaux).

## À savoir

- **Android** : le trafic HTTP en clair n'est autorisé que dans le manifeste de *debug*.
  Une build de release exige HTTPS, sinon les jetons de session circuleraient en clair.
- **iOS** : non testé. La construction exige un poste macOS, et l'App Transport Security
  d'Apple refusera également le serveur de développement en HTTP.
