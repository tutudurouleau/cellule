# Cellule v6 — le réseau du projet

Proposé le 16/12/2026, validé et codé le 17/12/2026 (versionName 6.0). **V7 = DMX, V8 = assistant d'étalonnage.**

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

## Numérotation (décision de l'utilisateur, 17/12/2026)

- **V6** = tout ce qui relie les appareils entre eux. versionName 6.x : les petites
  améliorations qui suivent restent en 6.x jusqu'au DMX.
- **V7** = DMX.
- **V8** = l'assistant d'étalonnage pas à pas (détail plus bas, « Plus tard »).
- Le matériel (cellule physique, montre) se fait dans d'autres sessions.

## Ce que veut l'utilisateur

- Tous les appareils d'un même plateau reliés entre eux, sans internet.
- Chaque appareil à la fois émetteur et récepteur.
- Relais : si A et C sont trop loin l'un de l'autre (20 m), B entre les deux fait passer.
- Sélection partagée (un téléphone montre le plan, l'autre la fiche du projecteur choisi).
- Android tout de suite, iPhone plus tard, dans le même maillage : aucun service propre
  à Google (pas de Nearby Connections, pas de Firebase pour le local).

## 6.0 : ce qui est fait

Protocole complet dans `docs/v6/PROTOCOLE.md` (valeurs de référence testées).

1. **Moteur** (`core/reseau`, Kotlin pur, testé jusqu'à trois téléphones en TCP réel) :
   documents / entrées / champs, horloges hybrides (Lamport + heure), fusion champ par
   champ, suppressions en pierres tombales, rattrapage par empreintes toutes les 10 s,
   direct par inondation avec relais (8 sauts, chaque message reconnu à son identifiant),
   présence, fichiers par morceaux adressés par empreinte. Poignée de main HMAC, sessions
   AES-256-GCM.
2. **Tuyaux** : Wi-Fi local (mDNS `_cellule._tcp` + TCP, marche aussi sur le partage de
   connexion d'un téléphone) et Bluetooth basse consommation (GATT, chaque téléphone
   périphérique et central, UUID annoncé tiré du projet). Un téléphone relie les deux.
   Service au premier plan tant qu'on est en ligne.
3. **Onglet Projet** : créer, inviter (QR ou texte), rejoindre ; Plateau (qui est là, par
   combien de relais, liens, journal), Plans partagés, Dossiers (photos de repérage,
   notes, lieux sur la carte), Fil (messages de l'équipe).
4. **Plan de feu à plusieurs en direct** : chacun voit les gestes des autres en 80 ms ;
   les sélections des autres à leur couleur avec leur nom ; « Suivre » quelqu'un (sa vue) ;
   annuler ne défait que ses propres gestes ; on n'envoie que les champs qu'on a changés.
5. **Plan de feu** (idées 5.8) : lasso à main levée, couleur par élément, réglages de
   groupe (couleur, aligner, répartir, gélatine, circuit, hauteur), cellule en direct
   (T et lux du projecteur choisi sur chaque comédien, pendant qu'on le tire).

Non testé sur de vrais téléphones au moment de l'écrire : le Bluetooth et les échanges à
deux ou trois appareils (seul le moteur l'est, en local).

## Suite de la V6

- 6.x : ce que les essais sur le plateau feront remonter (débit Bluetooth, reconnexions,
  batterie), brainstorm à plusieurs (planches où l'on pose des choses en même temps).
- La mesure en réseau : étalonner un téléphone sur un autre (deux téléphones visent la
  même carte, l'écart se calcule), la cellule physique et la montre quand leurs
  caractéristiques seront connues (autres sessions).
- Direct à distance par internet (Firebase, offre gratuite, compte de l'utilisateur).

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
  étalonnage par téléphone (V8), jamais une table d'écarts de seconde main.

## Plus tard

- **V8 : assistant d'étalonnage pas à pas.** Il remplacera le formulaire actuel de
  Mesurer (matière + EV de référence → un écart) :
  1. préparer : carte grise ou feuille blanche mate, lumière uniforme, cellule de
     référence au dôme ou au spot (conversion faite par l'appli) ;
  2. viser : cadre spot, attente d'une exposition stable, moyenne sur 2-3 s, refus si
     la zone n'est pas uniforme ou est brûlée ;
  3. entrer la valeur de la référence ;
  4. deuxième lumière, plus sombre : alerte si l'écart varie de plus d'1/3 de diaph ;
  5. résultat gardé avec la date, la référence et la précision ; badge « étalonné »
     dans Mesurer. Sans référence, l'appli dit qu'elle ne peut pas être précise.
- Direct à distance par internet : Firebase Realtime Database, offre gratuite Spark
  (sans carte bancaire), projet à créer par l'utilisateur avec son compte Google.
  Un client web (éditeur PC) pourrait alors rejoindre, iPhone compris.
- Plan de feu : cellule posable, carte d'éclairement, couleurs automatiques (par
  gélatine, circuit, personne).
