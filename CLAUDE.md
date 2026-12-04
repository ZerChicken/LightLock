# LightLock : contexte pour Claude Code

LightLock est une application Android open source qui transforme Instagram en messagerie seule. Seuls Messages, Profil et Recherche restent utilisables, et les reels sont bloqués sauf un reel envoyé par un ami dans un DM (un seul, pas de défilement ensuite). L'app est entièrement hors ligne, sans télémétrie, et doit rester extrêmement légère.

Le design produit (politique par écran, moteur, décisions) est dans `docs/DESIGN.md`. Ce fichier fixe les règles de travail et la spécification de la phase actuelle.

## Deux éditions : développement et normale

L'app existe en deux éditions (product flavors Gradle `dev` et `normal`, dimension `edition`) :

- **dev** (`LightLock-dev.apk`, `versionName` « 0.7-dev », identifiant `io.github.zerchicken.lightlock`) : tout ce qui est décrit plus bas, l'enregistreur de tests, les cas, les parcours, les tests automatiques, les sessions et leurs réglages. Depuis la 0.4 elle bloque aussi, comme la normale (même moteur), par défaut ; l'interrupteur général est sur l'écran d'accueil, commun aux deux éditions. `RecorderService` a trois états exclusifs : enregistrement ou test automatique (tous les types d'événements, moteur en pause, pour que les enregistrements montrent Instagram seul), blocage (les cinq types du moteur, `ENGINE_EVENT_TYPES`), ou rien (interrupteur général coupé, aucun type). Elle garde l'identifiant et le service `RecorderService` d'origine : une mise à jour conserve les sessions, les notes des cas et l'autorisation d'accessibilité.
- **normale** (`LightLock.apk`, identifiant `io.github.zerchicken.lightlock.normal`, installable à côté de la dev) : l'application réelle, avec **seulement ses vraies fonctionnalités**. Depuis la 0.2 le moteur de blocage tourne dans son service (`LightLockService` → `EngineHost` → `engine.Engine`) : onglets Accueil et Reels renvoyés vers Messages, Retour depuis la racine des Messages = quitter Instagram (D1), contrôle au lancement et à la reprise, visionneuse de l'Explorer refermée, disjoncteur. Il écoute cinq types d'événements seulement (`typeViewSelected|typeViewClicked|typeViewScrolled|typeWindowStateChanged|typeViewTextSelectionChanged`, vérifié par la CI ; le défilement ne sert qu'aux conteneurs de pages, la sélection de texte qu'au champ de la Recherche). Depuis la 0.3, la règle « un seul reel » (cartes de DM, profils, liens) et la fermeture d'un reel ouvert depuis l'Explorer sont aussi écrites ; depuis la 0.5, le clic automatique sur le champ de la Recherche et le message du disjoncteur ; depuis la 0.6, un disjoncteur qui ne compte que les redirections non provoquées (4 en 3 s, pause de 15 s) et un interrupteur par règle (`Rule`, `BlockingRules`, `RulesStore`, lus par `EngineHost` à chaque événement) ; depuis la 0.7, un interrupteur général (`RulesStore.enabled` : coupé, les services n'écoutent plus rien), la notification de service actif (`notice.ActiveNotice` : le service d'accessibilité passe au premier plan, type `specialUse`), l'ouverture sur Messages avec sondage toutes les 100 ms, le retour depuis la recherche vers Messages et l'immunité de la visionneuse au rechargement des Reels. Les deux éditions écoutent et bloquent Instagram : n'activer qu'un seul service à la fois, et désactiver celui de la normale pendant un enregistrement ou un test automatique de la dev.

Répartition des sources : `app/src/main` = ce que les deux éditions partagent (activité, thème, composants d'écran, `ServiceBanner`, `AppVersion`) ; `app/src/dev` = tout l'outillage de test (code, assets, ressources, manifeste, service de l'enregistreur) ; `app/src/normal` = ce qui est propre à l'app réelle (son manifeste, son service, son écran). Le moteur et son hôte (`engine/`, `accessibility/EngineHost.kt`) sont dans `src/main`, donc la dev les embarque aussi. Les deux éditions définissent chacune `LightLockApp` et `ui.MainScreen`. Les tests unitaires de l'outillage sont dans `app/src/testDev`. Règles :

- Rien de ce qui sert uniquement aux tests ne doit entrer dans la normale : la CI le vérifie (`scripts/check-normal-edition.sh` : pas d'assets de test, pas de classes de l'enregistreur, pas de permission `VIBRATE`/`WAKE_LOCK`, pas de capacité de touches ni de gestes).
- Le moteur de blocage est dans `src/main` (partagé) et les deux services l'hébergent (`EngineHost`) ; seule l'interface propre à chaque édition reste dans son dossier.
- Les chemins cités plus bas (`assets/…`, écrans, enregistreur) sont ceux de l'édition dev, dans `app/src/dev`.

## Phase actuelle : l'enregistreur de tests (v0)

La seule fonctionnalité pour l'instant est un enregistreur guidé. Sur le téléphone de test (Samsung Galaxy A23, installation par APK), il collecte les signaux d'accessibilité qu'Instagram émet pendant chaque cas de test. Ces enregistrements serviront ensuite à écrire le moteur de blocage. Le mode « cas de tests » est permanent : il restera comme outil de diagnostic après la v0.

Les cas viennent de `docs/cases.csv` (107 cas : DEM-01, NAV-03, REE-03, etc. ; converti en `app/src/dev/assets/cases.json` par `scripts/cases-csv-to-json.py`), exporté du tableau « Cas à traiter » par l'utilisateur. Si le fichier est absent, demande-le avant de coder le chargeur. Colonnes : ID, Scénario, Comportement attendu, Priorité, Statut, À valider sur le A23, Catégorie, Observé sur le A23.

## Contraintes non négociables

1. **Aucune permission INTERNET** (ni ACCESS_NETWORK_STATE). La CI vérifie le manifeste fusionné et échoue sinon.
2. **Aucune télémétrie**, aucune bibliothèque réseau, analytics ou rapport de plantage.
3. **Ne jamais lire le texte des nœuds** : ni `text`, ni `contentDescription`, ni `event.text`, nulle part. Seule exception : `TabLabelCapture` (voir plus bas), désactivée par défaut. La CI échoue si ces accès apparaissent ailleurs.
4. **Légèreté** : le service est filtré sur le paquet `com.instagram.android` (hors Instagram, zéro événement). Pas de polling, pas de minuteur de surveillance, **sauf une exception voulue par l'utilisateur (0.7)** : à l'ouverture d'Instagram, l'onglet sélectionné est lu toutes les 100 ms jusqu'à Messages (8 s au plus). Aucun parcours d'arbre en dehors d'un snapshot demandé explicitement par l'utilisateur, dont le coût est mesuré et journalisé.
5. **Licence** : GPL-3.0-or-later (à confirmer par l'utilisateur au moment de la création du dépôt).
6. **Cible** : minSdk 26, targetSdk = dernière version stable. Test principal sur Galaxy A23 (One UI) ; relever la version d'Android au premier test.

Convention imposée par la CI : tout le code qui touche aux nœuds d'accessibilité vit dans un paquet nommé `accessibility` (`scripts/check-no-text-access.sh` ne contrôle que ces dossiers). Les scripts `scripts/check-*.sh` sont lancés par la CI et peuvent l'être en local.

## Stack

Kotlin, Jetpack Compose (Material 3), Gradle Kotlin DSL avec version catalog, kotlinx.serialization pour le JSON, coroutines. Pas de framework d'injection, pas de base de données (fichiers JSON Lines), un seul module `app`. Toute nouvelle dépendance est justifiée dans le message de commit ; aucune dépendance réseau.

## Spécification de l'enregistreur v0

### Écrans (minimalistes)

Depuis la 0.5, l'écran d'accueil de la dev est `BlockingScreen` (partagé avec la normale : état du service, règles, interrupteur « Blocage ») ; tout ce qui suit est derrière son bouton « Outils de test » (`TestToolsScreen`, onglets Parcours, Cas, Sessions, Réglages, plus « ‹ Blocage » pour revenir).

0. **Parcours** (premier onglet des outils de test) : 10 enchaînements de cas liés, dans un ordre fixé (`app/src/dev/assets/routes.json`, validé par un test : chaque cas apparaît au plus une fois). Une seule session par parcours ; Volume bas passe au cas suivant (marqueur avec `case`, bulle qui affiche le cas), et le détail du parcours montre le cas en cours. Les cas atteints passent à « En cours ». Les cas non enregistrables pour l'instant (moteur, mesures hors enregistreur) restent dans l'écran Cas, hors parcours.
   En tête de l'écran, la carte **Tests automatiques** : un seul bouton, « Lancer les tests automatiques », ouvre Instagram et joue seul les scénarios scriptés dans `assets/auto.json` (4 parcours `AUTO-…`, une session par parcours, lignes `a` pour chaque action, voir `docs/FORMAT.md`), puis crée le zip dans Téléchargements. Seules des actions dans Instagram, sur des identifiants de vues connus, sont automatisables ; tout ce qui demande un autre appareil, une autre appli ou un réglage Android reste manuel. Les étapes `SCAN-…` servent à découvrir les identifiants manquants (snapshots).
1. **Cas** : liste des cas (asset `cases.json` généré depuis le CSV), filtres par catégorie, priorité et statut local, recherche. Chaque ligne : ID, scénario, priorité, statut local, nombre de sessions.
2. **Détail et enregistrement** : scénario, comportement attendu, points à valider. Bouton Démarrer/Arrêter. Si le service n'est pas activé : bouton vers les réglages d'accessibilité. Consigne affichée : « Ouvre Instagram, joue le scénario ; Volume bas = marqueur, Volume haut = snapshot ». À l'arrêt : résumé (durée, événements par type, débit par seconde), statut du cas (À tester, En cours, OK, À corriger, Décision requise, Hors périmètre), note libre.
3. **Sessions** : liste, export zip (feuille de partage Android via FileProvider, et enregistrement dans Téléchargements via MediaStore sur Android 10+), suppression.
4. **Réglages** : état du service ; `notificationTimeout` (0, 50, 100, 200 ms) ; mode brut ou compact ; plafond de taille par session (20 Mo par défaut) ; inclure les vues non importantes (désactivé par défaut) ; informations sur l'appareil (`TabLabelCapture` : non codée, voir plus bas).

### Service d'accessibilité

- `packageNames="com.instagram.android"` ; capacité `canRetrieveWindowContent` ; flag `flagReportViewIds`.
- Au repos (aucun enregistrement) : le service ne demande aucun type d'événement (ou le minimum). À vérifier sur l'appareil que cela coupe bien la réception.
- Pendant un enregistrement : tous les types d'événements utiles (changement de fenêtre, contenu, clic, sélection, défilement, focus, début et fin d'interaction tactile).
- Marqueurs : `canRequestFilterKeyEvents` + `FLAG_REQUEST_FILTER_KEY_EVENTS` activé seulement pendant l'enregistrement. Volume bas = marqueur, Volume haut = snapshot. La touche est consommée uniquement si Instagram est au premier plan. Courte vibration pour confirmer. Si l'interception ne fonctionne pas sous One UI, signale-le à l'utilisateur et propose une alternative (action de notification, par exemple) avant de la coder.
- Dans la v0 le service et l'UI partagent le même processus. Passe par une interface étroite (`RecorderController` : démarrer, arrêter, marqueur, snapshot) pour pouvoir insérer plus tard une séparation en deux processus.

### Format des sessions (JSON Lines, un fichier par session)

Nom : `sessions/<ID-DU-CAS>_<yyyyMMdd-HHmmss>.jsonl`. Aucune donnée textuelle d'Instagram.

- Ligne d'en-tête : version du format, ID du cas, horodatage, appareil (modèle, version d'Android, langue, densité, taille de police), version d'Instagram (`versionName`, `versionCode`), réglages du service (timeout, flags, types d'événements).
- Ligne d'événement : temps depuis le début, `eventTime` de l'événement et heure de réception (leur écart donne le retard de livraison), type, classe, paquet, id de fenêtre, et pour la source : id de vue (`viewIdResourceName`), classe, drapeaux (cliquable, sélectionné, focalisé, défilable, visible), bornes à l'écran, nombre d'enfants, identifiants et classes des ancêtres. Pour les défilements : position, maximum, index de début et de fin, nombre d'éléments. Aussi `windowChanges`, `contentChangeTypes`, `action`.
- Ligne de marqueur : temps, numéro de séquence.
- Ligne de snapshot : temps, coût en ms, nombre de nœuds, indicateur de troncature, puis une liste de nœuds (profondeur, classe, id de vue, drapeaux, bornes, nombre d'enfants, `CollectionInfo`). Plafond de nœuds et de durée.
- Mode compact : les événements de changement de contenu sont agrégés par seconde et par id de source (comptes), les autres restent bruts.
- Dernière ligne : résumé (comptes par type, histogramme par seconde, événements perdus).

Un snapshot s'exécute dans le processus d'Instagram et peut le ralentir : toujours journaliser son coût, et ne jamais en déclencher automatiquement à haute fréquence.

### `TabLabelCapture` (désactivée par défaut)

Pour le cas où les identifiants de vues seraient absents (VAR-08) : capture du `contentDescription` des seuls nœuds situés dans la zone basse de l'écran (barre d'onglets ; hauteur à régler, par exemple 12 %). Une seule fonction, dans un seul fichier. Avertissement affiché avant activation.

**État : non codée, ni son réglage.** VAR-08 est résolu sur le A23 (Instagram 457.0.0.55.73, Android 14) : les identifiants de vues sont exposés (`feed_tab`, `clips_tab`, `direct_tab`, `search_tab`, `profile_tab`), donc aucun texte n'est nécessaire. À écrire seulement si une autre version d'Instagram ou un autre appareil perd ces identifiants.

### Tests automatiques : règles propres à ce mode

- Le mode automatique n'existe que lorsque l'utilisateur appuie sur le bouton ; au repos, rien ne change (aucun polling). Pendant l'exécution, `AutoExecutor` (dans le paquet `accessibility`) fait des recherches ciblées par identifiant de vue (`findAccessibilityNodeInfosByViewId`), jamais de parcours d'arbre complet hors snapshot, et ne lit aucun texte.
- Capacité `canPerformGestures` (taps et glissements) et permission `WAKE_LOCK` (écran allumé pendant l'exécution) : ni l'une ni l'autre n'est réseau. Après une mise à jour qui ajoute une capacité, il faut désactiver puis réactiver le service.
- Instagram ne peut être ouvert que depuis le bouton (LightLock au premier plan) : un script ne doit jamais sortir d'Instagram, sauf le dernier cas (NAV-03, test asserté), et le moteur d'exécution s'arrête proprement si Instagram quitte l'écran.
- Aucun script ne saisit, n'envoie, n'aime ni ne publie : la seule saisie est une lettre dans le champ de recherche, effacée ensuite (`setText`).

## Ordre de travail (chaque étape finit par un commit et un APK installable)

1. Projet Gradle minimal, écran vide, CI GitHub Actions qui produit l'APK debug, contrôle de l'absence d'INTERNET et règle sur l'accès au texte.
2. Service d'accessibilité et enregistreur brut vers un fichier JSON Lines, export.
3. Écran des cas, détail, démarrage et arrêt d'une session, résumé.
4. Marqueurs et snapshots par touches de volume.
5. Réglages (timeout, mode compact, vues non importantes), plafond de taille, export zip.

État : les étapes 1 à 5 sont faites (la v0 est complète), plus les parcours et les tests automatiques. Deux passages automatiques ont été joués sur le A23 (build 15 : 0 échec sur 144 actions) ; leurs mesures sont dans `docs/OBSERVATIONS.md`. Les parcours manuels P04 (reels reçus en message) et P05 (profils, reels à fermer) ont été joués le 4 décembre ; leurs mesures sont dans `docs/OBSERVATIONS.md`. Restent les autres parcours manuels (P01, P02, P03, P06 à P10), surtout P07 (liens et notifications) et P02 (vrais appuis sur les onglets).

La phase suivante (hors v0) : le moteur de règles décrit dans `docs/DESIGN.md`. Les expériences d'actions sont faites pour l'essentiel (clic sur un onglet par id, Retour, focus de la recherche : tous réussis ; latence estimée dans le design). Le moteur est écrit à ce jour pour tout ce qui ne dépend pas de P04 et P05 : paquet `engine` (`src/main`, logique pure, temps explicite, testée par rejeu d'extraits des enregistrements du A23) et `EngineHost` (branche le moteur sur un service et exécute ses actions), hébergé par `LightLockService` de la normale et par `RecorderService` de la dev (0.4, activé par défaut). Il n'a pas encore été essayé sur le téléphone : à vérifier en premier, la sortie par Retour depuis Messages (D1), le lancement à froid et la reprise (ordre des événements), le clic sur le champ de la Recherche, puis le passage au reel suivant depuis un message. Pas écrit, faute de mesures : reels des demandes de messages (D3), Meta AI (D7), Blend, disposition d'onglets classique. La règle « un seul reel » est écrite (0.3) d'après P04 et P05 ; reste à voir les reels ouverts par un lien ou une notification (P07). Les décisions D1 à D10 sont prises (`docs/DESIGN.md`).

## Version

Numérotation `MAJEUR.MINEUR`, à partir de **0.1** : `versionName` dans `app/build.gradle.kts` (changé à la main ; l'édition dev ajoute le suffixe `-dev`), affiché en tête de l'écran d'accueil (« v0.1 », « v0.1-dev ») et dans Réglages > À propos avec le numéro de build (`versionCode` = numéro de run de la CI), et écrit dans l'en-tête de chaque session (`app`, `appCode`). Chaque changement notable est noté dans `CHANGELOG.md`. Une version stabilisée reçoit un tag `vX.Y` (la CI publie alors une préversion avec l'APK) ; les builds de test restent les releases `build-<run>`.

## Build et installation

- CI GitHub Actions : à chaque push, JDK 17, `./gradlew assembleDebug`, contrôle du manifeste (pas d'INTERNET), contrôle de la règle sur le texte, publication de l'APK en artefact. Sur un tag `v*` : publication d'une release avec l'APK.
- Le bac à sable de Claude n'a pas de réseau pour Gradle : la CI est la référence de build.
- Distribution de test : chaque push sur `main` crée une release `build-<numéro de run>` marquée « latest » (les 10 plus récentes sont gardées) avec deux APK : `LightLock.apk` (normale) et `LightLock-dev.apk` (développement). Le bouton du README mène à `INSTALL_ANDROID.md` (guide en 4 étapes, à garder très court), qui pointe vers `releases/latest/download/LightLock.apk` et `…/LightLock-dev.apk`. L'utilisateur ne veut dépendre d'aucun outil tiers (pas d'Obtainium ni de F-Droid) pour installer. Un push qui ne touche que des `.md` ne déclenche pas de build. Google Play Protect bloque l'installation d'un APK à service d'accessibilité venu d'un navigateur ou d'un gestionnaire de fichiers : ne jamais masquer le service ni déclarer `isAccessibilityTool` pour y échapper. L'APK est signé avec la clé de debug publique `app/debug.keystore` (mot de passe `android`, versionné exprès) pour que chaque build s'installe par-dessus le précédent ; `versionCode` vient de `GITHUB_RUN_NUMBER`. Cette clé ne doit jamais servir à une vraie release.
- Installation sur le A23 : `INSTALL_ANDROID.md`, ou `scripts/install-android.sh` par USB (édition dev par défaut, `--normal` pour la normale). Sur Android 13 et plus, ouvrir Infos de l'appli, menu ⋮, « Autoriser les paramètres restreints » (le script le fait), puis activer le service dans Accessibilité, Applications téléchargées.

## Conventions

- Code, identifiants, commentaires et messages de commit en anglais. Chaînes de l'interface en français (`res/values`), traduction anglaise plus tard.
- Petits commits. Tests unitaires pour la logique pure (formatage, agrégation, chargeur de cas) ; pas de tests instrumentés pour l'instant.
- Réponds à l'utilisateur en français, de façon courte et concrète. Ne pose une question que si la réponse change ce que tu codes.
