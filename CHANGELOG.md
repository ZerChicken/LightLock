# Changelog

`MAJEUR.MINEUR` (0.x jusqu'à 0.23, puis 1.x), dans `versionName` (`app/build.gradle.kts`) ; chaque build de la CI a en plus son numéro (`versionCode`).

## 1.3

Écran de divulgation en cartes, tutoriel d'activation et menus plus clairs.

- **Divulgation** (édition normale) : une seule grande carte au milieu de l'écran, titre sur la glace et texte sur la neige, une information à la fois (présentation, ce qu'il observe, ce qu'il fait, ce qu'il ne fait jamais, vous gardez la main), chacune avec son icône (logo, œil, retour, cercle barré, interrupteur) et des points pour la page. « Suivant » passe à la suivante ; sur la dernière, « J'accepte » prend sa place et « Refuser et quitter » apparaît dans l'espace qui lui était réservé depuis le début. Retour revient à la page précédente. Textes raccourcis, mêmes informations (ce qui est observé, ce qui est fait, aucune donnée lue ni envoyée, contrôle de l'utilisateur).
- **Tutoriel** : après « J'accepte », trois étapes (ouvrir les réglages d'Accessibilité, choisir LightLock et l'activer, revenir) et un bouton qui ouvre les réglages ; il disparaît dès que le service est actif, ou avec « Plus tard ». L'acceptation n'ouvre plus les réglages toute seule.
- **Menus des applis** : toute la ligne d'Instagram ou de YouTube ouvre et ferme le menu (sauf l'interrupteur), avec « Voir plus » / « Voir moins » suivi d'une flèche vers le bas ou vers le haut ; replié, trois petits points indiquent qu'il y a une sous-section.

## 1.2

Plus aucune notification.

- La notification permanente de la 1.1 (« LightLock est actif », bouton « Désactiver ») est retirée, avec son canal, ses textes, son icône et le récepteur du bouton. L'interrupteur général reste dans l'écran de l'appli.
- Retirés aussi : la permission `POST_NOTIFICATIONS` et la demande d'autorisation qui s'affichait au lancement (et `ConsentGate`, qui ne servait qu'à la retenir derrière l'écran de divulgation). LightLock ne demande donc plus aucune autorisation système en dehors du service d'accessibilité.
- La page de confidentialité (EN et FR) ne cite plus les notifications.

## 1.1

Plus de bouton « Arrêter » qui arrête toute l'appli.

- **Cause** : le service d'accessibilité passait au premier plan pour figurer dans les applis actives. Le bouton « Arrêter » de cette liste (Android 13 et plus) retire toute l'appli de la mémoire, et Android coupe alors le service d'accessibilité dans les réglages ; aucune appli ne peut l'intercepter. Il fallait ensuite le réactiver à la main.
- **Correction** : la notification reste (permanente, avec « Désactiver »), mais ce n'est plus un service au premier plan. LightLock ne figure plus dans les applis actives, donc plus de bouton « Arrêter ». « Désactiver » coupe l'interrupteur général et laisse le service activé.
- **Retirés** : permissions `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` et `RECEIVE_BOOT_COMPLETED`, et `BootReceiver` (il ne servait qu'à redemander le premier plan). Aussi plus de déclaration de service au premier plan à faire pour Google Play. La page de confidentialité suit.

## 1.0

Première version publique, préparée pour Google Play. Numérotation : 1.0, 1.1, 1.2… (pas de 2.0 sans l'accord du propriétaire) ; chaque version a sa release GitHub `v1.x`, remplacée à chaque push tant que le numéro ne change pas (fini les `build-N`).

- **Identifiants** : l'édition normale devient `zerchicken.lightlock` (celui du Play Store, définitif une fois publiée), la dev devient `zerchicken.lightlock.dev`. Le paquet du code ne change pas. Conséquence : la dev installée jusqu'en 0.22 (`io.github.zerchicken.lightlock`) est une autre appli, à retirer après avoir exporté ses sessions ; la nouvelle dev demande de redonner l'autorisation d'accessibilité. `scripts/install-android.sh` suit.
- **Langues** : anglais par défaut (`res/values`), français dans `res/values-fr` pour l'édition normale et les écrans partagés (règles, groupes, notification, divulgation, description du service). L'outillage de la dev reste en français. Seules ces deux langues sont embarquées (`localeFilters`).
- **Page de confidentialité** : `site/` (anglais et `fr/`) : politique de confidentialité pour Google Play, avec en tête une phrase en grand disant que l'appli ne collecte aucune donnée personnelle (version courante, puis déclaration juridique). Publiée par `.github/workflows/pages.yml` ; à activer une fois par le propriétaire (Settings > Pages > Source : GitHub Actions). La CI de build ignore `site/`.
- **README et guide d'installation** en anglais, plus courts.
- **Publication Google Play** : signature de publication par secrets (`app/build.gradle.kts`, jamais de repli sur la clé de debug), build `release` réduit par R8, `LightLock.aab` et `LightLock-minified-test.apk` en artefact `lightlock-play`, `scripts/make-upload-key.ps1` pour créer la clé d'envoi.

## 0.22

Écran de divulgation et de consentement (normale seulement), pour Google Play.

- **`DisclosureScreen`** : au premier lancement, avant tout renvoi vers les réglages d'Accessibilité, un écran dit ce que LightLock observe (Instagram et YouTube, la structure de l'écran), ce qu'il fait (retour, changement d'onglet, actualisation), ce qu'il ne fait jamais (lire un texte, saisir, envoyer, accéder à internet, collecter ou partager une donnée), comment tout couper, puis les trois étapes à suivre. « J'accepte » ouvre les réglages d'Accessibilité ; « Refuser et quitter » ferme l'appli. Rien d'autre n'est accessible tant qu'il n'est pas accepté.
- `DisclosureStore` garde un seul indicateur versionné (`accepted_v1`) : à relever si LightLock fait un jour autre chose avec le service.
- `ConsentGate` : l'activité n'affiche pas la demande de notifications par-dessus l'écran de divulgation.
- Description du service (réglages Android) mise à jour : elle nomme YouTube et les actions.
- L'édition dev n'a pas cet écran.

## 0.21

Garde-fous contre les boucles d'actualisation de l'Accueil.

- **Signal rémanent** : si le signal qui a causé une actualisation (suggestion, bandeau de Reels, pub) est encore là entre 2 et 3 s après elle, ce n'est pas l'utilisateur : il est ignoré pendant 15 s. Il redevient actif dès qu'il a disparu d'un regard puis réapparaît (l'utilisateur a défilé), ou après les 15 s. Un signal d'un autre type n'est jamais rémanent.
- **Attente qui double** : une actualisation qui suit la précédente à moins de 10 s double l'attente avant la suivante (2 s, 4, 8, 16… jusqu'à 60 s) ; un écart d'au moins 10 s la ramène à 2 s. Vaut pour l'encart, le filet d'index, les suggestions et les pubs.
- **Journal** (édition dev, sessions de test seulement) : lignes `breaker` (`linger`, `linger-ignored`, `linger-cleared`, `backoff`, `backoff-reset`). Rien dans l'édition normale, aucune notification.
- **ENG-ACC-03** ne vérifie plus l'absence de « Suivre » à la fin : l'attente peut avoir doublé ; le journal dit ce qui s'est passé.
- **Tests** : 7 nouveaux pour le moteur ; les tests de cadence espacent leurs actualisations de 12 s.

## 0.20

Le fil de l'Accueil d'Instagram revient en haut devant les suggestions.

- **Le problème** : après « Vous êtes à jour », Instagram continue avec des publications suggérées, des publicités, puis un bandeau de Reels du fil. C'est ce qui redonne envie de défiler, et le fil finit par ne montrer que des reels. La limite de 0.8 ne voit que l'encart, qui sort de l'arbre dès qu'il quitte l'écran, et un fil rouvert déjà sous l'encart ne l'a jamais montré.
- **Nouvelle règle « Retour en haut devant les suggestions »** (groupe Accueil, **coupée par défaut** tant que le test du A23 ne l'a pas confirmée) : à chaque regard sur l'Accueil (après un défilement, au plus toutes les 300 ms, comme pour l'encart), l'hôte cherche par id de vue `clips_items_view`, `clips_header_title` (bandeau de Reels) et `inline_follow_button` (« Suivre » dans l'en-tête d'une publication suggérée), et ne garde que les vues visibles. Vu : même actualisation que la limite (deux appuis sur l'onglet Accueil), délai de 2 s, pas comptée pour le disjoncteur. Indépendante de la limite : l'une, l'autre ou les deux.
- **Moteur** : `FeedSuggestion` (`REELS_SHELF`, `SUGGESTED_POST`), `Engine.looksForSuggestions`, `onFeedScrolled(…, suggestion)`, `Rule.HOME_SUGGESTIONS`, `BlockingRules.homeGuardsSuggestions`. Côté hôte, `lookAtFeed()` lit la racine une seule fois pour l'encart et les suggestions. La ligne `feed` du journal porte `sugg=`.
- **Mesuré hors ligne seulement** (371 snapshots du fil, builds 15 à 40, Instagram 457.0.0.55.73) : voir `docs/OBSERVATIONS.md`. `inline_follow_button` a été vu avant l'encart dans 3 snapshots (une publicité) : risque de faux positif, d'où la règle coupée par défaut.
- **Contrainte 4 de `CLAUDE.md` étendue** : le regard sur l'Accueil cherche aussi les trois ids des suggestions (recherches ciblées par id, dans le même snapshot de racine, à la même cadence). Pas de nouveau minuteur, pas de parcours d'arbre, pas de texte lu.
- **Règle « Retour en haut devant les pubs »** (coupée par défaut) : même actualisation dès qu'une publicité est visible (`cta_container`, `larger_cta_top_buffer`). Indépendante de la règle des suggestions, dont le « Suivre » peut aussi se trouver sur une pub (3 cas avant l'encart dans le test du 7 décembre). Test du A23 (build 0.20) : ACC-03 et ACC-04 passent, le fil rouvert à l'index 84 est actualisé au premier défilement ; le bandeau de Reels n'a pas été vu.
- **Limite connue** : un Accueil rouvert déjà sur une suggestion n'est vu qu'au premier défilement.
- **Test automatique** (dev) : `ENG-ACC-03` (défiler jusqu'aux suggestions, le fil revient en haut) et `ENG-ACC-04` (fil laissé sous l'encart, Instagram quitté puis rouvert) dans `AUTO-ENG-HOME` ; nouveau parcours d'observation `AUTO-HOME-SUGG` (moteur en pause, 60 défilements avec un snapshot chacun) ; cas `ACC-03` et `ACC-04` (111 cas).
- **Tests** : 15 nouveaux pour le moteur (désactivée par défaut, publication suggérée, bandeau de Reels, rien en vue, onglet inconnu, Accueil bloqué, limite coupée, cadence de 300 ms et délai de 2 s, rejeu d'une session du A23, encart et suggestion ensemble, disjoncteur, reel ouvert après l'actualisation), 2 pour les règles.

## 0.19

Les Shorts de YouTube sont bloqués, et l'écran d'accueil a un menu par appli.

- **Shorts** : même principe qu'Instagram, avec un retour à l'Accueil de YouTube. L'onglet Shorts est refermé dès qu'il s'affiche (règle « Onglet Shorts bloqué ») ; un short ouvert autrement (étagère de l'Accueil, lien, message d'un ami) se regarde une fois, passer au suivant le referme (règle « Un seul short »). Dans les deux cas c'est un seul Retour, précédé d'une vérification que le lecteur est toujours là (un Retour depuis l'Accueil ferait quitter YouTube), répété une fois s'il n'a pas pris, sous le même disjoncteur que le moteur d'Instagram.
- **Moteur** : `ShortsEngine` (logique pure, temps explicite, 24 tests) et `ShortsHost` (l'hôte Android). Rien de lu à l'écran : le lecteur est reconnu par des identifiants de vues, l'onglet par le fait qu'un appui sur la barre du bas précède l'apparition du lecteur.
- **Mesuré sur le A23** (YouTube 21.49, premier passage du test automatique, build 46) : la barre du bas est `pivot_bar` (quatre boutons sans id dans un `LinearLayout`), le lecteur `reel_player_page_container`, et le défilement vient de `reel_recycler`, sans index, avec `scrollDeltaY`. « Un seul short » a marché : un balayage referme le lecteur par un Retour et ramène à l'Accueil. Les autres identifiants du lecteur (`reel_watch_player`, `reel_watch_fragment_root`, `shorts_video_pager`) viennent d'autres bloqueurs libres et n'ont pas été vus. Mesures dans `docs/OBSERVATIONS.md`.
- **Confirmé au rejeu (build 48)** : l'onglet Shorts refermé (Retour environ 0,9 s après l'appui, car le clic arrive avec 0,3 à 0,5 s de retard), un seul short, règles coupées sans effet. **Pas encore confirmé** : les entrées par l'étagère de l'Accueil, un lien ou un ami. La dev note ce qu'elle voit (lignes `yclk`, `ywin`, `yprobe`, `yscroll`, `ymove`).
- **Quatrième exception à « pas de polling »** (voir `CLAUDE.md`) : après un clic ou un changement de fenêtre dans YouTube, le lecteur Shorts est cherché toutes les 250 ms pendant 2,5 s au plus, jusqu'à ce qu'il soit vu ; ensuite, seulement aux défilements qui ressemblent au pager des Shorts. Hors d'un lecteur ouvert, les défilements de YouTube ne coûtent rien.
- **Écoute** : les services écoutent `com.instagram.android` et `com.google.android.youtube`. Chaque appli a son interrupteur ; une appli coupée est retirée de la liste des paquets écoutés au moment même, et sans aucune appli le service n'écoute plus rien. Toujours les cinq mêmes types d'événements, aucune permission nouvelle.
- **Interface** : un menu par appli (Instagram, YouTube), fermé au départ, avec « Voir plus » / « Voir moins ». Le menu ouvert contient les groupes de l'appli. Dans la dev, le bouton du test automatique de l'appli est tout en haut du menu (il n'est plus dans Outils de test > Parcours). Ajouter une appli, c'est ajouter une entrée à `App`, ses groupes et ses règles, son hôte et sa section.
- **Test automatique YouTube** (dev) : `AUTO-YT-ENG-SHORTS` (moteur actif : onglet Shorts refermé, un seul short) et `AUTO-YT-SCAN` (moteur en pause : snapshots de l'Accueil et de l'onglet Shorts, pour mesurer les identifiants). Nouvelle action `bar:<n>` (le n-ième bouton de la barre du bas, sous le `LinearLayout` de `pivot_bar` ; sans la barre trouvée, un appui là où il serait dans une barre de quatre). Chaque scénario part de l'Accueil (`toMain`, puis `bar:0`) et vérifie ce qu'il voit (`expect`) ; un quatrième scénario laisse les deux règles coupées et vérifie que rien n'est refermé. `AUTO-YT-SCAN` a un troisième scénario (`SCAN-YT-FEED`) qui fait défiler l'Accueil sur vingt balayages avec un snapshot à chacun, pour y repérer les étagères de Shorts et les posts de la communauté. La version de YouTube est dans l'en-tête des sessions (`ytName`, `ytCode`).
- **Tests** : 24 pour le moteur des Shorts, 2 pour les règles et les applis, 2 pour les scripts.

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
