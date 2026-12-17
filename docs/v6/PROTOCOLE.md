# Le réseau du projet Cellule : protocole, version 1

Ce document décrit le protocole à l'octet près. Une autre implémentation (l'appli
iPhone) le suit pour entrer dans le même maillage que les téléphones Android. Les
valeurs de référence de la fin sont vérifiées par `VecteursProtocoleTest` : si le code
change, ce test casse avant que la doc ne mente.

Code de référence :

- protocole et données, en Kotlin pur : `core/src/main/kotlin/fr/cellule/core/reseau/`
  (`Noeud.kt`, `Documents.kt`, `Projet.kt`, `Json.kt`, `Empreintes.kt`, `Partages.kt`) ;
- tuyaux Android : `app/src/main/kotlin/fr/cellule/app/projet/` (`WifiLocal.kt`,
  `Bluetooth.kt`) et `core/.../reseau/jvm/MoteurReseau.kt` (TCP).

Aucun service propre à Google ou à Apple : Wi-Fi local (mDNS/Bonjour + TCP) et
Bluetooth basse consommation (GATT), que les deux systèmes savent faire.

## 1. Projet et invitation

- **Clé du projet** : 16 octets tirés au hasard à la création. Elle ne circule que dans
  l'invitation. Qui ne l'a pas ne peut ni se relier ni lire.
- **Identifiant public** : `hex(SHA-256("cellule-projet:" ‖ clé)[0..8])`, soit 16
  caractères hexadécimaux en minuscules. C'est lui qu'on annonce sur le réseau.
- **Appareil** : 6 octets au hasard, en hexadécimal (12 caractères), tirés une fois par
  installation.
- **Invitation** (QR code ou texte collé) :

  ```
  CELLULE-PROJET:1:<base64url(nom en UTF-8)>:<base64url(clé)>[:hôte:port,hôte:port…]
  ```

  base64url sans `=` final. Les adresses, facultatives, sont celles du téléphone qui
  invite sur le Wi-Fi local (pour se relier même si la découverte mDNS est bloquée).
  Une adresse IPv6 s'écrit entre crochets.

## 2. Trames

Un tuyau porte des **trames entières, dans l'ordre**. Le premier octet donne la nature :

| Octet 0 | Contenu |
|---|---|
| `1` | JSON en clair, UTF-8. Seulement pendant la poignée de main. |
| `2` | Trame scellée : `[2][compteur, 8 octets gros-boutiste][chiffré AES-256-GCM ‖ étiquette 16 octets]` |

- Nonce GCM de 12 octets : 4 octets nuls puis le compteur sur 8 octets, gros-boutiste.
  Pas de données associées.
- Le compteur part de 1 et monte de 1 à chaque trame, pour chaque sens. Une trame dont le
  compteur n'est pas plus grand que le dernier reçu est ignorée. Une trame qui ne
  s'ouvre pas ferme le lien.
- Le clair d'une trame scellée est un objet JSON en UTF-8.
- Taille maximale : 4 Mo.

## 3. Poignée de main

À l'ouverture du tuyau, **chacun** envoie aussitôt, en clair :

```json
{"t":"bonjour","app":"cellule","proto":1,"dev":"<appareil>","nom":"<nom affiché>","projet":"<id public>","n":"<base64url de 16 octets au hasard>"}
```

À la réception du `bonjour` de l'autre :

1. `app` doit valoir `cellule`, sinon on ferme. `proto` < 1 : refus `version`.
   `projet` différent : refus `projet`. `dev` égal au sien : on ferme sans rien dire.
2. `a = "<mon dev>:<mon n>"`, `b = "<son dev>:<son n>"` (les nonces en base64url, tels
   qu'envoyés) ; `x`, `y` = `a`, `b` rangés dans l'ordre des chaînes (`x` < `y`).
3. Transcription : `T = SHA-256("cellule1|<id public>|<x>|<y>")` (32 octets).
4. Clés de session : `K = HKDF-SHA256(ikm = clé du projet, sel = T,
   info = "cellule1 session", 64 octets)`. Le plus petit `dev` (ordre des chaînes)
   **envoie** avec `K[0..32]` et reçoit avec `K[32..64]` ; l'autre, l'inverse.
5. Preuve : envoyer en clair
   `{"t":"preuve","mac":"<base64url(HMAC-SHA256(clé, "preuve|<mon dev>|" ‖ T))>"}`.

À la réception de la `preuve` : la comparer (en temps constant) à
`HMAC-SHA256(clé, "preuve|<son dev>|" ‖ T)`. Différente : refus `cle`. Égale : le lien
est établi, on envoie aussitôt un `etat` (§ 6), et tout passe désormais scellé.

Refus : `{"t":"refus","raison":"version|projet|cle","texte":"<phrase lisible>"}`, puis
on ferme. Une poignée de main qui dure plus de 15 s est abandonnée.

**Un seul lien par appareil.** Deux liens établis vers le même `dev` (Wi-Fi et
Bluetooth, ou deux ouverts en même temps) : on garde celui de plus haut rang, rang =
2 si le tuyau est rapide (TCP) + 1 s'il a été ouvert par le plus petit des deux `dev`.

## 4. JSON

Écriture canonique : clés d'objet triées, pas d'espaces, entiers exacts sans `.0`
(`3`, pas `3.0`), échappements JSON standard. Les valeurs ne sont **jamais** hachées :
seules les horloges le sont (§ 5), donc deux plateformes qui écrivent un réel
différemment (`1e-05` ou `1.0E-5`) restent d'accord.

## 5. Les données : documents, entrées, champs

Un projet est un ensemble de **documents** (`id` texte). Un document est un ensemble
d'**entrées** (clé texte). Une entrée est un ensemble de **champs** (nom → valeur JSON),
chacun avec l'**horloge** de sa dernière écriture.

- Horloge : `[compteur, appareil]`. Ordre : le compteur, puis l'appareil (ordre des
  chaînes) pour départager.
- Entrée en JSON : `{"c":{"<champ>":[<valeur>,<compteur>,"<appareil>"],…},"s":[<compteur>,"<appareil>"]}`.
  `s` (suppression) est absent si l'entrée n'a jamais été supprimée.
- **Fusion**, champ par champ : la plus grande horloge gagne. Horloges égales (ne
  devrait pas arriver) : la valeur dont l'écriture JSON canonique est la plus grande.
  Suppression : la plus grande des deux. La fusion est commutative, associative,
  idempotente.
- **Existence** : une entrée existe s'il n'y a pas de suppression, ou si un de ses
  champs a une horloge plus grande que la suppression. Réécrire un champ d'une entrée
  supprimée la fait revivre avec tous ses champs.
- **Horloge locale** (hybride) : à chaque écriture locale, `h = max(h + 1, heure en ms)`.
  À chaque entrée reçue, `h = max(h, plus grand compteur vu)`. Deux personnes
  déconnectées qui touchent le même champ : la plus récente dans le temps gagne.
- Une écriture locale ne donne une horloge qu'aux champs dont la valeur change
  (tous les champs si l'entrée était supprimée). Une suppression locale n'ajoute qu'une
  horloge de suppression.

**Empreintes** (pour le rattrapage) :

- Entrée : `hex(SHA-256(texte)[0..8])`, où `texte` est, pour chaque champ dans l'ordre
  des noms, `<nom>=<compteur>.<appareil>;`, puis `~<compteur>.<appareil>` s'il y a
  une suppression.
- Document : `hex(SHA-256(texte)[0..8])`, où `texte` est, pour chaque entrée (supprimées
  comprises) dans l'ordre des clés, `<clé>:<empreinte de l'entrée>;`.

## 6. Messages (scellés)

| `t` | Champs | Rôle |
|---|---|---|
| `etat` | `docs` : {id du document → empreinte} | Envoyé à l'établissement puis toutes les 10 s. Chaque document dont l'empreinte diffère (ou qui manque d'un côté) déclenche un `resume`. |
| `resume` | `doc`, `e` : {clé → empreinte de l'entrée} | Le destinataire envoie en `entrees` les entrées qu'il a et dont l'empreinte diffère ou manque. S'il manque lui-même des entrées, il renvoie son propre `resume` (au plus un toutes les 5 s par document). |
| `entrees` | `doc`, `e` : {clé → entrée} | Lots de 100 entrées au plus. Fusionnées, jamais relayées. |
| `op` | `id`, `ttl`, `doc`, `e` : {clé → entrée partielle} | Une écriture locale, envoyée tout de suite à tous les voisins. |
| `presence` | `id`, `ttl`, `dev`, `nom`, `couleur`, `doc`, `sel`, `vue`, `act`, `voisins` | Qui est là et ce qu'il fait. Toutes les 3 s, et à chaque changement (10 par seconde au plus). Oubliée après 12 s sans nouvelles. |
| `blob?` | `h`, `i` | Demande du morceau `i` du fichier `h`. |
| `blob` | `h`, `i`, `n`, `d` | Le morceau `i` sur `n`, en base64url dans `d`. |
| `sans-blob` | `h` | « Je n'ai pas ce fichier » : demander ailleurs (pas avant 4 s à ce voisin). |
| `au-revoir` | | Fermeture propre. |

**Relais (`op` et `presence`).** `id` = `"<appareil>:<numéro>:<heure en base 36>"`,
unique. Un `id` déjà vu (on garde les 20 000 derniers) est ignoré. Sinon on l'applique,
puis, si `ttl` > 1, on le renvoie à tous les autres liens établis avec `ttl - 1`. Le
départ se fait avec `ttl` = 8. Nombre de relais d'une présence : `sauts = 8 - ttl + 1`.

**Présence** : `couleur` est un entier ARGB ; `doc` l'id du document ouvert (un plan) ou
`null` ; `sel` les clés des entrées sélectionnées ; `vue` = `[centre x, centre y,
largeur visible]` en mètres, ou `[]` ; `act` une phrase (« sur « Salon » ») ;
`voisins` les `dev` reliés directement.

**Silence** : un lien établi sans rien recevoir pendant 35 s est fermé.

## 7. Fichiers (photos de repérage)

- Nom d'un fichier : `hex(SHA-256(contenu)[0..16])` (32 caractères).
- Tout champ dont le nom commence par `blob` et dont la valeur est un texte de 32
  caractères désigne un fichier. Reçu et absent chez soi : on le demande.
- Morceaux de 24 Kio, 1 200 au plus par fichier. Quatre demandes en vol à la fois par
  transfert, deux transferts à la fois, de préférence par un tuyau rapide. Un transfert
  sans nouvelles depuis 20 s est abandonné. Le fichier reconstitué doit redonner son
  nom (son empreinte), sinon il est jeté et redemandé ailleurs.
- Les photos partent réduites (1 600 px de grand côté, JPEG qualité 85).

## 8. Les documents du projet

Toutes les entrées `meta` portent `genre` et `titre`.

| Document | `genre` | Entrées |
|---|---|---|
| `plan:<12 hex>` | `plan` | `p` : propriétés partagées du plan (`nom`, `pas`, `aimanter`, `circuitNom`, `legende`, `nord`, `soleil`, `date`, `heure`, `lat`, `lon`, `carte`, `plafond`, `notes`, `symEchelle`, `verrou`, `lieu`, `chefOp`). `e:<identifiant>` : un élément (`type`, `x`, `y`, `rot`, `l`, `p`, `h`, `nom`, `etape`, `focale`, `cl`, `ch`, `desq`, `incl`, `plans`, `projo`, `spot`, `lux`, `dref`, `faisceau`, `pertes`, `circuit`, `watts`, `symbole`, `lampe`, `gelatine`, `notes`, `num`, `objet`, `couleur`). Mètres et degrés. |
| `dossier:<12 hex>` | `dossier` | `i:<clé>` : `genre` (`NOTE`, `PHOTO`, `LIEU`), `titre`, `texte`, `blob`, `lat`, `lon`, `date` (ms), `auteur` (dev). |
| `fil` | `fil` | `m:<date ms>-<dev>` : `texte`, `auteur`, `date`. |
| `membres` | | `<dev>` : `nom`, `couleur`. Chacun écrit la sienne à l'ouverture du projet. |

La grille, l'affichage des faisceaux et des détails, les calques cachés restent des
préférences de chaque téléphone : ils ne passent pas. Un téléphone n'envoie que les
champs qu'il a changés lui-même depuis le dernier état envoyé ou reçu
(`PlanPartage.changementsDepuis`), jamais une valeur qu'il n'a pas touchée. Un
identifiant d'élément neuf vaut `heure en ms × 1000 + tirage de 0 à 999`, ce qui reste
sous 2^53.

## 9. Tuyaux

### Wi-Fi local : mDNS/Bonjour et TCP

- Service `_cellule._tcp`, port 47316 de préférence (un autre s'il est pris).
  Enregistrements TXT : `p` = id public du projet, `d` = appareil.
- On ne se relie qu'aux annonces du même `p`. Pour ne pas ouvrir deux liens à la fois,
  le plus petit `d` se connecte tout de suite, l'autre au bout de 3 s s'il n'est
  toujours pas relié.
- TCP : chaque trame est précédée de sa longueur sur 4 octets, gros-boutiste.
- Tuyau « rapide ».

### Bluetooth basse consommation (GATT)

- Service `c3e1a000-6b2d-4c4e-9f6a-5e11c0e11a01` ; caractéristique RX
  `c3e1a001-6b2d-4c4e-9f6a-5e11c0e11a01` (écriture) ; TX
  `c3e1a002-6b2d-4c4e-9f6a-5e11c0e11a01` (notification, avec son descripteur
  `00002902-…`).
- Annonce : un UUID de service tiré du projet, pour ne trouver que les siens :
  les 16 premiers octets de `SHA-256("cellule-ble:<id public>")`, avec l'octet 6 mis à
  `(o & 0x0F) | 0x40` et l'octet 8 à `(o & 0x3F) | 0x80` (UUID version 4).
- Chaque téléphone est à la fois périphérique (il annonce, accepte) et central (il
  cherche, se connecte, demande un MTU de 517). Le central écrit dans RX ; le
  périphérique répond par notifications sur TX. Une opération à la fois.
- Découpage : chaque morceau = 1 octet d'en-tête (bit 7 : dernier morceau ; bits 0-6 :
  numéro modulo 128) + jusqu'à MTU − 4 octets de trame. On recolle jusqu'au morceau
  marqué « dernier ».
- Tuyau lent : un lien Wi-Fi vers le même appareil l'emporte (§ 3). Un téléphone
  relié en Wi-Fi à certains et en Bluetooth à d'autres relaie entre les deux.

## 10. Pour l'iPhone

- Chiffrement : CryptoKit (`AES.GCM` avec `AES.GCM.Nonce(data:)` de 12 octets,
  `HMAC<SHA256>`, `HKDF<SHA256>.deriveKey(inputKeyMaterial:salt:info:outputByteCount:)`).
- Wi-Fi local : Network.framework (`NWListener` qui publie `_cellule._tcp` avec
  l'enregistrement TXT, `NWBrowser` pour chercher). Info.plist :
  `NSLocalNetworkUsageDescription` et `NSBonjourServices` = `_cellule._tcp`.
- Bluetooth : CoreBluetooth, `CBPeripheralManager` (service, RX, TX) et
  `CBCentralManager` qui cherche l'UUID du projet. Info.plist :
  `NSBluetoothAlwaysUsageDescription`. En arrière-plan, iOS range les UUID annoncés
  dans une zone à part : la découverte entre deux iPhone en arrière-plan est limitée
  (à vérifier sur appareil).
- La logique (documents, fusion, nœud) est en Kotlin pur : la passer en Kotlin
  Multiplatform la donne à l'iPhone sans la réécrire. Seuls les tuyaux et
  `Chiffrement` sont propres à chaque plateforme.

## 11. Valeurs de référence

Clé du projet = les octets `00 01 02 … 0F`.

| Grandeur | Valeur |
|---|---|
| Id public | `b1f35d00b5883cdd` |
| Invitation (nom « Court », sans adresse) | `CELLULE-PROJET:1:Q291cnQ:AAECAwQFBgcICQoLDA0ODw` |
| UUID Bluetooth annoncé | `051721f9-cc93-4c28-9cc3-3a3a69553c17` |

Poignée de main entre `aaaaaaaaaaaa` (nonce `A0 A1 … AF`) et `bbbbbbbbbbbb`
(nonce `B0 B1 … BF`) :

| Grandeur | Valeur |
|---|---|
| T | `fa945393f56b6983fa2f3afa9f7902a4b7ebbd6c22a5b1a2b5b8fb8fa9abc024` |
| Preuve de `aaaaaaaaaaaa` | `I3Pt2AU6F0tFaG6GeXDoCaB2H_0m0cMHzZu-DHogYg4` |
| K[0..32] (envoi de `aaaa…`) | `593a001381b9114ea7e8fa6e42a98bcdf5bc000293513d43b51fe5a4421b8352` |
| K[32..64] | `3f5d1ef7acfa5696548e667fb7d340378138dcdd675d2b8cd215ab069dfe4124` |
| `{"t":"au-revoir"}` scellé avec K[0..32], compteur 1 (chiffré ‖ étiquette) | `5d1bb475902a8bea67cc7c32f89a9eb72892104f5c363f8939fddbf5db4c3f0d3e` |

La trame complète est donc `02 00 00 00 00 00 00 00 01` suivi de ces 33 octets.

Données :

| Grandeur | Valeur |
|---|---|
| Entrée `x` = 1.5 @ [7, `aaaaaaaaaaaa`], `nom` = « A » @ [3, `bbbbbbbbbbbb`] | `{"c":{"nom":["A",3,"bbbbbbbbbbbb"],"x":[1.5,7,"aaaaaaaaaaaa"]}}` |
| Son empreinte | `1ac910a1911f26c1` |
| Empreinte du document qui ne contient qu'elle, sous la clé `e:1` | `fc33aa835c5291ac` |
| Nom du fichier contenant `cellule` (7 octets ASCII) | `3d760cf9d8f70675e53ce6bdd2ac4305` |
