# Observations sur le A23

Faits mesurés sur un Galaxy A23 (SM-A236B, Android 14, Instagram 457.0.0.55.73, délai de notification 0) : deux passages automatiques (build 15, 0 échec sur 144 actions) et les parcours manuels P04 et P05 (4 décembre 2026). Ce ne sont pas des décisions : le moteur s'en sert (`docs/DESIGN.md`). Le détail par cas est dans la colonne « Observé sur le A23 » de `docs/cases.csv`.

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
- **Re-taper l'onglet actif** : un `TYPE_VIEW_CLICKED` sans `TYPE_VIEW_SELECTED`. Sept clics rapides donnent six changements de sélection, aucun doublon.
- **Vidéo longue depuis l'Explorer** : `LongformVideoActivity` 500 ms après l'appui, presque sans identifiant ; Retour la ferme en 100 ms.

## Visionneuse de reels (P04, P05)

- **Reel reçu en message** : la conversation est une `ModalActivity` ; la visionneuse est une `TransparentModalActivity` par-dessus (nouvel id de fenêtre à chaque ouverture). Signature de l'ouverture : `TYPE_WINDOW_STATE_CHANGED` de `TransparentModalActivity`, `TYPE_VIEW_FOCUSED` de `gesture_manager`, puis `TYPE_VIEW_SCROLLED` de `clips_viewer_view_pager` (`ViewPager`) avec `fromIndex = toIndex = 0` et **sans nombre d'éléments**. La fermeture est un `TYPE_WINDOW_STATE_CHANGED` de `ModalActivity`. Une publication vidéo partagée ouvre la même visionneuse.
- **Changement de reel** : `TYPE_VIEW_SCROLLED` du même pager **avec** `itemCount` (3 à 15) et `fromIndex` ≥ 1, quand le reel suivant est lié (retard 14 à 500 ms). Un balayage vers le bas depuis le premier reel, l'avance automatique et un reel immobile 60 s n'émettent rien.
- **Pager de l'onglet Reels** : même identifiant (ancêtre `swipeable_tab_view_pager`). Au retour de la fenêtre principale il émet un événement périmé alors qu'il est **hors écran** : l'indicateur « visible » de la source est absent. Les vrais pagers de visionneuse sont visibles.
- **Depuis un profil** : une vignette (`preview_clip_thumbnail`) ouvre la visionneuse **dans la fenêtre principale**, sans `TYPE_WINDOW_STATE_CHANGED`, avec la même signature, 0,7 s après le clic. **Depuis l'Explorer**, une cellule (`image_preview`) peut aussi ouvrir un reel ainsi (0,3 s), sans `LongformVideoActivity`.
- **Sans effet sur la page** : commentaires, réaction, enregistrement, partage, bouton de son, toucher l'auteur (ouvre le profil, Retour ramène au même reel). Les reels suggérés intégrés (REE-11) sont dans le même pager et on peut y défiler.
- **Story** : `TransparentModalActivity` aussi, mais racine `reel_viewer_root`, jamais `gesture_manager` ni `clips_viewer_view_pager` : une story ne passe pas par la règle des reels.
- **Aucune visionneuse ouverte** par Enregistrés, Votre activité, la page d'un audio, le menu du profil, Créer. Le bouton Message d'un profil ouvre un fil (`ModalActivity`).
- **Artefact de l'enregistreur** : 2 à 8 s après presque chaque Volume bas, la fenêtre de la visionneuse est ré-annoncée sans changer d'identifiant. Ce n'est ni une ouverture ni une fermeture ; l'édition normale ne devrait pas le produire (à confirmer).

## Non vu

Défilement dans une visionneuse ouverte depuis un profil ; reels ouverts par un lien ou une notification (P07) ; Enregistrés, Archive, Votre activité (REE-16, REE-17, REE-21) ; appuis réels sur les onglets (P02).
