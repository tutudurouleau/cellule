# Mémoire du projet Cellule (à lire en premier)

Appli Android de photo et de cinéma pour un étudiant en cinéma (prépa Louis-Lumière),
qui teste sur son téléphone.

- **Où on en est** : **V6.0** = le réseau du projet (tout ce qui relie les appareils ;
  les petites suites restent en 6.x ; **V7 = DMX** ; **V8 = assistant d'étalonnage**).
  Plan et état : `docs/v6/PLAN-V6.md` ; protocole à l'octet près (pour l'iPhone) :
  `docs/v6/PROTOCOLE.md`, valeurs vérifiées par `VecteursProtocoleTest`. Moteur en Kotlin
  pur dans `core/reseau` (documents / entrées / champs, horloges hybrides, fusion champ
  par champ, relais 8 sauts, rattrapage par empreintes, AES-GCM). Tuyaux sans service
  Google : Wi-Fi local (mDNS `_cellule._tcp` + TCP) et Bluetooth GATT, dans
  `app/.../projet/` ; onglet Projet (Plateau, Plans, Dossiers, Fil). Éditeur du plan :
  direct à 80 ms, sélections des autres, « Suivre », lasso libre, couleurs, réglages de
  groupe, cellule en direct. Bluetooth et échanges à plusieurs : pas encore essayés sur
  de vrais téléphones. Le matériel (cellule physique, montre) : autres sessions.
  Avant, **v5.7.2** : modules photo du téléphone (`core/ModulesCamera.kt`) ; sur le Xiaomi
  de l'utilisateur, modules secondaires indisponibles, dossier clos. Avant, **v5.7.1** : cadrage et focales fiabilisés (`ChampTelephone` dans
  `core/Focales.kt`, testé) — le zoom se lit dans CONTROL_ZOOM_RATIO (Android 11+, le
  recadrage reste plein), focale prise au zoom 1, zone active du capteur et non matrice
  entière, ratio choisi découpé dans le sens de l'écran, orientation suivie
  (`MoteurCamera.orienter` + écoute de l'écran), cadres emboîtés = vrai 24×36 en 3:2 et
  étiquetés, étalonnage par module (préférences « cellule_champ »). Avant, **v5.7** : le plan de feu refait d'après
  `docs/plan-de-feu/BRIEF-FABLE.md` — P1 fait (palette claire/sombre `PaletteSol`, symboles
  fins, numéros, tableau, légende sans doublon, faisceaux en dégradé, gestes : appui long,
  lasso, poignées, guides, pose depuis la palette, tracé des murs). Logique testée dans
  `core/PlanDeFeu.kt`. P2 fait aussi : calques et décor
  verrouillable, portes/fenêtres accrochées aux murs, machinerie et décor posés par
  sous-type (`ObjetSol`, champ `objet`, `TypeElement.MACHINERIE`). PDF : planche du plan en
  A4 paysage (`planche` dans `ExportPdf`, plan vectoriel à échelle normalisée, nord,
  légende, cotes, tableau des projecteurs, cartouche lieu / chef op.), puis le texte en
  portrait. Taille « à l'échelle » par forme (`PlanDeFeu.tailleApprox`), rotation libre
  d'un groupe par son anneau. Avant, **v5.6** (versionName 5.6) : le lanceur « Tout » range chaque onglet
  principal en bloc, ses sous-pages dedans (`BlocLanceur`, `cleDeGroupe` dans MainActivity).
  Avant, **v5.5** La v5 (5 étapes de `docs/v5/PLAN-V5.md`)
  plus l'éditeur de plans au sol pour PC : `pc/editeur-plan.src.html`, assemblé par
  `python3 -I outils/editeur_pc.py` en `pc/editeur-plan.html` (fichier hors ligne) et
  `pc/artifact/editeur-plan.html`, publié en Artifact (lien dans `sol/TransfertPlan.kt`,
  `EDITEUR_PC`). Même format que l'appli (`core/PlanCodec.kt` : zlib, Base64 URL,
  morceaux « CELLULE1:i/n: »).
- Web : la session n'atteint pas les sites ; les machines de GitHub oui. Relevés des
  loueurs : `outils/loueurs.json` → workflow « Loueurs » → `outils/releves/`, puis
  `python3 -I outils/dispo.py` régénère `core/DisponibiliteLoueurs.kt`. Photos libres :
  `outils/photos.json` → workflow « Photos » (candidates dans `outils/candidats/`, on
  choisit avec « choix »).
- Guide de l'interface et carte des fichiers : `docs/refonte-interface/LISEZ-MOI.md`.
- Branche de travail : `claude/adoring-lamport-yln7ao`. Pas de PR sans demande.

## Façon de travailler

- Réponds en français, en tutoyant, court et concret.
- Une étape = un commit = un APK envoyé = un retour de l'utilisateur.
- `core` (Kotlin pur) : `./gradlew :core:test -q` en local. `app` ne compile que sur
  GitHub Actions (workflow « Compiler »), qui publie l'APK sur la release `apk`.
  Depuis la 5.6.2, c'est l'APK **release** (R8, non débogable, même clé « cellule ») :
  le code de `fr.cellule.**` est gardé tel quel (`app/proguard-rules.pro`).
  Si le job « Publier l'APK » échoue par concurrence, relance les jobs échoués.
- Les commits qui ne touchent que la doc prennent `[skip ci]`.
- Ne touche pas à `docs/coupes-objectifs/`.
- Piège K2 : deux déclarations `private` de même nom dans deux fichiers du même
  paquet entrent en conflit. Vérifie les noms (grep) avant de pousser.
- Chiffres techniques : publiés par le fabricant, sources citées. Sinon on affiche
  « à vérifier », jamais un chiffre de seconde main.
- Navigation : lanceur « Tout », sommaires en cartes, onglets soulignés ;
  `ChoixSegmente` ne sert qu'à choisir une valeur.
