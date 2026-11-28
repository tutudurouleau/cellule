# Brief : refaire le plan de feu de Cellule (v5.7)

Tu reprends un chantier en cours sans l'historique de la conversation : ce
document dit tout. **Lis-le en entier avant de toucher au code**, puis lis
`CLAUDE.md` (règles du projet). Ne relis rien d'autre que ce qui est listé ici.

## 1. Mission

Cellule est une appli Android (Kotlin, Jetpack Compose, Material 3) pour un
étudiant en cinéma, qui teste sur son téléphone (Xiaomi, Android récent, pas
très puissant). Le **plan au sol / plan de feu** (éditeur dans
`ecrans/EditeurSol.kt`) marche, mais il fait « gadget », « brouillon », « fait
par une IA » : l'interface et les éléments graphiques surtout, et les gestes.
**Ta seule mission : en faire un outil de plan de feu professionnel, sobre,
naturel à manipuler au doigt, et vraiment utilisable en préparation de
tournage.** Rien d'autre dans l'appli.

L'utilisateur veut : un plan presque plein écran, des menus qui prennent peu
de place, des gestes naturels (rien qui fasse « script Python »), un rendu de
vrai plan technique, sobre, où la couleur ne sert qu'à faire ressortir ce qui
compte.

## 2. Budget : très serré

L'utilisateur a **moins de 3 $** pour toute ta session. Donc :

- Ne lis que les fichiers de la carte (§4), par morceaux : `grep -n` pour
  trouver, puis `sed -n 'a,bp'` sur la plage utile. Ne relis jamais un fichier
  déjà lu ; n'ouvre pas les autres écrans de l'appli.
- Pas de recherche web, pas de sous-agents, pas d'exploration du dépôt.
- Écris en peu de grosses modifications plutôt qu'en mille petites retouches.
- `core` se teste en local (`./gradlew :core:test -q`). `app` ne compile que sur
  GitHub Actions : **au plus 3 compilations CI** pour toute la session.
- Suis l'ordre des priorités (§6). Si tu sens le budget filer, **livre P1 bien
  fini** plutôt que tout à moitié, et écris à la fin ce qui reste.
- Ton message final à l'utilisateur : court, en français, en tutoyant.

## 3. Comment livrer

- Pars du dernier commit de la branche `claude/adoring-lamport-yln7ao` et
  travaille sur la branche que ta session t'indique (crée-la depuis celle-ci).
- Le workflow « Compiler » tourne à chaque push (sauf commits qui ne touchent
  que `docs/`, `outils/`, `*.md`) et publie l'APK release sur
  `https://github.com/tutudurouleau/cellule/releases/download/apk/cellule.apk`.
  Suivi : `curl -s "https://api.github.com/repos/tutudurouleau/cellule/actions/runs?branch=<ta-branche>&per_page=5"`.
- `versionName = "5.7 ($numeroDeCompilation)"` dans `app/build.gradle.kts`.
- À la fin : télécharge l'APK, vérifie la version (manifeste), envoie-le à
  l'utilisateur (outil d'envoi de fichier), et mets à jour la ligne « Où on en
  est » de `CLAUDE.md`.
- Pièges connus : deux déclarations `private` de même nom dans deux fichiers
  du même paquet cassent la compilation (K2) — vérifie au `grep` avant de
  pousser. Textes de l'appli en français. Commits terminés par les lignes
  d'attribution que ta session te donne.

## 4. Carte des fichiers (n'ouvre que ceux-là)

`app/src/main/kotlin/fr/cellule/app/` :

| Fichier | Rôle | Repères (lignes) |
|---|---|---|
| `ecrans/EditeurSol.kt` (1690 l.) | **l'éditeur** | `toucher` 184, `zoomer` 203, `nouvelElement` 210, `EditeurPlanSol` 245 (état, barre du haut, menu ⋯ ~360-400, toile + gestes `pointerInput` ~410-520, règle, `barreOutils` ~645, panneaux ~630-680), `OutilSol` 767, `PanneauBasSol` 788, `PanneauCoteSol` 805, `GrilleAjouter` 820, `Inspecteur` 887, `ReglagesPosition` 933, `ReglagesType` 962 (projecteur : modèle, symbole, source, gélatine, circuit…), `LumiereDuProjecteur` 1073, `FeuilleSolBase` 1102, `FeuilleOptionsSol` 1132, `ContenuLumiereSol` 1270, `FeuilleListeSol` 1494, `FeuilleExportSol` 1595, `ListePlansSol` 1652. `PanneauVueCamera` 1350 et `PanneauVueCote` 1434 sont **masqués, n'y touche pas**. |
| `sol/DessinSol.kt` (607 l.) | dessin du plan (Canvas Android) | `VueSol` 41, `OptionsDessin` 61, `Couleurs` 75, `dessiner` 145, `grille` 177, `element` 273, `faisceau` 386, `fleche` 404, `etiquette` 426, `selection` 460, `poigneeRotation` 472, `boussole` 480, `echelleGraphique` 517, `legende` 532, `image` 587 (export) |
| `sol/SymbolesSol.kt` (158 l.) | symboles normés des projecteurs | `couleur`, `dessiner(c, symbole, u, couleur)`, `lettre` |
| `sol/IconesSol.kt` (192 l.) | icônes de l'éditeur, `iconeType`, `FAMILLES_SOL` (grille Ajouter) | |
| `sol/ImageSol.kt` (127 l.) | rendu en image pour le PDF (`rendre`, `infos`) | |
| `PlansSol.kt` (199 l.) | **stockage JSON des plans** | `lireElement` 107, `ecrireElement` 141, `ecrirePlan` 164 |
| `ExportPdf.kt` | PDF ; la page du plan : `pagePlanSol` (~ligne 410) | |

`core/src/main/kotlin/fr/cellule/core/` :

| Fichier | Rôle |
|---|---|
| `PlanSol.kt` (311 l.) | `TypeElement` 18, `ElementSol` 42 (tous les champs), `PlanSol` 97, `Sol` 158 (`direction`, `rotationVers`, `caler`, `intensite` 212, `faisceau` 222, `apports` 225…) |
| `SymbolesPlan.kt` (98 l.) | symbole et source d'un projecteur (`symbole(e, modele)`, `source`, `etiquette`, `GELATINES`) |
| `ListeTournage.kt` | liste de location tirée du plan (accessoires d'office, prolongs, phases) : **doit continuer à marcher** |
| `Machinerie.kt` | fiches machinerie (pour les noms des nouveaux éléments, §6 P2) — n'en lis que les noms (`grep -n 'machino("'`) |

Tests `core` : `core/src/test/kotlin/fr/cellule/core/` (ajoute les tiens à côté).

## 5. Ce qui existe déjà (ne le casse pas)

- **Modèle** : `ElementSol` (x, y en mètres, `rotation` en degrés, l'avant vers
  −y : `Sol.direction(r) = (sin r, −cos r)`, `largeur`/`profondeur`, `hauteur`,
  `nom`, `etape` pour A1 → A2, champs caméra, champs projecteur dont
  `projecteur` = identifiant du catalogue, `symbole`, `lampe`, `gelatine`,
  `circuit`, `puissanceW`). Types : caméra, comédien, projecteur, réflecteur,
  cadre de diffusion, drapeau, rail, mur, fenêtre, porte, meuble, repère,
  énergie (point d'où part le courant, sert au calcul des prolongs).
- **Choix du projecteur parmi les modèles qui existent** (catalogue de l'appli
  + matériel perso, via `MonMateriel`) : l'utilisateur y tient. Garde-le, et
  rends-le plus simple (§6).
- **Symboles normés** par optique (Fresnel, open face, découpe, PAR, panneau,
  tube, banque fluo, ballon, boîte à lumière) + lettre de source T/H/L/F.
- **À garder fonctionnel** (tu peux les déplacer dans le menu ⋯ ou un panneau
  pour faire de la place, pas les supprimer) : règle, aimanter, grille,
  annuler/rétablir, soleil/carte/boussole, lux sur les comédiens et
  « déplacer le projecteur par le calcul » (panneau Lumière), « Liste et
  électricité », « Demande au loueur (PDF) », « Exporter », « Envoyer le plan
  (QR, texte) », réglages du plan.
- **Compatibilité obligatoire** : les plans déjà enregistrés doivent s'ouvrir
  sans rien perdre. Tout nouveau champ est facultatif, avec une valeur par
  défaut, lu avec `optXxx` dans `PlansSol.lireElement` et écrit seulement s'il
  est renseigné. Le format JSON est aussi lu par l'éditeur PC
  (`pc/editeur-plan.src.html`) et transporté par `core/PlanCodec.kt` : ajouter
  des clés est permis, renommer ou supprimer des clés existantes est interdit.
- **Hors sujet, n'y touche pas** : vues Caméra et Côté (masquées), éditeur PC,
  le reste de l'appli.

## 6. Le cahier des charges (décisions de l'utilisateur)

### P1 — Interface et graphisme (le plus important)

1. **Plan presque plein écran.** En haut : une barre fine (retour, nom du plan,
   annuler, rétablir, ⋯). En bas : **une seule ligne d'outils** à icônes
   (Ajouter, Mur, Règle, Affichage/calques, Tableau). Les réglages d'un élément
   s'ouvrent dans un **panneau bas repliable** qui ne dépasse pas ~40 % de
   l'écran et se ferme d'un glissement ; les options rares vont dans ⋯.
2. **Barre flottante contextuelle** près de l'élément sélectionné (au-dessus
   de lui, jamais sous le doigt) : Dupliquer, Tourner de 90°, Réglages,
   Supprimer.
3. **Portrait par défaut ; si on tourne le téléphone, ça suit** : en paysage,
   le panneau passe sur le côté (`PanneauCoteSol` existe).
4. **Style sobre de plan technique** : traits fins anthracite, remplissages
   légers, grille discrète. La couleur ne sert qu'à ce qui compte : la source
   des projecteurs (T/H/L/F), la sélection, les alertes. Les couleurs vivent
   dans une palette passée par `OptionsDessin` (pas de constantes en dur dans
   chaque fonction).
5. **Thème** : le plan suit l'appli, **sombre par défaut si l'appli est en
   sombre** ; l'**export PDF reste toujours clair** (feuille blanche).
6. **Symboles** : garde les formes normées de `SymbolesSol`, mais affine-les
   (traits fins, proportions de vrais plans de feu). **Redessine caméras et
   comédiens dans le même style** : caméra avec son champ, comédien avec la
   direction du regard, flèches de déplacement A1 → A2 nettes.
7. **Taille des symboles** : lisible et fixe à l'écran par défaut ; un réglage
   du plan « Symboles à l'échelle » les dessine à leur taille réelle. Le
   catalogue n'a pas les dimensions des projecteurs : prends une taille par
   défaut par famille (marquée « approx. » dans les réglages) et laisse la
   modifier par élément.
8. **Étiquettes** : sous un projecteur, **juste son numéro** dans un petit
   cercle. Un bouton « Détails » (dans Affichage) ajoute modèle, puissance,
   gélatine et circuit. Les étiquettes ne se chevauchent pas (décalage simple).
9. **Numérotation des projecteurs** : automatique dans l'ordre d'ajout (1, 2,
   3…), modifiable à la main dans les réglages, et une action « Renuméroter
   dans l'ordre ». Nouveau champ persistant (ex. `numero`, clé JSON `"num"`).
10. **Tableau des projecteurs** (la « feuille de patch ») dans un panneau
    repliable : n°, modèle, puissance, gélatine, circuit, hauteur ; toucher
    une ligne sélectionne le projecteur sur le plan. Il se cache d'un geste.
    Dans le PDF, il est en entier.
11. **Légende** : une ligne par **forme** présente sur le plan (symbole
    dessiné + nom), une par source présente. **Jamais de doublon** : 5 Fresnels
    = une seule ligne « Fresnel ». Masquable.
12. **Faisceaux** : un bouton global les affiche tous. Par défaut, le faisceau
    d'un projecteur **s'affiche quand on le pose ou qu'il est sélectionné, et
    se cache quand on passe à autre chose**. Rendu **naturel** : un dégradé qui
    s'estompe avec la distance, bords doux, pas un triangle plein. **Plus
    long** qu'aujourd'hui : il s'arrête là où l'éclairement tombe vers 100 lux
    quand la photométrie du modèle est connue (`Sol.intensite`, mesures du
    `Projecteur`), sinon à 6 m. Mets ce calcul dans `core` et teste-le.

### P1 — Les gestes

13. **Toucher** = sélectionner. **Double-toucher** = ouvrir les réglages.
    **Appui long** = sélection multiple (ajoute à la sélection, ou lasso en
    glissant). **Deux doigts** = zoom et déplacement du plan. **Petite
    vibration** quand on attrape un élément.
14. **Déplacer sans accroc** : un seuil (touch slop) avant que l'élément
    bouge, jamais de déplacement du plan par erreur quand on visait un élément,
    une zone de prise généreuse autour des petits éléments.
15. **Ajouter des deux façons** : glisser un élément depuis la palette jusqu'à
    sa place sur le plan, ou toucher un élément de la palette puis toucher
    l'endroit voulu. Plus d'éléments qui apparaissent au milieu de l'écran.
16. **Aimantation intelligente** : lignes guides quand un élément s'aligne
    (en x ou en y) sur un autre, rotation aimantée à 15°, murs à angle droit.
    La grille reste une option. Mets la logique d'alignement dans `core`,
    testée.
17. **Poignées** : un anneau pour tourner ; pour les éléments en trait (mur,
    rail, cadre, drapeau, réflecteur, fenêtre, porte), des poignées aux deux
    bouts pour les allonger.
18. **Sélection multiple** : déplacer, tourner autour du centre du groupe,
    dupliquer, supprimer. Un geste = une étape d'annulation.

### P2 — Décor et machinerie

19. **Tracer une pièce** : outil Mur, on touche les angles l'un après l'autre,
    les murs s'enchaînent (angles droits aimantés), « Terminer » ou
    double-toucher pour finir ; la **cote** (longueur en m) s'affiche le long
    de chaque mur. Portes et fenêtres s'accrochent à un mur et glissent le
    long.
20. **Calques** : Décor, Lumière, Caméra et jeu, Machinerie, Annotations, avec
    visibilité, et le **décor verrouillable** (on ne bouge plus un mur en
    plaçant un projecteur).
21. **Nouveaux éléments dans la palette**, tirés des fiches machinerie
    (`Machinerie.kt`) et du décor : C-stand, pied lourd (wind-up, U126), cadre
    sur pied (butterfly 6×6, 12×12), floppy, borniol / mur noir, praticable,
    échafaudage, dolly, grue / jib, groupe électrogène et armoire (sous-types
    du point Énergie) ; décor : table, chaise, lit, canapé, voiture, escalier,
    arbre. **Pas les clamps.** Pour ne pas multiplier les `TypeElement`, ajoute
    un champ facultatif `objet` (clé JSON `"objet"`) pour le sous-type (un
    `TypeElement.MACHINERIE` nouveau + `MEUBLE` pour le décor), avec une icône
    et un dessin sobres pour chacun. Les éléments de machinerie posés
    apparaissent dans `ListeTournage` (catégorie « Machinerie »).

### P3 — Export

22. **PDF du plan** : A4 paysage, plan clair, cartouche (titre, date, lieu,
    chef opérateur : champs facultatifs dans les réglages du plan), échelle,
    nord, légende, tableau des projecteurs.

## 7. Critères de fin

- Les plans existants s'ouvrent à l'identique ; un plan créé avec la 5.7
  s'envoie toujours par QR (`PlanCodec`).
- `./gradlew :core:test -q` passe, avec des tests pour : numérotation,
  légende sans doublons, longueur du faisceau, guides d'alignement, lecture
  d'un ancien plan sans les nouveaux champs (si testable côté `core`).
- La CI « Compiler » est verte et l'APK 5.7 est envoyé à l'utilisateur, avec
  un message court qui dit ce qui est fait, ce qui reste (priorités non
  atteintes) et quoi tester en premier.
