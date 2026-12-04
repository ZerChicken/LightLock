# Observations sur le A23

Relevées dans les 4 sessions du premier passage automatique (SM-A236B, Android 14, Instagram 457.0.0.55.73, délai de notification 0). Ce sont des faits mesurés, pas des décisions : le moteur s'en servira.

## Onglets et pages

- Les cinq onglets sont `feed_tab`, `clips_tab`, `direct_tab`, `search_tab`, `profile_tab`. Un clic par identifiant (`ACTION_CLICK`) fonctionne sur tous (26 à 230 ms, une fois 717 ms).
- Tous les écrans principaux vivent dans un même `swipeable_tab_view_pager` : un snapshot contient aussi les vues des autres onglets, hors écran. **L'onglet actif se lit au drapeau « sélectionné » de `*_tab`, pas à la présence d'un identifiant.** Les bornes décalées d'un multiple de 1080 px (largeur de l'écran) disent de quelle page il s'agit.
- `search_row` n'est pas dans la Recherche : c'est la ligne de recherche de la boîte de réception (page Messages). Le champ de la Recherche est `action_bar_search_edit_text` (classe `Button`, cliquable).

## Événements

- Un changement d'onglet produit `TYPE_VIEW_CLICKED` (si clic) puis 1 à 2 `TYPE_VIEW_SELECTED`, puis des dizaines de `TYPE_WINDOW_CONTENT_CHANGED` (jusqu'à 60).
- **Glisser horizontalement dans le pager change d'onglet** (NAV-04 : Messages vers Reels ; NAV-05 : Messages vers Recherche) et ne produit qu'un `TYPE_VIEW_SELECTED` sans clic : le moteur doit réagir à la sélection, pas seulement aux clics.
- **Retour depuis la racine des Messages ramène à l'Accueil dans Instagram** (NAV-03, confirmé : `feed_tab` sélectionné, aucun `TYPE_WINDOW_STATE_CHANGED`). Il en est de même du Retour depuis la Recherche (REC-02, REC-05).
- `TYPE_WINDOW_STATE_CHANGED` n'apparaît que pour les changements d'activité : `InstagramMainActivity` (pager), `com.instagram.modal.ModalActivity` (une conversation), `LongformVideoActivity` (visionneuse ouverte depuis l'Explorer, REE-15).
- Dans une conversation, le défilement de `message_list` émet des centaines de `TYPE_VIEW_CLICKED` (25 à 40 par glissement) qui ne sont pas des clics de l'utilisateur : ne jamais les compter comme tels.
- Retard de livraison (`lag`) : médiane 60 à 560 ms, 95e centile environ 1 s, maximum 1,6 s. Le moteur ne doit pas supposer une réaction instantanée.
- Débit : 1 500 à 2 600 événements en 45 à 75 s pendant les défilements (mode brut).

## Snapshots

- Coût 70 à 1 570 ms : petit dans une conversation (45 à 90 nœuds), lourd sur l'accueil, la boîte de réception, Reels (200 à 320 nœuds, une fois tronqué).
- Identifiants utiles pour le moteur : Reels `clips_viewer_view_pager`, `clips_media_component`, `clips_video_container`, `clips_ufi_component`, `clips_author_username` ; conversation `message_list`, `header_title`, `row_thread_composer_edittext`, `message_content` ; piste pour un média partagé dans une conversation : `message_content_portrait_xma_container` (à confirmer avec un vrai reel reçu).

## Recherche (second passage, build 15 : 0 échec sur 144 actions)

- **Grille Explorer** (onglet Recherche au repos, barre d'onglets visible) : `grid_card_layout_container`, `image_button`, `image_preview`, `layout_container`. Le champ est alors un `Button` (`cFvei`, bornes 34,70,832,170).
- **Clic sur le champ** : `TYPE_VIEW_FOCUSED` puis `TYPE_VIEW_TEXT_SELECTION_CHANGED` en 100 à 300 ms ; le champ devient un `EditText` (`clfFvei`), la grille disparaît, **la barre d'onglets n'est plus visible** (NAV-09 confirmé : plus aucun `*_tab` visible ni sélectionné). Écran de recherche récente : `search_section_container`, `row_search_keyword_title`, `dismiss_button`, `see_all_action_view`, `action_bar_button_back`.
- **Saisie** : `setText` ne produit que des `TYPE_VIEW_TEXT_SELECTION_CHANGED` ; le `TYPE_VIEW_TEXT_CHANGED` n'arrive qu'au défilement suivant. Résultats de comptes : `row_search_user_container`, `row_search_user_username`, `row_search_user_fullname`.
- **Retour (REC-02, REC-05)** : le premier Retour ne fait que fermer le clavier (l'écran de recherche reste, barre d'onglets cachée, pas de grille) ; le second quitte la recherche et ramène la grille. `toMain` a besoin de 1 ou 2 Retours selon l'état (`back1`, `back2`).
- **Re-taper l'onglet actif** (REC-07, NAV-08, ROB-05) : un `TYPE_VIEW_CLICKED` sans `TYPE_VIEW_SELECTED`. Sept clics rapides (300 à 500 ms) donnent six changements de sélection (2 `TYPE_VIEW_SELECTED` chacun), aucun doublon.
- **Visionneuse depuis l'Explorer** (REE-15) : `LongformVideoActivity` apparaît 500 ms après l'appui ; elle n'expose presque aucun identifiant (`layout_container_parent` seul, 75 nœuds), donc la détection passe par le nom d'activité dans `TYPE_WINDOW_STATE_CHANGED`. Retour : `InstagramMainActivity` revient en 100 ms.
- **Conversations** : message vocal `message_content_voice_bubble_container`, `voice_message_container`, `message_content_voice_playback_timer` ; la piste `message_content_portrait_xma_container` est un `FrameLayout` sans enfant (bornes 775,1561,1014,1991), à confirmer.
- **Snapshots tronqués** : les captures faites juste après l'ouverture de la boîte de réception, de Reels ou après des clics rapides atteignent le plafond de 1,5 s (1 540 à 1 580 ms) et perdent la barre d'onglets ; les suivantes coûtent 100 à 600 ms. Plafond passé à 2,5 s et attentes allongées avant ces trois snapshots.

## Visionneuse de reels (parcours manuels P04 et P05, 4 décembre 2026)

Mesuré à la main sur le A23 (build 15, Instagram 457.0.0.55.73). P04 : 17 cas en 340 s ; P05 : 14 cas en 190 s. Aucun snapshot (le Volume haut n'a pas servi).

- **Reel reçu en message (REE-01, REE-13, MSG-08)** : la conversation est une `ModalActivity` ; la visionneuse est une `TransparentModalActivity` par-dessus (nouvel identifiant de fenêtre à chaque ouverture, ex. 1014, 1034, 1038). Signature de l'ouverture : `TYPE_WINDOW_STATE_CHANGED` de `TransparentModalActivity`, puis `TYPE_VIEW_FOCUSED` de `gesture_manager`, puis `TYPE_VIEW_SCROLLED` de `clips_viewer_view_pager` (un `androidx.viewpager.widget.ViewPager`) avec `fromIndex = toIndex = 0` et **sans nombre d'éléments**. La fermeture (retour à la conversation) est un `TYPE_WINDOW_STATE_CHANGED` de `ModalActivity` avec une source `FrameLayout`. Une vidéo partagée comme publication (MSG-08) ouvre la même visionneuse.
- **Changement de reel (REE-03, REE-05, REE-07, REE-11)** : un `TYPE_VIEW_SCROLLED` du même pager, cette fois **avec** `itemCount` (3 à 15) et `fromIndex` à 1 ou plus. Il arrive au moment où le reel suivant est lié (`clips_author_username`, `like_count` changent dans la même demi-seconde) ; retard de livraison 14 à 500 ms. Un balayage vers le bas depuis le premier reel (REE-04) n'émet rien. Un reel laissé immobile pendant 60 s n'émet rien non plus (REE-07 : le seul événement du cas est un vrai changement de page).
- **Avance automatique (REE-06)** : aucun événement de page pendant les 17 s du cas ; l'option n'a pas joué ou n'existe pas sur ce compte.
- **Pager de l'onglet Reels** : c'est le même identifiant (`clips_viewer_view_pager`, ancêtre `swipeable_tab_view_pager`). Quand la fenêtre principale revient, il émet un événement périmé (`fromIndex` 1 ou 2, `itemCount` 6) alors qu'il est **hors écran** : l'indicateur « visible » (`v`) de la source est absent et ses bornes sont négatives. Les vrais pagers de visionneuse sont visibles.
- **Dans la visionneuse, sans effet sur la page** : commentaires (une feuille, fenêtres `View` 1020 à 1022, `sticky_header_list`), réaction et enregistrement (`save_button`), partage (`direct_share_sheet_grid_view_pog`, `direct_private_share_message_box`, envoi par `direct_send_button_multi_select`), bouton de son (`clips_mute_button`), toucher l'auteur (ouvre le profil dans une `ModalActivity`, Retour ramène sur le même reel), reels suggérés intégrés (REE-11 : le pager en contient 7 et on peut y défiler).
- **Reel depuis un profil (REE-14)** : toucher une vignette (`preview_clip_thumbnail`, cliquable) ouvre la visionneuse **dans la fenêtre principale**, sans `TYPE_WINDOW_STATE_CHANGED` : `TYPE_VIEW_FOCUSED` de `gesture_manager`, puis `TYPE_VIEW_SCROLLED` du pager avec `fromIndex = 0` et sans nombre d'éléments, 0,7 s après le clic. La signature de l'ouverture est la même que depuis un message.
- **Reel depuis l'Explorer (relevé pendant MSG-10)** : toucher une cellule (`image_preview`) ouvre aussi, cette fois, un reel dans la fenêtre principale avec la même signature, 0,3 s après le clic, et **sans** `LongformVideoActivity` (celle-ci n'apparaissait que pour une vidéo longue dans les passages automatiques).
- **Story (PRO-04, REE-18)** : `TransparentModalActivity` aussi, mais l'identifiant de la racine est `reel_viewer_root`, jamais `gesture_manager` ni `clips_viewer_view_pager` : une story ne passe donc pas par la règle des reels, et le nom de l'activité seul ne permet pas de la distinguer d'une visionneuse de reel.
- **Autres chemins** : Enregistrés (`collections_list`, `saved_search_results`), Votre activité, la page d'un audio (`recycler_view`), le menu du profil, Créer (`cam_dest_story`) : aucun n'a ouvert de visionneuse pendant ces parcours ; le bouton Message d'un profil (PRO-08) ouvre un fil (`ModalActivity`).
- **Retour depuis la conversation puis Accueil (MSG-08)** : un appui sur l'onglet Accueil donne les deux `TYPE_VIEW_SELECTED` puis le `TYPE_VIEW_CLICKED` 150 ms plus tard, comme dans les passages automatiques.
- **Artefact de l'enregistreur** : 2 à 8 s après presque chaque pression du Volume bas, la fenêtre de la visionneuse est ré-annoncée (`View`, `ModalActivity` avec source vide, `TransparentModalActivity` deux fois, `TYPE_VIEW_FOCUSED` de `gesture_manager`) sans changer d'identifiant de fenêtre. Ce n'est pas une ouverture ni une fermeture. À confirmer sans l'enregistreur : l'édition normale n'a ni touche ni bulle, donc ne devrait pas le produire.

## Cas couverts par les passages automatiques

« Mesuré » = le comportement d'Instagram est observé ; le comportement attendu du cas reste à faire par le moteur. Les cas non listés demandent un geste ou une situation que le test automatique ne sait pas produire (voir les parcours manuels P01 à P10).

| Cas | Observé sur le A23 |
|---|---|
| NAV-02 | Mesuré : `direct_tab` sélectionné, boîte de réception de 240 nœuds environ |
| NAV-03 | Mesuré : Retour depuis la racine des Messages ramène à l'Accueil (`feed_tab` sélectionné), Instagram reste ouvert |
| NAV-04, NAV-05 | Mesuré : le glissement change d'onglet (Reels, Recherche) et émet `TYPE_VIEW_SELECTED` sans clic |
| NAV-06, NAV-07 | Mesuré : le clic ouvre Accueil et Reels ; la redirection reste à faire |
| NAV-08 | Mesuré : re-taper l'onglet actif donne un clic sans changement de sélection |
| NAV-09 | Mesuré : champ de recherche actif, plus aucun onglet visible |
| MSG-01, MSG-02 | Mesuré : la boîte de réception défile, une conversation s'ouvre dans `ModalActivity` |
| PRO-01 | Mesuré : `profile_tab` sélectionné, 284 nœuds |
| REC-01 | Partiel : grille Explorer vue, le clic automatique sur le champ est faisable (`Button` cliquable, 100 à 300 ms) |
| REC-02, REC-05 | Mesuré : un premier Retour ne ferme que le clavier ; la grille n'apparaît qu'au second |
| REC-03 | Partiel : résultats de comptes vus ; les vignettes de reel ne sont pas testées |
| REC-06, REC-07 | Mesuré |
| REE-15 | Mesuré : visionneuse depuis l'Explorer dans `LongformVideoActivity`, fermée par Retour en 100 ms |
| ROB-05 | Mesuré : aucune action en double |
| PER-02 | Partiel : 1 500 à 2 600 événements en 45 à 75 s, pic à 84 par seconde, avec un délai de notification de 0 ms ; à refaire avec 200 ms pour voir le plafond |
| MSG-06, REE-01, REE-02, REE-13 | Mesuré : voir « Visionneuse de reels » ; la carte s'ouvre dans une `TransparentModalActivity` |
| REE-03, REE-05, REE-07, REE-11 | Mesuré : le changement de page est un `TYPE_VIEW_SCROLLED` du pager avec `fromIndex` ≥ 1 ; aucun faux positif sur 60 s d'immobilité |
| REE-04, REE-06 | Mesuré : balayage vers le bas et avance automatique n'émettent rien |
| REE-08, REE-09, REE-12, MSG-16 | Mesuré : commentaires, profil de l'auteur, réaction et partage n'émettent aucun changement de page |
| REE-14 | Mesuré : la vignette d'un profil ouvre la visionneuse dans la fenêtre principale, même signature qu'un message |
| REE-16, REE-21, REE-17 | Non vu : aucun clic ni ouverture de visionneuse pendant ces cas |
| REE-18, PRO-04 | Mesuré : la story est une `TransparentModalActivity` à `reel_viewer_root` |
