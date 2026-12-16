# Cellule v6 — le réseau du projet

Proposition du 16/12/2026, à valider par l'utilisateur avant de coder. **v7 = DMX.**

## La vision (mots de l'utilisateur, résumés)

Un réseau du projet entre tous les appareils d'une équipe : téléphones Cellule, la
cellule de mesure physique qu'il conçoit (et compte commercialiser avec l'appli), une
montre connectée pour afficher des infos. On y partage tout au lieu de passer par mail
(le PDF reste) : dossiers, photos et lieux de repérage, plans de feu modifiables à
plusieurs, brainstorm à plusieurs téléphones côte à côte en posant des choses en même
temps. Le matériel (cellule, montre) n'est documenté nulle part dans le dépôt ni dans
Notion : attendre ses caractéristiques (radio, puce, mesures) avant de coder sa liaison.
Références qu'il a envoyées : Lumographe (deux chefs électros sur le même projet,
sélection partagée entre appareils) et CamCad Design (cellule qui suit le projecteur).

## Ce que veut l'utilisateur

- Tous les appareils d'un même plateau reliés entre eux, sans internet.
- Chaque appareil à la fois émetteur et récepteur.
- Relais : si A et C sont trop loin l'un de l'autre (20 m), B entre les deux fait passer.
- Sélection partagée (un téléphone montre le plan, l'autre la fiche du projecteur choisi).

## Architecture proposée

1. **Transport** : Google Nearby Connections (`play-services-nearby`), stratégie
   `P2P_CLUSTER` (M à N) : chaque téléphone annonce et cherche en même temps.
   Bluetooth, BLE et Wi-Fi, sans réseau ni compte. Permissions : BLUETOOTH_SCAN /
   ADVERTISE / CONNECT (12+), NEARBY_WIFI_DEVICES (13+), localisation fine (avant 12).
2. **Maillage (fait par nous, Nearby ne relaie pas)** : chaque message porte un
   identifiant unique, l'auteur et un nombre de sauts restants. À réception :
   déjà vu → ignoré ; sinon appliqué puis renvoyé à tous les voisins sauf l'expéditeur.
3. **Fusion sans conflit** (logique pure dans `core`, testée) : le plan est une table
   d'éléments par identifiant ; chaque modification porte une horloge de Lamport +
   l'appareil ; la plus récente gagne, élément par élément. Suppressions gardées en
   pierres tombales. Un nouvel arrivant reçoit l'état complet d'un voisin.
4. **Présence** (non enregistrée) : qui est là, sa couleur, ce qu'il sélectionne ;
   mode « suivre la sélection de… ».
5. **Session** : un code à 4 chiffres (ou QR) ; on ne rejoint que la session dont on a
   le code. Chaque téléphone garde sa copie : rien ne se perd si la liaison coupe.
6. **Test** : il faut au moins 2 téléphones Android (3 pour le relais). Cellule est
   Android seulement : un iPhone ne peut pas rejoindre.

## Étapes proposées (une étape = un APK)

- 6.0 : moteur de synchro générique (documents, horloges, fusion — `core`, testé),
  maillage sur le plateau, plan de feu à plusieurs, présence et sélections en couleur.
- 6.1 : suivre la sélection d'un autre, lasso à main levée, couleurs.
- 6.2 : dossiers du projet partagés : repérages (photos par morceaux, adressées par
  empreinte), lieux, listes, carnets.
- 6.3 : la mesure en réseau.
  - Assistant d'étalonnage pas à pas (décidé : en v6, pas en 5.7.x). Il remplace le
    formulaire actuel de Mesurer (matière + EV de référence → un écart) :
    1. préparer : carte grise ou feuille blanche mate, lumière uniforme, cellule de
       référence au dôme ou au spot (conversion faite par l'appli) ;
    2. viser : cadre spot, attente d'une exposition stable, moyenne sur 2-3 s, refus si
       la zone n'est pas uniforme ou est brûlée ;
    3. entrer la valeur de la référence ;
    4. deuxième lumière, plus sombre : alerte si l'écart varie de plus d'1/3 de diaph ;
    5. résultat gardé avec la date, la référence et la précision ; badge « étalonné »
       dans Mesurer. Sans référence, l'appli dit qu'elle ne peut pas être précise.
  - Étalonner un téléphone sur un autre : deux téléphones connectés visent la même
    carte, l'écart se calcule tout seul (un iPhone étalonné sert de référence à un
    Android, et inversement).
  - La cellule physique en Bluetooth basse consommation (le téléphone la lit et
    relaie ses mesures au réseau ; mesuré contre calculé sur le plan), référence commune.
- 6.4 : la montre. 6.5 : le direct à distance par internet.

## iPhone (décision de l'utilisateur : aucun téléphone ne doit être un frein)

Le matériel (cellule physique, montre) se fait dans d'autres sessions : ici, l'appli seule.

- Protocole du réseau défini dans `core` (Kotlin pur), documenté, indépendant du tuyau.
- Tuyaux communs aux deux mondes, pas de service propre à Google : Wi-Fi local
  (même réseau ou partage de connexion d'un téléphone ; découverte mDNS/Bonjour, TCP),
  puis Bluetooth basse consommation (sans infrastructure, avec relais). Wi-Fi Aware
  (Android 8+ selon le matériel ; ouvert par Apple depuis iOS 26, à vérifier) plus tard.
  Un téléphone relaie d'un tuyau à l'autre : Android et iPhone dans le même maillage.
- Appli iPhone : passer `core` en Kotlin Multiplatform (dépendances Java à remplacer :
  zlib et Base64 de PlanCodec, Normalizer, BigDecimal, Math.*, String.format), puis
  Compose Multiplatform pour l'interface ; à réécrire par plateforme : caméra/posemètre,
  capteurs, PDF, galerie, préférences, réseau. Compilation iOS sur les machines macOS de
  GitHub (dépôt public : gratuit). Installer sur un iPhone : compte développeur Apple
  (99 €/an) et TestFlight ; sans lui, réinstallation tous les 7 jours depuis un ordinateur.
  Première appli iPhone utile : plan de feu + réseau (ce dont les amis ont besoin).
  Solution gratuite de dépannage : SideStore (réglage une fois avec l'ordinateur, puis
  re-signature sur le téléphone tous les 7 jours ; fragile, 3 applis, un par personne).
- L'ancienne appli Swift (branche `claude/cellule-ios-android-compat-sr7roz` : Mesurer,
  Estimer, Carnet, Tables) n'est pas reprise : deux codes de calcul finiraient par
  diverger. Les mêmes formules via `core` partagé.
- Mesures identiques d'un téléphone à l'autre : sur le ciel, un iPhone 16 Pro Max lisait
  EV 16 et le Redmi de l'utilisateur EV 15 ou 14,5. Cause : cible de l'exposition auto et
  ISO annoncé propres à chaque marque ; le ciel n'est pas une référence. Réponse :
  étalonnage par téléphone (voir 6.3), jamais une table d'écarts de seconde main.

## Plus tard

- Direct à distance par internet : Firebase Realtime Database, offre gratuite Spark
  (sans carte bancaire), projet à créer par l'utilisateur avec son compte Google.
  Un client web (éditeur PC) pourrait alors rejoindre, iPhone compris.
- 5.8 (idées validées sur le principe) : cellule en direct sur le plan (lux et T sur
  les comédiens pendant qu'on tire un projecteur, cellule posable, carte d'éclairement),
  lasso à main levée, modification groupée, couleurs (par gélatine, circuit, personne,
  libre).
