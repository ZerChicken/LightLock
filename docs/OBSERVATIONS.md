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
