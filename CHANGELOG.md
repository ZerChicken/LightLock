# Changelog

`MAJEUR.MINEUR`, dans `versionName` (`app/build.gradle.kts`) ; chaque build de la CI a en plus son numéro (`versionCode`).

## 0.19

LightLock peut se mettre à jour sans réinstaller l'APK, et seul le propriétaire du dépôt peut lui dire quoi.

- **Config pilotée par des données** : les identifiants de vues d'Instagram (onglets, champ de recherche, pagers, cases de l'Explorer, encart « Vous êtes à jour »), toutes les durées du moteur et du disjoncteur, les réglages de l'hôte et la position par défaut de chaque règle sont dans `assets/config.json` (`EngineConfig`, `ConfigParser`). Ce que fait une règle reste dans le code. Lecteur JSON maison (`config/MiniJson`, strict) : pas de dépendance de plus.
- **Vérification au lancement** : à l'ouverture de l'écran principal (au plus une fois tous les 15 minutes), une requête en lecture seule demande à GitHub un manifeste signé de la dernière release. Un état s'affiche sous « Service actif » (à jour, configuration mise à jour, version disponible, erreur), sans bouton. Un interrupteur en bas de l'accueil coupe les vérifications.
- **Configuration : automatique** : si le manifeste liste des fichiers que l'app connaît tous et qui lui conviennent (`minApp`), ils sont téléchargés, vérifiés (signature du manifeste, hash, bornes du lecteur) et appliqués sans rien demander ; l'`Engine` est reconstruit à l'événement suivant, les interrupteurs que l'utilisateur n'a pas touchés suivent les nouveaux défauts.
- **APK : sur confirmation** : un fichier inconnu (ou qui demande une app plus récente) signifie qu'il faut l'APK entière : une fenêtre propose de la télécharger et de l'installer (session `PackageInstaller`, Android redemande sa confirmation). Une version plus récente qu'aucun fichier n'exige est seulement signalée dans l'état. Permissions : `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION`.
- **Sécurité** : manifeste signé en ECDSA P-256 (clé publique épinglée dans l'APK, privée dans les secrets de la CI), numéro de série croissant (pas de retour en arrière), hôtes `github.com` et `*.githubusercontent.com` seulement, redirections revérifiées, tailles bornées, durées bornées (le disjoncteur garde des planchers, rien ne sonde plus vite que 100 ms). Une configuration téléchargée qui fait sauter 3 fois le disjoncteur en 10 minutes est abandonnée : la configuration intégrée reprend, et cette version n'est plus reprise.
- **Politique réseau** : le seul code réseau est `update/GitHubClient.kt` (GET, sans corps ni cookie). `scripts/check-no-network-permission.sh` devient `scripts/check-network-policy.sh` (sources et APK) et échoue si du code réseau apparaît ailleurs, si la classe fait autre chose que lire, ou si une permission réseau autre que `INTERNET` est déclarée. Les contraintes 1 et 2 de `CLAUDE.md` et le README sont réécrits en conséquence.
- **CI** : chaque build de `main` publie `config.json`, `manifest.json` et `manifest.sig` (si le secret `LIGHTLOCK_UPDATE_KEY` existe) ; la signature est revérifiée contre la clé publique de l'app avant publication ; modifier `config.json` sans augmenter sa `version` fait échouer la CI. Les APK sont signées par la clé privée (`LIGHTLOCK_KEYSTORE_B64`) quand elle existe, sinon par la clé de debug publique.
- **À faire une fois** : la première APK signée par la clé privée ne s'installe pas par-dessus une APK signée par la clé de debug : désinstaller puis réinstaller chaque édition (les sessions et notes de la version de développement sont perdues : les exporter avant). Voir `docs/UPDATES.md`.
- **Tests** : 60 nouveaux (lecteur JSON, bornes de la config, couverture du `config.json` intégré, signature vérifiée contre une fixture `openssl`, manifeste produit par `make-update-manifest.py`, hôtes autorisés, planificateur, garde du disjoncteur).
- **Toujours pas fait** : le « Voir plus » du fil (aucun identifiant connu, le texte ne se lit pas).

## 0.18

Les vérifications de l'Accueil ne se perdent plus au retour d'une conversation.

- **Le problème** : au retour d'une conversation, Instagram n'envoie aucun événement de sélection d'onglet, seulement deux changements de fenêtre. Le moteur ne savait l'onglet que par une seule lecture de la barre, faite trop tôt ou périmée ; si elle ratait (barre sans onglet sélectionné, ou ancien onglet encore marqué), l'Accueil n'était plus surveillé jusqu'au prochain clic sur un onglet : le fil pouvait être dépassé sous « Vous êtes à jour ».
- **Relecture après une autre fenêtre** : l'onglet est relu toutes les 100 ms pendant 0,8 s au plus (deux lectures concordantes d'affilée l'arrêtent, un événement de sélection ou une autre fenêtre l'annule). Si l'onglet lu diffère de celui que le moteur croyait, il est traité comme l'arrivée de la fenêtre principale : Accueil bloqué ou Reels renvoyés vers Messages, champ de la Recherche cliqué. Troisième exception voulue à « pas de polling » (voir `CLAUDE.md`).
- **Onglet inconnu** : quand la barre est là sans onglet sélectionné, l'encart « Vous êtes à jour » est cherché sur les défilements, au plus toutes les secondes. Il n'existe que dans le fil de l'Accueil : le voir prouve que l'Accueil est affiché, et les vérifications reprennent (actualisation comprise).
- **Pas encore fait** : le « Voir plus » du fil (aucun identifiant dans les enregistrements ; le texte ne se lit pas).
- **Tests** : 10 nouveaux (lecture périmée corrigée, Accueil bloqué trouvé après un retour, arrêt anticipé, arrêt par le temps, pas de relecture sans autre fenêtre, annulation, onglet inconnu levé par l'encart, actualisation depuis l'onglet inconnu, fréquence, désactivation hors Accueil limité).

## 0.17

Après un redémarrage du téléphone, la notification de LightLock est redemandée au bon moment.

- **Ce qui ne change pas** : le service d'accessibilité est relancé par Android lui-même après un redémarrage, tant qu'il est activé dans les réglages d'accessibilité ; le blocage n'a donc jamais dépendu de l'application.
- **Notification** : depuis Android 12, un service ne peut pas passer au premier plan depuis l'arrière-plan, sauf juste après la fin du démarrage du téléphone ou une mise à jour de l'application. Si le service se connectait hors de cette fenêtre, la notification n'apparaissait qu'à l'ouverture de l'application. Un récepteur (`BootReceiver`, `BOOT_COMPLETED` et `MY_PACKAGE_REPLACED`) la redemande maintenant à ce moment ; il ne fait rien d'autre.
- **Permission** : `RECEIVE_BOOT_COMPLETED` (permission normale, accordée à l'installation, sans rapport avec le réseau).
- **À vérifier sur le A23** : redémarrer le téléphone, le déverrouiller, et voir si la notification « LightLock actif » apparaît sans ouvrir l'application. Si le blocage ne reprend pas, le journal du moteur (Réglages) pris juste après dit ce qui s'est passé.

## 0.16

Filet supplémentaire sous « Vous êtes à jour » : un fil qui a dépassé l'encart sans qu'on le voie est ramené en haut.

- **Le problème** : l'encart n'existe plus dans l'arbre d'Instagram dès qu'il est passé au-dessus de l'écran. Quand un défilement le dépassait entre deux recherches (élan fort, fil qui défile seul), le moteur ne voyait plus rien : l'utilisateur restait sous l'encart et pouvait défiler dans les suggestions et leurs reels.
- **Le filet** : chaque défilement vertical du fil porte les index des éléments affichés (`fromIndex`, `toIndex`, `itemCount`), lus sans appel vers Instagram. Quand l'encart est vu, le moteur retient l'index du dernier élément affiché : l'encart n'est pas plus loin. Dès que le premier élément affiché dépasse cet index, l'Accueil est actualisé comme quand l'encart monte au-dessus de la limite (même délai de 2 s, pas compté pour le disjoncteur). Il n'y a pas de nouvel interrupteur : ce filet suit « Arrêt à « Vous êtes à jour » ».
- **Garde-fous** : la valeur retenue est oubliée à l'actualisation, quand le nombre d'éléments diminue (fil rechargé) et après 30 min ; un encart vu pendant une actualisation ne compte pas. Seuls les défilements verticaux comptent (API 28 et plus ; la bande des stories défile de côté). Rejoué sur les trois enregistrements `AUTO-ENG-HOME` du A23 (72 actualisations) : le filet ne se déclenche jamais avant la règle existante.
- **Limite** : un encart jamais vu depuis la dernière actualisation (fil ouvert déjà sous l'encart, saut direct) n'est pas détecté. Les lignes `feed` du journal portent désormais `fi=`, `ti=`, `ic=` et `max=`, et une ligne `past …` quand le filet agit, pour comprendre le cas si l'utilisateur le rencontre encore.
- **Tests** : 7 nouveaux (encart perdu de vue, jamais vu, vu pendant une actualisation, fil remplacé ou trop ancien, plus petite borne gardée, activation seulement Accueil consultable et limité, disjoncteur).

## 0.15

Allègements internes, sans changement de comportement.

- **Moteur (hôte)** : `lookAtTabs()` cherchait l'onglet Accueil deux fois (présence de la barre, puis sélection) ; une seule recherche sert aux deux, soit un appel de moins vers Instagram à chaque sondage. Les noms complets des ids de vues (`com.instagram.android:id/…`) sont construits une fois, plus à chaque recherche. Le `Rect` du marqueur « Vous êtes à jour » est réutilisé. Le rappel d'échéance du moteur n'est plus retiré puis reposté à chaque événement : il n'est reposté que si l'échéance change.
- **Interface** : les facettes de la plaque de glace (`IceSlab`) ne sont recalculées que quand sa taille change, pas à chaque dessin ; les couleurs restent lues à chaque dessin (le thème peut changer).
- **APK** : les fichiers de métadonnées des bibliothèques que rien ne lit à l'exécution (`META-INF/*.version`, `DebugProbesKt.bin`, `*.kotlin_builtins`) ne sont plus empaquetés. Les textes de licence (Apache 2.0) et `META-INF/services` sont conservés.

## 0.14

Un spam sur l'onglet Reels ne contourne plus le blocage, et un reel atteint malgré tout ne se défile pas.

- **Appuis rapides sur Reels (ou l'Accueil bloqué)** : un second appui moins de 400 ms après le premier était pris pour l'écho de la même redirection et ignoré, sans nouvelle tentative (Messages venait d'être sélectionné, donc plus rien ne vérifiait) : l'utilisateur restait sur Reels, rechargé. Le délai de 400 ms ne vaut plus que **tant qu'aucun onglet autorisé n'a été sélectionné** depuis la redirection ; un onglet bloqué sélectionné de nouveau est un nouvel appui, renvoyé aussitôt.
- **Défilement sur l'onglet Reels** : si le moteur voit l'utilisateur sur l'onglet Reels bloqué et que le pager visible change de page, il clique Messages, comme pour un reel reçu en message. Geste de l'utilisateur : ni compté, ni retenu par le disjoncteur (la pause de 15 s ne laisse donc plus défiler librement). Les événements du pager qui suivent une redirection (rechargement de l'onglet par lui-même) restent ignorés 2,5 s tant que le moteur ne voit pas l'utilisateur revenu sur Reels.
- **Interface** : le curseur à trois positions de chaque groupe devient « aucun / | / tous », une bande en parallélogramme (pointes en bas à gauche et en haut à droite) dont la position choisie est remplie ; le « | » est lu « Au choix » par les lecteurs d'écran. Le fonctionnement ne change pas.
- **Logo** : nouveau `LightLock_icon.png` (bleu opaque, même cadenas). `docs/logo.png` (README) et l'icône de l'application (`ic_launcher_logo.webp`, fond adaptatif `#5876F5`) sont regénérés ; la silhouette du thème monochrome est inchangée.
- **Édition dev** : l'étape `ENG-REELS-SPAM` du parcours `AUTO-ENG-TABS` appuie huit fois sur Reels à 250 ms d'intervalle et vérifie qu'on revient sur Messages.
- **Tests** : appuis rapides sur Reels et Accueil, délai conservé tant que Messages n'est pas affiché, défilement sur Reels (page ≥ 1, caché, règle coupée, huit balayages sans pause du disjoncteur, disjoncteur en pause, rechargement après redirection).

## 0.13

Réglages par défaut : l'Accueil est consultable et le fil s'arrête à « Vous êtes à jour ».

- **Défauts** : « Accueil bloqué » est coupé et « Arrêt à « Vous êtes à jour » » est actif. Sans rien toucher, l'onglet Accueil n'est plus renvoyé vers Messages ; passé l'encart « Vous êtes à jour », le moteur actualise l'Accueil. Les autres règles restent actives par défaut. Pour bloquer l'Accueil comme avant : activer « Accueil bloqué » (ou le groupe Accueil sur « Tous »).
- **Réglages déjà enregistrés** : seuls les écarts au défaut sont gardés. Un « Accueil bloqué » coupé à la main devient le défaut ; un Accueil qui était bloqué (l'ancien défaut) devient consultable. Les autres interrupteurs sont conservés.
- **Moteur** : chaque règle porte son défaut (`Rule.defaultOn`) ; `BlockingRules` ne garde que les écarts, et `RulesStore` écrit en plus la clé `forced_on` (règles actives alors qu'elles sont coupées par défaut).
- **Édition dev** : `rules:default` rétablit les nouveaux défauts. Les parcours qui testent les onglets et la recherche demandent `home=on` (Accueil bloqué) ; le parcours `AUTO-ENG-HOME` joue les défauts tels quels. La ligne `rules` des sessions ajoute `on=` (règles actives alors qu'elles sont coupées par défaut).
- **Tests** : défauts, relecture d'anciens réglages, Accueil consultable et ouverture sur Messages avec les règles par défaut ; les tests du moteur qui portent sur les onglets partent d'un Accueil bloqué.

## 0.12

Le test automatique du build 31 (A23, 4 décembre 2026) a reproduit le raté d'ouverture signalé en usage réel ; celui du build 32 confirme la correction.

Le logo est aussi au sommet du `README.md` (`docs/logo.png`, copie aplatie de `LightLock_icon.png`).

- **Ouverture : barre d'onglets sans onglet sélectionné.** Instagram peut s'ouvrir sur le fil avec la barre d'onglets visible et aucun onglet sélectionné, pendant plus de 13 s ; aucun événement de sélection n'arrive. Le moteur attendait une sélection (8 s) puis abandonnait : Instagram restait sur l'Accueil (ENG-DEM-01). Pendant une ouverture, il clique maintenant Messages après 0,5 s dans cet état, puis toutes les 400 ms, cinq fois au plus, sans compter pour le disjoncteur. Le journal du moteur dit `bar=true` quand la barre est là sans onglet sélectionné.
- **Confirmé au build 32** : 23 vérifications sur 23. L'état « barre d'onglets sans onglet sélectionné » est revenu à l'ouverture depuis le bouton ; le moteur a cliqué Messages à l'aveugle (470 ms après avoir vu l'état) et Messages était sélectionné 724 ms après le début de l'ouverture.
- **Au build 31** : 22 vérifications sur 23 (ENG-DEM-01 seule échoue) ; la règle de l'Explorer ferme la vidéo longue dans ENG-REE-15, cette fois sur un clic avec source ; les parcours onglets, recherche et Accueil passent sans échec.

## 0.11

Mise à jour d'après le passage automatique à moteur actif du build 28 (A23, 4 décembre 2026 : 387 actions, 19 vérifications sur 23 réussies).

- **Moteur : règle de l'Explorer.** Le clic d'un appui sur la grille peut arriver sans source quand il est livré en retard (600 ms) ; la fenêtre de la vidéo longue s'ouvrait alors 10 ms après et n'était pas refermée (ENG-REE-15). Un clic sans identifiant compte désormais comme un appui sur la grille, tant que l'écran de recherche n'est pas ouvert et hors du clic du moteur sur le champ. L'hôte ignore les clics de champ de saisie. Test de rejeu tiré de ce passage (`run4-AUTO-ENG-SEARCH`).
- **Mesuré** : l'encart « Vous êtes à jour » est `end_of_feed_demarcator_container` (l'Accueil est actualisé comme prévu : 24 fois sur 90 balayages) ; l'ouverture, la reprise après un départ sur l'Accueil du téléphone ou depuis Messages et la réouverture par le service aboutissent toutes sur Messages. Le raté d'ouverture signalé dans l'usage réel n'est **pas reproduit** : voir Réglages > Journal du moteur après un raté. Détails : `docs/OBSERVATIONS.md`.
- **Tests automatiques** : les trois vérifications ratées venaient des scripts (la barre d'onglets est masquée tant que le champ de recherche a le focus : plus d'attente `tab=SEARCH` ni de clic sur un onglet pendant la saisie). ENG-REC-07 et ENG-DEM-04 sortent des parcours automatiques (non automatisables). L'action `kill` et la permission `KILL_BACKGROUND_PROCESSES` sont retirées : Android n'arrête pas Instagram, la reprise reste une reprise à chaud.

## 0.10

Icône et identité visuelle d'après le logo (`LightLock_icon.png`).

- **Icône de l'app** : le logo (cadenas blanc neige sur glace bleue) en icône adaptative, avec une silhouette unie pour les icônes à thème d'Android 13+. Une seule image de 31 Ko, pas de variantes par densité. Les deux éditions ont la même icône ; seul le nom change (« LightLock » / « LightLock Dev »).
- **Thème** : la palette du logo remplace le noir et blanc. Page bleu glace très pâle, blocs blanc neige, texte bleu nuit, commandes dans un bleu plus profond de la même teinte (contrastes conformes WCAG AA) ; thème sombre en bleu nuit avec la glace en accent. Coins plus arrondis partout.
- **Formes** : la glace est anguleuse et carrelée (le bandeau du titre : tuiles irrégulières aux teintes du logo, joints clairs, coins coupés, dessinées une fois, sans animation) ; la neige est douce et irrégulière (chaque groupe de règles est un bloc aux quatre coins arrondis inégaux, différents d'un groupe à l'autre).
- Fond de fenêtre aux couleurs du thème : plus d'éclair blanc à l'ouverture.

## 0.9

Tests automatiques avec le moteur actif, journal du moteur, Accueil actualisé au lieu de remonté.

- **Édition dev : tests du moteur en un clic.** Le bouton « Lancer les tests automatiques » joue maintenant en premier quatre parcours `AUTO-ENG-…` où le **moteur travaille pour de vrai** pendant que la session enregistre tout : ouverture d'Instagram (à froid depuis le bouton, à chaud après un départ sur l'Accueil, après arrêt du processus), onglets et Retour (Accueil, Reels, re-appui, balayages, appuis rapides, profil, interrupteur général, Retour depuis la racine des Messages), recherche (champ cliqué, Retour, Explorer) et Accueil consultable (défilement jusqu'au bout du fil, snapshots pour relever l'encart « Vous êtes à jour »). Les parcours d'observation d'avant (moteur en pause) suivent. Chaque test vérifie son résultat (`expect:` : onglet affiché, champ actif, vue absente, Instagram quitté) ; l'écran de fin donne le nombre de vérifications réussies et échouées, et la liste des échecs (« ENG-NAV-06 · expect tab=MESSAGES · got:HOME »).
- **Journal des décisions du moteur** : lignes `eng` dans les sessions (fenêtres vues et durée de silence, onglet lu à chaque sondage, mouvements demandés, issue de chaque clic, mesure de l'encart, règles en vigueur). Réglages > Journal du moteur garde les 600 dernières décisions en mémoire **hors de tout test**, sur l'usage réel d'Instagram, et les enregistre comme session `MOTEUR_…`. C'est de quoi diagnostiquer une ouverture qui ne va pas sur Messages.
- Nouvelles actions de script : `await`, `launch` (le service rouvre Instagram ; sinon la liste des applications récentes), `home`, `kill` (arrête le processus d'Instagram, permission `KILL_BACKGROUND_PROCESSES`, dev seulement), `expect:`, `rules:` (règles et interrupteur général, rendus à la fin du test), `loop:`/`end`.
- **Accueil consultable, limite** : passé l'encart « Vous êtes à jour », le moteur **actualise l'Accueil** (appui sur l'onglet Accueil, qui ramène le fil en haut, puis un second appui qui le recharge) au lieu de le remonter d'une page. L'identifiant de l'encart reste à confirmer par les snapshots du test.

## 0.8

Interface par groupes, Accueil autorisable avec une limite, ouverture plus fiable.

- **Interface** : l'accueil de l'app est réduit à l'essentiel. L'interrupteur général est à côté du titre ; les règles sont rangées en quatre groupes (Messages, Accueil, Reels, Recherche). Chaque groupe a un interrupteur à trois positions : *Aucun* (toutes les règles coupées), *Au choix* (chaque règle selon son interrupteur), *Tous* (toutes actives). Hors de *Au choix*, les interrupteurs du groupe sont grisés mais gardent leur position, qu'on retrouve en revenant sur *Au choix*.
- **Accueil consultable** : « Accueil bloqué » coupé, l'onglet Accueil n'est plus renvoyé vers Messages. Par défaut le fil s'arrête à l'encart « Vous êtes à jour » (interrupteur « Arrêt à « Vous êtes à jour » ») : passé l'encart, le fil est ramené en arrière. L'Accueil reste bloqué par défaut. **L'identifiant de l'encart est supposé, pas mesuré** : cas ACC-01 et ACC-02 et parcours P11 pour le relever ; l'édition dev signale « marqueur vu » quand elle le trouve. Un reel ouvert depuis l'Accueil consultable suit la règle « un seul reel ».
- **Ouverture** : un clic sur Messages qui n'a pas pris (barre d'onglets pas encore prête) est refait pendant 2,5 s, ce qui valait seulement pendant une ouverture reconnue. L'ouverture est reconnue après 5 s de silence au lieu de 15 s, et la mémoire d'une autre fenêtre est effacée dès qu'un onglet est sélectionné. L'édition dev dit pourquoi un clic sur Messages a échoué.
- Retour depuis la racine des Messages quitte toujours Instagram, Accueil consultable ou non.

## 0.7

Messages dès l'ouverture, interrupteur général, service visible en arrière-plan.

- **Ouverture sur Messages** : le premier événement d'Instagram après 15 s de silence (toute fenêtre) est une ouverture. L'onglet est alors lu toutes les 100 ms (8 s au plus) et Messages est cliqué tant qu'un autre onglet est affiché ; si la barre d'onglets manque, elle est guettée 2 s. Un appui sur Recherche ou Profil met fin à la recherche. Exception voulue à la règle « pas de minuteur ». Une reprise de moins de 15 s reste sur l'onglet affiché. L'édition dev signale l'issue dans un bref message (« ouverture détectée », « Messages après N ms », « Messages non atteint », « onglet choisi »).
- **Interrupteur général** en tête de l'accueil (les deux éditions) : coupé, les services n'écoutent plus rien.
- **Service actif en arrière-plan** : notification discrète (bouton « Désactiver »). L'arrêter depuis les applications actives arrête LightLock. Android 13+ demande une fois l'autorisation de notifier.
- **Retour depuis la Recherche** ramène sur Messages (le premier Retour ne ferme que le clavier). Cinquième type d'événement écouté, seulement sur l'onglet Recherche.
- **Spam sur Reels** : le rechargement de l'onglet après une redirection n'est plus pris pour une visionneuse.
- Deux interrupteurs de règle de plus : ouverture sur Messages, retour depuis la recherche.

## 0.6

- **Disjoncteur** : ne compte plus que ce que personne n'a demandé (un appui ou un balayage vers un onglet bloqué est exclu). Plus de 4 actions en 3 s : pause de 15 s.
- **Interrupteur par règle** sur l'accueil, pris en compte sans redémarrer le service.
- Contrôle au lancement plus rapide ; clic sur le champ de la Recherche plus robuste (5 tentatives).

## 0.5

- Le blocage des reels devient le centre de l'app : accueil commun aux deux éditions (état, règles), enregistreur derrière « Outils de test ».
- Recherche : le champ est cliqué à chaque arrivée sur l'onglet (remplace la grille Explorer).
- Message bref quand le disjoncteur se déclenche.

## 0.4

- Blocage activé par défaut dans les deux éditions (même moteur) ; n'activer qu'un seul service à la fois. Dans la dev, il est en pause pendant un enregistrement ou un test automatique.
- Interface allégée. Licence GPL-3.0-or-later.

## 0.3

- **Un seul reel** (d'après les parcours P04 et P05) : un reel reçu en message, ouvert depuis un profil ou un lien se regarde une fois ; le passage au suivant le ferme (Retour). Un reel ouvert depuis la grille de recherche est refermé aussitôt.
- Quatrième type d'événement : le défilement, regardé seulement sur les conteneurs de pages.

## 0.2

- L'édition normale bloque (premier moteur) : Accueil et Reels renvoient vers Messages (clic ou balayage), contrôle au lancement et à la reprise, Retour depuis la racine des Messages = quitter Instagram (D1), vidéo de l'Explorer refermée, disjoncteur.

## 0.1

- L'enregistreur de tests (v0) : service d'accessibilité limité à Instagram, sessions JSON Lines (`docs/FORMAT.md`), 107 cas, 10 parcours manuels, tests automatiques (4 parcours `AUTO-…`), réglages, export zip.
- Deux éditions : **dev** (`LightLock-dev.apk`, tout l'outillage) et **normale** (`LightLock.apk`, installable à côté).
- Début du moteur (`engine`, logique pure) testé sur des extraits d'enregistrements du A23.
