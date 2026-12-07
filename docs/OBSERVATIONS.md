# Observations sur le A23

Faits mesurés sur un Galaxy A23 (SM-A236B, Android 14, Instagram 457.0.0.55.73, délai de notification 0) : deux passages automatiques (build 15, 0 échec sur 144 actions), les parcours manuels P04 et P05 et le passage automatique à moteur actif du build 28 (4 décembre 2026 : 387 actions, 19 vérifications sur 23 réussies ; les 4 échecs viennent de défauts de scripts et du moteur, voir 0.11 dans `CHANGELOG.md`) celui du build 31 (22 vérifications sur 23 ; l'échec est l'ouverture, voir ci-dessous) et celui du build 32 (23 sur 23). Ce ne sont pas des décisions : le moteur s'en sert (`docs/DESIGN.md`). Le détail par cas est dans la colonne « Observé sur le A23 » de `docs/cases.csv`.

## Onglets et pages

- Les cinq onglets : `feed_tab`, `clips_tab`, `direct_tab`, `search_tab`, `profile_tab`. Un clic par identifiant (`ACTION_CLICK`) réussit sur tous (26 à 230 ms).
- Tous les écrans principaux vivent dans un même `swipeable_tab_view_pager` : un snapshot contient aussi les vues des autres onglets, hors écran. **L'onglet actif se lit au drapeau « sélectionné » de `*_tab`**, pas à la présence d'un identifiant.
- `search_row` est la ligne de recherche de la boîte de réception, pas de la Recherche. Le champ de la Recherche est `action_bar_search_edit_text` (`Button` cliquable).

## Événements

- Un changement d'onglet : `TYPE_VIEW_CLICKED` (si clic) puis 1 à 2 `TYPE_VIEW_SELECTED`, puis des dizaines de `TYPE_WINDOW_CONTENT_CHANGED`. Un appui réel ajoute le clic 10 à 200 ms **après** la sélection.
- **Glisser entre les onglets** ne produit qu'un `TYPE_VIEW_SELECTED`, précédé ~100 ms plus tôt d'un défilement de `swipeable_tab_view_pager`.
- **Retour depuis la racine des Messages ou depuis la Recherche ramène à l'Accueil** : `feed_tab` sélectionné, sans clic.
- `TYPE_WINDOW_STATE_CHANGED` : changements d'activité (`InstagramMainActivity`, `ModalActivity` pour une conversation, `LongformVideoActivity` pour une vidéo longue de l'Explorer), mais aussi à chaque navigation interne dans la fenêtre principale (retour d'un profil, fermeture d'une visionneuse) : ce n'est pas un signal de lancement à lui seul. À la reprise d'Instagram, deux de ces événements arrivent.
- Instagram n'émet rien pendant qu'il est en arrière-plan.
- Dans une conversation, le défilement de `message_list` émet des centaines de `TYPE_VIEW_CLICKED` qui ne sont pas des clics de l'utilisateur.
- Retard de livraison : médiane 60 à 560 ms, 95e centile ~1 s, maximum 1,6 s. Débit : 1 500 à 2 600 événements en 45 à 75 s de défilement, pic à 84 par seconde.

## Snapshots

- Coût 70 à 1 570 ms : petit dans une conversation (45 à 90 nœuds), lourd sur l'accueil, la boîte de réception et Reels (200 à 320 nœuds). Pris juste après l'ouverture d'un écran lourd, ils atteignent le plafond et perdent la barre d'onglets (plafond passé à 2,5 s).
- Ids utiles : Reels `clips_viewer_view_pager`, `clips_media_component`, `clips_video_container`, `clips_ufi_component`, `clips_author_username` ; conversation `message_list`, `header_title`, `row_thread_composer_edittext`, `message_content` ; message vocal `message_content_voice_bubble_container`.

## Recherche

- **Grille Explorer** (onglet au repos, barre visible) : `grid_card_layout_container`, `image_button`, `image_preview`, `layout_container`. Le champ est un `Button` (`cFvei`).
- **Clic sur le champ** : `TYPE_VIEW_FOCUSED` puis `TYPE_VIEW_TEXT_SELECTION_CHANGED` en 100 à 300 ms ; le champ devient un `EditText` (`clfFvei`), la grille disparaît, **la barre d'onglets n'est plus visible**.
- **Retour** : le premier ne ferme que le clavier (aucun événement) ; le second retire le focus du champ (`TYPE_VIEW_TEXT_SELECTION_CHANGED`, source non focalisée) et ramène la grille. Observé dans les trois sorties de recherche.
- **Saisie** par `setText` : seulement des `TYPE_VIEW_TEXT_SELECTION_CHANGED`. Résultats de comptes : `row_search_user_container`, `row_search_user_username`.
- **Pendant que le champ a le focus**, aucun `*_tab` n'est trouvé : l'onglet sélectionné se lit « aucun » et un script ne peut cliquer aucun onglet. La barre revient avec la grille (après Retour).
- **Re-taper l'onglet actif** : un `TYPE_VIEW_CLICKED` sans `TYPE_VIEW_SELECTED`. Sept clics rapides donnent six changements de sélection, aucun doublon.
- **Vidéo longue depuis l'Explorer** : `LongformVideoActivity` 500 ms après l'appui, presque sans identifiant ; Retour la ferme en 100 ms. Le clic de l'appui peut arriver **sans source** (livré 600 ms après, classe `FrameLayout`) et la fenêtre s'ouvre 10 à 60 ms après lui : un clic sans identifiant est donc un appui possible sur la grille (build 28, ENG-REE-15). Les clics sans source de classe `EditText` sont ceux du champ de recherche.
- **ENG-REE-15, build 31** : le clic arrivait cette fois avec la source `image_preview`, la fenêtre de la vidéo longue 755 ms après lui ; le moteur de la dev n'a vu le clic qu'à ce moment-là (il traite les événements après l'enregistreur, qui a pris du retard) puis a demandé Retour à la fenêtre, 200 ms plus tard.
- **Fenêtre de la vidéo longue** : tant qu'elle est ouverte, la fenêtre active n'est plus celle de la barre d'onglets (`tab=…` se lit « aucun »). Elle émet deux fois `TYPE_WINDOW_STATE_CHANGED` (à 600 ms d'écart).

## Ouverture et Accueil (moteur actif, build 28)

- **Ouverture depuis le bouton du test** : première fenêtre `InstagramMainActivity` ; l'Accueil est sélectionné, le moteur demande le clic sur Messages 33 ms après la fenêtre ; le clic réussit 290 ms plus tard à froid (52 ms à la reprise) et Messages est sélectionné 715 ms après le début de l'ouverture (183 ms à la reprise). **Reprise après un départ sur l'Accueil du téléphone** (silence de 8,8 s) : Accueil puis Messages, même chemin. Une reprise après un départ **depuis Messages** retombe directement sur Messages (aucun clic) ; elle est quand même reconnue comme ouverture (silence de 9 s).
- **Ouverture sans onglet sélectionné** (build 31, ENG-DEM-01, depuis le bouton du test) : première fenêtre `InstagramMainActivity`, le fil de l'Accueil s'affiche, la barre d'onglets est là (`feed_tab`… `profile_tab`, visibles) mais **aucun des cinq n'a le drapeau « sélectionné »**, et aucun `TYPE_VIEW_SELECTED` n'arrive, pendant plus de 13 s. Le moteur lisait « aucun onglet » à chaque sondage, 8 s, puis abandonnait : Instagram restait sur l'Accueil, comme dans le raté signalé en usage réel. Cause de cet état d'Instagram inconnue ; un clic sur un onglet le sélectionne normalement. L'état est revenu au build 32 (même ouverture depuis le bouton, avec une deuxième fenêtre principale 190 ms après la première) : le clic à l'aveugle de 0.12 a mis Messages en 724 ms.
- **Le service rouvre Instagram** par `startActivity` (action `launch`, via `intent`) : accepté sur Android 14, 190 à 330 ms.
- **`killBackgroundProcesses`** ne change rien pour l'app que le test vient de quitter : la reprise se fait comme une reprise à chaud. Le démarrage à froid n'est pas atteignable par un script.
- **Encart « Vous êtes à jour »** : `end_of_feed_demarcator_container` (identifiant seul ; `…_title` n'a pas été vu). Il entre par le bas de l'écran et sa position se lit par `isVisibleToUser`. **La page de l'Accueil reste dans l'arbre hors écran quand un autre onglet est sélectionné** : seule une vue visible compte.
- **Limite** : sur 90 balayages, l'encart est vu 75 fois, son bord haut entre 2 218 px (bas de l'écran) et 540 px ; l'Accueil est actualisé 24 fois (limite à 1 150 px ; un balayage le fait parfois passer d'un coup de 1 400 à 700), chaque actualisation étant deux clics sur l'onglet à 0,9 s d'écart, et l'encart disparaît ensuite.

## Visionneuse de reels (P04, P05)

- **Reel reçu en message** : la conversation est une `ModalActivity` ; la visionneuse est une `TransparentModalActivity` par-dessus (nouvel id de fenêtre à chaque ouverture). Signature de l'ouverture : `TYPE_WINDOW_STATE_CHANGED` de `TransparentModalActivity`, `TYPE_VIEW_FOCUSED` de `gesture_manager`, puis `TYPE_VIEW_SCROLLED` de `clips_viewer_view_pager` (`ViewPager`) avec `fromIndex = toIndex = 0` et **sans nombre d'éléments**. La fermeture est un `TYPE_WINDOW_STATE_CHANGED` de `ModalActivity`. Une publication vidéo partagée ouvre la même visionneuse.
- **Changement de reel** : `TYPE_VIEW_SCROLLED` du même pager **avec** `itemCount` (3 à 15) et `fromIndex` ≥ 1, quand le reel suivant est lié (retard 14 à 500 ms). Un balayage vers le bas depuis le premier reel, l'avance automatique et un reel immobile 60 s n'émettent rien.
- **Pager de l'onglet Reels** : même identifiant (ancêtre `swipeable_tab_view_pager`). Au retour de la fenêtre principale il émet un événement périmé alors qu'il est **hors écran** : l'indicateur « visible » de la source est absent. Les vrais pagers de visionneuse sont visibles.
- **Depuis un profil** : une vignette (`preview_clip_thumbnail`) ouvre la visionneuse **dans la fenêtre principale**, sans `TYPE_WINDOW_STATE_CHANGED`, avec la même signature, 0,7 s après le clic. **Depuis l'Explorer**, une cellule (`image_preview`) peut aussi ouvrir un reel ainsi (0,3 s), sans `LongformVideoActivity`.
- **Sans effet sur la page** : commentaires, réaction, enregistrement, partage, bouton de son, toucher l'auteur (ouvre le profil, Retour ramène au même reel). Les reels suggérés intégrés (REE-11) sont dans le même pager et on peut y défiler.
- **Story** : `TransparentModalActivity` aussi, mais racine `reel_viewer_root`, jamais `gesture_manager` ni `clips_viewer_view_pager` : une story ne passe pas par la règle des reels.
- **Aucune visionneuse ouverte** par Enregistrés, Votre activité, la page d'un audio, le menu du profil, Créer. Le bouton Message d'un profil ouvre un fil (`ModalActivity`).
- **Artefact de l'enregistreur** : 2 à 8 s après presque chaque Volume bas, la fenêtre de la visionneuse est ré-annoncée sans changer d'identifiant. Ce n'est ni une ouverture ni une fermeture ; l'édition normale ne devrait pas le produire (à confirmer).

## YouTube (21.49.124, test automatique du build 46)

- **Barre du bas** : `pivot_bar` (`HorizontalScrollView`, y 2 231 à 2 366) contient un `LinearLayout` sans id, qui contient **quatre boutons sans id** de 270 px. Dans l'ordre : 0 est sélectionné à l'Accueil, 1 ouvre le lecteur des Shorts, 2 est le « + » (ouvre `CreationModesActivity`), 3 n'est pas identifié. La barre reste à l'écran dans le lecteur, et le bouton sélectionné y reste le premier. Un appui par geste sur le « + » donne un `TYPE_VIEW_CLICKED` dont la source est le bouton (`pivot_bar` à deux niveaux au-dessus).
- **Lecteur des Shorts** : `reel_player_page_container` (`FrameLayout`, sous la barre), dans `reel_recycler` (`RecyclerView`), dans `browse_fragment_layout_coordinator_layout` ; avec `reel_time_bar` (`SeekBar`) et `nerd_stats_container`. Ses boutons (réactions, commentaires…) n'ont pas d'id. `reel_watch_player`, `reel_watch_fragment_root` et `shorts_video_pager` n'ont pas été vus.
- **Défilement** : `TYPE_VIEW_SCROLLED` de `reel_recycler`, **sans index** (`fromIndex`, `toIndex` et `itemCount` à -1), avec `scrollDeltaY` (250 et 268 pour un balayage de 34 % de la hauteur) ; un premier événement sans delta à l'ouverture. « Un seul short » : le défilement vertical déclenche le Retour 100 ms plus tard, qui ramène à l'Accueil (`youtube_logo`, `results`) ; le second défilement du même geste est ignoré, le lecteur n'étant plus là.
- **Accueil** : `youtube_logo`, `tabs_bar` (boutons `tabs_bar_text_tab_view`), `results` (`RecyclerView`, dans `view_pager`, dans `loading_layout`), `pivot_bar`. Pas de `reel_recycler` dans l'Accueil vu (haut du fil).
- **Fenêtres** : `…watchwhile.MainActivity` et, pour le « + », `…creationmodes.main.CreationModesActivity` (ids `cm_accessibility_layer_container`, `creation_modes_switcher_item`, `creation_mode_button`, `media_grid_*`) : ni barre `pivot_bar` ni lecteur. À chaque chargement, YouTube envoie une dizaine de `TYPE_WINDOW_STATE_CHANGED` dont la classe est celle d'une vue (volets, `ctc` 16 et 32).
- **Retards** : pendant le chargement de l'Accueil, les événements arrivent avec 0,2 à 1,1 s de retard (`lag`), et les appels de l'exécuteur du test (`rootInActiveWindow`, recherches par id) bloquent d'autant.
- **Anomalies du premier passage** (corrigées, rejeu du build 48 ci-dessous) : YouTube était resté sur l'écran de création au départ, ce qui a faussé `ENG-YT-02` et `AUTO-YT-SCAN` ; l'action `bar:<n>` tapait le milieu de la barre (le `LinearLayout`) et non le bouton, d'où `bar:0` = « + ». Dans `ENG-YT-03`, l'appui par geste sur le bouton 1 n'a produit **aucun `TYPE_VIEW_CLICKED`** (le seul clic reçu sur la barre, sur le bouton 0, est antérieur d'environ 200 ms au début de l'action et de cause inconnue). **Au rejeu** (YouTube resté à l'Accueil au départ, boutons visés par leur centre), l'appui sur le bouton 1 émet bien un `TYPE_VIEW_SELECTED` (environ 0,3 s après l'appui) puis un `TYPE_VIEW_CLICKED` (environ 0,45 s) dont la source est le bouton ; l'indicateur de sélection passe au bouton 1. Un appui sur Accueil depuis le lecteur émet de même sélection puis clic, et le fil de l'Accueil (`results`) se recharge.
- **Fil de l'Accueil** (rejeu `SCAN-YT-HOME` et `SCAN-YT-FEED`) : ses éléments n'ont aucun id (vues anonymes de type `ViewGroup`/`Button`/`View`), hors les aperçus en ligne ; un `RecyclerView` anonyme imbriqué (profondeur 1, dix enfants d'environ 979 px) pourrait être une étagère ou un carrousel, sans qu'on sache lequel. Aucun id de post de la communauté ni d'étagère de Shorts n'est visible.

## Suggestions du fil de l'Accueil (hors ligne, 7 décembre 2026)

Relevé fait sans le téléphone, dans les 371 snapshots du fil enregistrés (builds 15 à 40, Instagram 457.0.0.55.73, A23), liste `list` du fil seule (hauteur au moins 1 500 px, x = 0 : les pages de profil portent aussi `row_feed_profile_header`). **Rien de ceci n'a été rejoué avec le moteur actif** : c'est ce que `ENG-ACC-03`, `ENG-ACC-04` et `AUTO-HOME-SUGG` doivent confirmer.

- **Après l'encart** « Vous êtes à jour » : un en-tête de section (`icon_wrapper`), puis des publications dont l'en-tête porte `inline_follow_button` (63 snapshots), puis un bandeau de Reels du fil : `clips_items_view` (conteneur), `clips_header_title`, `clips_dismiss_button`, `preview_container`, `three_dot_menu`.
- **Publicités** : `larger_cta_top_buffer`, `larger_cta_bottom_buffer`, `cta_container` (19 snapshots, avant l'encart) ; `label_top_sponsored` aussi. Elles ne servent pas de signal, mais `inline_follow_button` a été vu **avant** l'encart dans 3 snapshots, sur une publicité : le « Suivre » seul ne prouve donc pas une suggestion.
- **Fil sans encart dans l'arbre** : 40 snapshots montrent `inline_follow_button` sans que l'encart soit dans l'arbre (l'encart n'y est que tant qu'il est à l'écran) : un fil rouvert ou parcouru d'un coup au-delà de l'encart n'a plus rien d'autre à montrer.
- **Pas de texte lu** : tous ces signaux sont des ids de vues.
- **Non établi** : si une publication en collaboration d'un compte suivi porte un « Suivre » ; combien de temps une suggestion reste à l'écran avant le retour en haut ; si Instagram garde la position du fil à la reprise.

## Non vu

Ce qui met Instagram dans l'état « aucun onglet sélectionné » ; ce que l'utilisateur voit pendant l'actualisation de l'Accueil ; démarrage à froid ; défilement dans une visionneuse ouverte depuis un profil ; reels ouverts par un lien ou une notification (P07) ; Enregistrés, Archive, Votre activité (REE-16, REE-17, REE-21) ; appuis réels sur les onglets (P02) ; YouTube : l'appui sur l'onglet Shorts avec le moteur actif, un short ouvert depuis l'étagère de l'Accueil, un lien ou un ami, le quatrième bouton de la barre.
