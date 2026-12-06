# LightLock : contexte pour Claude Code

LightLock est une application Android open source qui transforme Instagram en messagerie seule. Seuls Messages, Profil et Recherche restent utilisables ; les reels sont bloqués, sauf un reel envoyé par un ami, ouvert depuis un profil ou un lien (un seul, pas de défilement ensuite). L'app est entièrement hors ligne, sans télémétrie, et doit rester extrêmement légère.

Documentation : `README.md`, `CHANGELOG.md`, `docs/DESIGN.md` (comportement, moteur, décisions D1 à D10), `docs/OBSERVATIONS.md` (mesures du A23), `docs/FORMAT.md` (format des sessions), `docs/cases.csv` (107 cas). Ce fichier fixe les règles de travail.

## Deux éditions

Deux product flavors Gradle (dimension `edition`) :

- **dev** (`LightLock-dev.apk`, `versionName` « X.Y-dev », identifiant `io.github.zerchicken.lightlock`) : l'app réelle plus tout l'outillage de test (enregistreur, cas, parcours, tests automatiques, sessions, réglages). Son `RecorderService` a trois états exclusifs : enregistrement ou test automatique (tous les types d'événements, moteur en pause pour que les enregistrements montrent Instagram seul), blocage (les cinq types du moteur, `ENGINE_EVENT_TYPES`), ou rien (interrupteur général coupé). Exception : les parcours `engine` du test automatique enregistrent tout **et** font travailler le moteur (`setEngineTest`), qui transmet ses décisions au journal (`EngineTrace` → lignes `eng`, et `EngineLog` en mémoire hors test). Il garde l'identifiant et le service d'origine : une mise à jour conserve sessions, notes et autorisation d'accessibilité.
- **normale** (`LightLock.apk`, identifiant `…lightlock.normal`, installable à côté) : l'app réelle, **seulement ses vraies fonctionnalités**. Son service (`LightLockService`) héberge le moteur.

Les deux éditions écoutent et bloquent Instagram : n'activer qu'un seul service à la fois, et désactiver celui de la normale pendant un enregistrement ou un test automatique de la dev.

Sources : `app/src/main` = le partagé (activité, thème, écrans, `BlockingScreen`, moteur `engine/`, `accessibility/EngineHost.kt`, `rules/RulesStore`, `notice/ActiveNotice`, `ServiceBanner`, `AppVersion`) ; `app/src/dev` = tout l'outillage de test (code, assets, ressources, manifeste, enregistreur) ; `app/src/normal` = ce qui est propre à l'app réelle (manifeste, service, écran). Chaque édition définit `LightLockApp` et `ui.MainScreen`. Tests de l'outillage : `app/src/testDev`. Les chemins `assets/…` cités plus bas sont ceux de la dev.

Règle : rien de ce qui sert uniquement aux tests ne doit entrer dans la normale. `scripts/check-normal-edition.sh` (CI, sur l'APK) vérifie : pas d'assets de test, pas de classes de l'enregistreur (paquets `lightlock/(recorder|auto|cases|routes|export|settings)/` réservés à l'outillage), pas de permission `VIBRATE`/`WAKE_LOCK`, pas de capacité de touches ni de gestes, et exactement les cinq types d'événements du moteur.

## État

- **Moteur** (`engine/`, logique pure, temps explicite, testée par rejeu d'extraits du A23 ; `EngineHost` l'exécute) : onglet Reels renvoyé vers Messages (et Accueil s'il est bloqué), Retour depuis la racine des Messages = quitter Instagram (D1), un seul reel (messages, profils, liens), visionneuse de l'Explorer refermée, clic automatique sur le champ de la Recherche, Retour depuis la recherche vers Messages, ouverture d'Instagram sur Messages (sondage toutes les 100 ms, nouvelle tentative du clic pendant 2,5 s après toute redirection), Accueil consultable par défaut (0.13), avec arrêt du fil à « Vous êtes à jour » (0.8 ; au-delà, l'Accueil est actualisé : deux appuis sur son onglet, 0.9 ; filet 0.16 : un fil qui a dépassé l'encart sans qu'on le voie, déduit des index d'éléments des défilements, est actualisé aussi), disjoncteur (4 actions non provoquées en 3 s, pause de 15 s), interrupteurs par règle (chacune a son défaut, `Rule.defaultOn` : seul « Accueil bloqué » est coupé par défaut), par groupe à trois positions et général (`Rule`, `Group`, `BlockingRules`, `RulesStore`), notification de service actif (`ActiveNotice`, redemandée à la fin du démarrage du téléphone et après une mise à jour par `BootReceiver`, 0.17), onglet relu après le retour d'une autre fenêtre et encart vu pendant que l'onglet est inconnu = Accueil (0.18). Détails : `docs/DESIGN.md`.
- **Confirmé sur le A23** (passage automatique à moteur actif, build 28) : blocage des onglets, un seul reel, disjoncteur, recherche (champ cliqué, Retour vers Messages), interrupteur général, Retour depuis la racine des Messages, ouverture sur Messages (après un départ sur l'Accueil ou depuis Messages, rouverte par le service), encart « Vous êtes à jour » (`end_of_feed_demarcator_container`) et actualisation de l'Accueil. **À confirmer** : le raté d'ouverture signalé dans l'usage réel (0.6, 0.7, 0.8), reproduit par le build 31 (Instagram ouvert sur le fil avec la barre d'onglets sans onglet sélectionné) corrigé en 0.12 par un clic à l'aveugle sur Messages et confirmé par le build 32 (23 vérifications sur 23) ; si d'autres ratés surviennent, le journal du moteur de Réglages (`MOTEUR_…`) pris juste après dit tout (`bar=`, `sel=`, `launch`) ; la règle de l'Explorer sur les clics sans source (0.11) ; notification d'arrière-plan ; interface à groupes ; ce que l'utilisateur ressent pendant l'actualisation de l'Accueil (désormais le défaut, 0.13).
- **Pas écrit, faute de mesures** : reels des demandes de messages (D3), Meta AI (D7), Blend, disposition d'onglets classique. Reste à voir : reels ouverts par un lien ou une notification (P07).
- **Enregistreur** (v0, complet) : outil de diagnostic permanent, qui a servi à écrire le moteur. Parcours manuels restants : P01, P02, P03, P06 à P10 (surtout P07 et P02).

## Identité visuelle

Logo : `LightLock_icon.png` (cadenas blanc neige, glace bleue ; 512 px, opaque depuis le 5 décembre). `docs/logo.png` en est la copie du README (256 px, coins arrondis, 256 couleurs). L'icône de l'app en est tirée (`res/drawable-nodpi/ic_launcher_logo.webp`, silhouette `ic_launcher_monochrome.xml`). Palette dans `ui/Theme.kt` : glace #8999FF à #D0D6FF pour les tuiles, blanc neige pour les blocs, texte bleu nuit, teintes plus profondes de la même teinte pour les commandes. Deux matières dans `ui/Components.kt` : la **glace** (`IceSlab` : tuiles irrégulières, coins coupés) et la **neige** (`SnowBlock` : coins arrondis inégaux). Rester sobre : la glace sert au titre, la neige aux groupes, rien d'autre n'est décoré.

## Contraintes non négociables

1. **Aucune permission INTERNET** (ni ACCESS_NETWORK_STATE). La CI vérifie le manifeste fusionné.
2. **Aucune télémétrie**, aucune bibliothèque réseau, analytics ou rapport de plantage.
3. **Ne jamais lire le texte des nœuds** : ni `text`, ni `contentDescription`, ni `event.text`, nulle part. La CI échoue si ces accès apparaissent. Tout le code qui touche aux nœuds vit dans un paquet nommé `accessibility` (`scripts/check-no-text-access.sh` ne contrôle que ces dossiers).
4. **Légèreté** : le service est filtré sur `com.instagram.android` (hors Instagram, zéro événement). Pas de polling ni de minuteur de surveillance, **sauf trois exceptions voulues par l'utilisateur** : à l'ouverture d'Instagram, l'onglet sélectionné est lu toutes les 100 ms jusqu'à Messages (8 s au plus, 0.7) ; après une redirection, il est relu toutes les 100 ms pendant 2,5 s pour refaire un clic qui n'a pas pris (0.8) ; au retour de la fenêtre principale après une autre fenêtre (retour d'une conversation, 0.18), il est relu toutes les 100 ms pendant 0,8 s au plus, et deux lectures concordantes qui suivent arrêtent la relecture. Avec l'Accueil autorisable, une recherche ciblée de l'encart « Vous êtes à jour » suit chaque défilement de l'Accueil, au plus toutes les 300 ms (toutes les secondes tant que l'onglet est inconnu). Aucun parcours d'arbre hors d'un snapshot demandé par l'utilisateur, dont le coût est mesuré et journalisé.
5. **Licence** : GPL-3.0-or-later.
6. **Cible** : minSdk 26, targetSdk = dernière version stable. Test principal sur Galaxy A23 (One UI).

Les scripts `scripts/check-*.sh` sont lancés par la CI et peuvent l'être en local.

## Stack

Kotlin, Jetpack Compose (Material 3), Gradle Kotlin DSL avec version catalog, kotlinx.serialization, coroutines. Pas de framework d'injection, pas de base de données (fichiers JSON Lines), un seul module `app`. Toute nouvelle dépendance est justifiée dans le message de commit ; aucune dépendance réseau.

## Enregistreur de tests (édition dev)

Les cas viennent de `docs/cases.csv` (colonnes : ID, Scénario, Comportement attendu, Priorité, Statut, À valider sur le A23, Catégorie, Observé sur le A23), converti en `app/src/dev/assets/cases.json` par `scripts/cases-csv-to-json.py` (vérifié par la CI).

**Écrans** : l'accueil est `BlockingScreen` (partagé : titre avec interrupteur général, état du service, règles en quatre groupes à trois positions ; sobre : pas de texte d'aide). Tout le reste est derrière « Outils de test » (`TestToolsScreen`, onglets Parcours, Cas, Sessions, Réglages) :

- **Parcours** : 11 enchaînements de cas liés (`assets/routes.json`, chaque cas au plus une fois), une session par parcours ; Volume bas passe au cas suivant. En tête, la carte **Tests automatiques** : un bouton ouvre Instagram et joue seul les scénarios de `assets/auto.json` (8 parcours `AUTO-…` : 4 « moteur actif » `AUTO-ENG-…` d'abord, puis 4 d'observation moteur en pause ; lignes `a` pour chaque action et `eng` pour les décisions du moteur, voir `docs/FORMAT.md`), puis crée le zip dans Téléchargements. Les étapes `SCAN-…` servent à découvrir des identifiants de vues, les étapes `ENG-<cas>` rejouent un cas avec le moteur actif et des vérifications (`expect:`).
- **Cas** : liste filtrable (catégorie, priorité, statut, recherche) ; détail avec scénario, comportement attendu, Démarrer/Arrêter, résumé à l'arrêt (durée, événements par type, débit), statut du cas, note libre.
- **Sessions** : liste, export zip (partage Android via FileProvider ; Téléchargements via MediaStore sur Android 10+), suppression.
- **Réglages** : état du service, `notificationTimeout` (0, 50, 100, 200 ms), mode brut ou compact, plafond de taille par session (20 Mo par défaut), vues non importantes (désactivé par défaut), **journal du moteur** (les 600 dernières décisions, hors test, enregistrables comme session `MOTEUR_…`), informations sur l'appareil.

**Service** : `packageNames="com.instagram.android"`, capacité `canRetrieveWindowContent`, flag `flagReportViewIds`. Marqueurs : filtrage des touches actif seulement pendant un enregistrement ; Volume bas = marqueur, Volume haut = snapshot, touche consommée seulement si Instagram est au premier plan, courte vibration. Service et UI partagent le même processus, via l'interface `RecorderController` (démarrer, arrêter, marqueur, snapshot) pour permettre une séparation ultérieure.

**Sessions** : JSON Lines, `sessions/<ID>_<yyyyMMdd-HHmmss>.jsonl`, format dans `docs/FORMAT.md`. Aucune donnée textuelle d'Instagram. Un snapshot s'exécute dans le processus d'Instagram et peut le ralentir : toujours journaliser son coût, jamais en déclencher à haute fréquence.

**`TabLabelCapture`** (lecture du `contentDescription` de la zone basse de l'écran si les ids de vues disparaissaient) : **non codée**, VAR-08 étant résolu sur le A23 (les ids `*_tab` sont exposés). À écrire seulement si une autre version d'Instagram ou un autre appareil les perd ; ce serait la seule exception à la règle 3, désactivée par défaut, avec avertissement avant activation.

**Tests automatiques** : le mode n'existe que lorsque l'utilisateur appuie sur le bouton ; au repos, rien ne change. `AutoExecutor` (paquet `accessibility`) fait des recherches ciblées par id de vue (`findAccessibilityNodeInfosByViewId`), jamais de parcours complet hors snapshot, et ne lit aucun texte. Capacité `canPerformGestures` et permission `WAKE_LOCK` (écran allumé) : ni l'une ni l'autre n'est réseau ; après une mise à jour qui ajoute une capacité, désactiver puis réactiver le service. Instagram s'ouvre depuis le bouton ; dans les parcours « moteur actif », un script peut en sortir (`home`, Retour depuis la racine des Messages que le moteur traduit en départ) et le service le rouvre (`launch` : intention de lancement depuis le service, sinon liste des applications récentes ; Android peut refuser, le rapport le dit). Dans les parcours d'observation, un script ne sort jamais d'Instagram, sauf le dernier cas (NAV-03), et s'arrête proprement si Instagram quitte l'écran. `rules:` change les règles et l'interrupteur général le temps du test ; `AutoRun` les restaure à la fin (ou à l'annulation). Aucun script ne saisit, n'envoie, n'aime ni ne publie : la seule saisie est une lettre dans le champ de recherche, effacée ensuite (`setText`).

## Version

`MAJEUR.MINEUR` à partir de 0.1 : `versionName` dans `app/build.gradle.kts` (à la main ; la dev ajoute `-dev`), affiché en tête de l'accueil et dans Réglages > À propos avec le numéro de build (`versionCode` = numéro de run de la CI), écrit dans l'en-tête de chaque session. Chaque changement notable va dans `CHANGELOG.md`. Une version stabilisée reçoit un tag `vX.Y` (poussé par l'utilisateur ; la CI publie une préversion avec l'APK) ; les builds de test restent les releases `build-<run>`.

## Build et installation

- CI GitHub Actions : à chaque push, JDK 17, `./gradlew assembleDebug`, contrôles (pas d'INTERNET, règle sur le texte, édition normale, cas), APK en artefact ; sur un tag `v*`, release avec l'APK. Un push qui ne touche que des `.md` ne déclenche pas de build. Le bac à sable de Claude n'a pas de réseau pour Gradle : la CI est la référence.
- Chaque push sur `main` crée une release `build-<run>` « latest » (les 10 plus récentes gardées) avec `LightLock.apk` et `LightLock-dev.apk`. `INSTALL_ANDROID.md` (4 étapes, à garder très court) pointe vers `releases/latest/download/…`. L'utilisateur ne veut dépendre d'aucun outil tiers (ni Obtainium ni F-Droid) pour installer.
- Google Play Protect bloque l'installation d'un APK à service d'accessibilité venu d'un navigateur ou d'un gestionnaire de fichiers : ne jamais masquer le service ni déclarer `isAccessibilityTool` pour y échapper.
- L'APK est signé avec la clé de debug publique `app/debug.keystore` (mot de passe `android`, versionnée exprès) pour que chaque build s'installe par-dessus le précédent. Cette clé ne doit jamais servir à une vraie release.
- Installation sur le A23 : `INSTALL_ANDROID.md`, ou `scripts/install-android.sh` par USB (dev par défaut, `--normal` pour la normale). Android 13+ : « Autoriser les paramètres restreints » (le script le fait), puis activer le service dans Accessibilité.

## Conventions

- Code, identifiants, commentaires et messages de commit en anglais. Chaînes de l'interface en français (`res/values`), traduction anglaise plus tard.
- Petits commits. Tests unitaires pour la logique pure (moteur, formatage, agrégation, chargeur de cas) ; pas de tests instrumentés pour l'instant.
- Réponds à l'utilisateur en français, de façon courte et concrète. Ne pose une question que si la réponse change ce que tu codes.
