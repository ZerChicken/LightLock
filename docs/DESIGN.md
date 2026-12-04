# LightLock : design produit

Ce document décrit le comportement cible. Il n'est pas encore implémenté : la phase actuelle est l'enregistreur de tests (voir `CLAUDE.md`). Plusieurs points sont des hypothèses sur Instagram, à valider avec les enregistrements du Galaxy A23 ; ce qui est déjà mesuré est dans `docs/OBSERVATIONS.md`. Les identifiants de cas (NAV-03, REE-07, etc.) renvoient à `docs/cases.csv`.

## Principe

Liste blanche d'écrans : Messages, Profil et Recherche sont autorisés ; tout le reste est redirigé vers Messages. L'app agit seulement sur Instagram, reste hors ligne et ne bloque ni n'affiche rien par elle-même.

- **Pas d'overlay** : un masque resté affiché après un plantage serait pire qu'un flash court. Le coût du flash sera mesuré (PER-07) ; un toggle expérimental n'existera que si l'exposition est gênante.
- **Ouvert par défaut** : un écran non reconnu ne déclenche aucune action. Un disjoncteur coupe les actions si elles bouclent.
- **Le chargement n'est pas bloquable** : Instagram charge son accueil au démarrage. On empêche l'usage et l'affichage durable, pas les requêtes (aucun accès réseau, aucun hook).

## Contraintes venant d'Instagram

- Barre d'onglets variable : disposition classique (Accueil, Recherche, Créer, Reels, Profil ; messages en icône sur l'Accueil) ou nouvelle (Accueil, Reels, Messages, Recherche, Profil). Elle peut dépendre du compte (NAV-01, NAV-02, VAR-03). **Mesuré sur le A23 (Instagram 457.0.0.55.73) : la nouvelle disposition**, avec `feed_tab`, `clips_tab`, `direct_tab`, `search_tab`, `profile_tab` ; la classique reste non vue.
- On peut glisser horizontalement entre les onglets : désactiver les boutons ne suffit pas. La redirection est réactive. **Confirmé** : un glissement change d'onglet sans clic (NAV-04, NAV-05), mais il émet le même `TYPE_VIEW_SELECTED` qu'un clic, avec l'onglet d'arrivée pour source.
- Instagram ne propose pas de réglage d'onglet par défaut (hypothèse : à confirmer sur le A23). La redirection au démarrage se fait en cliquant l'onglet Messages (DEM-01, DEM-02).

## Politique par écran

| Écran | Règle |
|---|---|
| Messagerie, fils, demandes | Autorisé |
| Accueil, onglet Reels | Redirection vers Messages |
| Visionneuse depuis une carte de DM | Un seul reel ; au moindre changement de page, Retour |
| Visionneuse depuis un profil (le sien, celui d'un ami, ses reels enregistrés ou aimés) | Un seul reel, comme depuis un DM (D5) |
| Visionneuse depuis l'Explorer | Fermée immédiatement (écrit) |
| Visionneuse depuis une recherche, un audio, un enregistrement | Un seul reel pour l'instant : la même règle s'applique, aucune ouverture n'a été vue sur ces chemins |
| Story | Autorisée (D2) : `reel_viewer_root`, ne passe pas par la règle des reels |
| Reel par lien externe ou notification | Un seul reel (D4) |
| Recherche | Clic automatique sur le champ à chaque arrivée sur l'onglet (écrit, 0.5) ; Retour qui quitte l'écran de recherche : retour sur Messages (0.7, le premier Retour ne fait que fermer le clavier, sans événement) ; les cellules de la grille restent gérées par la règle de l'Explorer |
| Profils | Autorisés ; toute vignette de reel ou vidéo ouvre une visionneuse limitée à un reel (D5) |
| Stories, caméra, paramètres | Autorisés, sans règle propre (D2, D8) |
| Blend | Bloqué ; repli : la règle « un seul reel » (D10) |

**Règle générale : chaque fois qu'un reel est permis, le défilement est empêché.** Une visionneuse autorisée ne montre jamais qu'un reel.

## Moteur (écrit sauf « un seul reel », version 0.2)

- **Classification par id de vue et classe**, jamais par texte affiché (langue variable). Recherches ciblées après un changement d'écran ; pas de parcours d'arbre complet : chaque requête s'exécute dans le processus d'Instagram.
- **Signaux mesurés** (détail dans `docs/OBSERVATIONS.md`) : le changement d'onglet se lit dans `TYPE_VIEW_SELECTED` dont la source est `*_tab` (émis deux fois à 30 ms d'écart : dédoublonner) ; les conversations et les visionneuses ouvertes depuis l'Explorer sont des activités distinctes (`TYPE_WINDOW_STATE_CHANGED` : `ModalActivity`, `LongformVideoActivity`), alors qu'un changement d'onglet n'en produit aucun ; hors des onglets (champ de recherche actif, conversation), la barre d'onglets n'est plus visible. Le moteur peut donc n'écouter que `TYPE_VIEW_SELECTED` et `TYPE_WINDOW_STATE_CHANGED` au repos.
- **Budget de réaction** (A23, délai de notification 0, pendant un enregistrement complet) : la bascule d'onglet suit le clic de 30 à 90 ms, l'événement arrive 15 ms (glissement) à 150 ms (clic) plus tard en médiane, 400 ms à 1,4 s au pire sous forte charge, et `performAction(ACTION_CLICK)` rend la main en 30 à 230 ms. Un onglet interdit reste donc affiché environ 0,2 à 0,5 s avant d'être remplacé, 1,5 s au pire : acceptable sans overlay (D9) mais à remesurer avec le vrai moteur, qui écoutera moins de types d'événements.
- **Provenance du reel** : non utilisée. Les parcours P04 et P05 ont montré que la visionneuse de reel a la même signature quel que soit l'écran d'origine (message, profil, Explorer) : le moteur n'a donc besoin que de savoir si un reel vient de s'ouvrir, et de la dernière cellule de l'Explorer touchée.
- **Un seul reel** (écrit, version 0.3) : tout `TYPE_VIEW_SCROLLED` du `clips_viewer_view_pager` visible avec un index de page ≥ 1 déclenche Retour. Les événements qui suivent le Retour sont ignorés (3 s) jusqu'à l'ouverture d'une nouvelle visionneuse, repérée par un événement du pager sans nombre d'éléments. Fermer puis rouvrir une carte remet donc tout à zéro (REE-13). Le pager masqué de l'onglet Reels est écarté par l'indicateur « visible » de la source ; sur Accueil ou Reels, c'est la règle d'onglets qui agit.
- **Reel ouvert depuis l'Explorer** : un clic sur une cellule de la grille dans l'onglet Recherche, suivi dans les 2 s de l'ouverture d'un reel (même signature) ou d'une autre fenêtre (`LongformVideoActivity`), est refermé par Retour.
- **Redirection** : clic sur l'onglet Messages (ou l'ancêtre cliquable) ; replis : Retour, puis intent. Réessai sur l'événement suivant, jamais par minuteur (DEM-07, ROB-01).
- **Retour depuis la racine de la messagerie** (D1, NAV-03) : Instagram répond à Retour en sélectionnant l'Accueil, sans clic sur l'onglet. Le clic d'un appui réel arrive 10 à 70 ms **après** le premier `TYPE_VIEW_SELECTED`, donc le moteur attend 250 ms : s'il vient un clic sur `feed_tab`, c'est un appui (redirection vers Messages) ; sinon c'est Retour, et le moteur clique d'abord Messages (pour qu'Instagram ne se rouvre pas sur l'Accueil) puis envoie l'action globale Accueil du téléphone. Une sélection de l'Accueil juste après l'affichage de la fenêtre principale (lancement) est une redirection, jamais une sortie.
- **Disjoncteur** (ROB-02, réécrit en 0.6) : il détecte une boucle de l'application contre Instagram, pas un utilisateur qui insiste. Ne comptent que les actions que personne n'a demandées ; une redirection provoquée par l'utilisateur (balayage vu moins de 800 ms avant la sélection, ou clic sur l'onglet) n'est pas comptée, et une redirection comptée est reprise si le clic arrive en retard. Plus de quatre actions en 3 s : mode neutre pendant 15 s et message bref (un toast une fois). Pendant la pause, un clic sur un onglet bloqué est tout de même redirigé.
- **Interrupteurs par règle** (0.6, étendus en 0.7) : ouverture sur Messages, Accueil, Reels, un seul reel, Explorer, champ de Recherche, retour depuis la recherche, Retour = quitter. Réglage stocké dans `SharedPreferences` (seules les règles coupées sont écrites), lu à chaque événement.
- **Interrupteur général** (0.7) : `RulesStore.enabled`. Coupé, les services ne demandent plus aucun type d'événement et ne font rien ; les interrupteurs de règles sont grisés.
- **Service actif en arrière-plan** (0.7) : le service d'accessibilité se met au premier plan (`startForeground`, type `specialUse`) avec une notification discrète (bouton « Désactiver »), donc LightLock figure dans les applications actives. L'arrêter depuis cette liste arrête l'application : Android force l'arrêt, ce qui coupe aussi le service d'accessibilité. Android peut refuser ce démarrage depuis l'arrière-plan : il est retenté à chaque ouverture de l'écran de LightLock (`ActiveNotice.sync`). Non essayé sur le téléphone.
- **Lancement** (0.7, exception voulue à « pas de minuteur de surveillance ») : Instagram n'envoie aucun événement hors de l'écran, et chaque navigation interne commence par un clic ou un défilement. Un `TYPE_WINDOW_STATE_CHANGED` de `InstagramMainActivity` qui est le **premier événement après 15 s de silence** et ne suit pas une autre fenêtre d'Instagram est donc une ouverture. L'hôte lit alors l'onglet sélectionné **toutes les 100 ms** jusqu'à Messages (ou 8 s) et clique Messages tant que c'est un autre onglet (un clic au plus tous les 400 ms, jamais compté par le disjoncteur). Un appui sur Recherche ou Profil pendant ce temps met fin à la recherche. Un événement de fenêtre principale pris seul n'est pas un lancement : les parcours P04 et P05 en montrent un à chaque navigation interne (retour d'un profil, fermeture d'une visionneuse).
- **Retour depuis la recherche** (0.7) : une fois le champ `action_bar_search_edit_text` passé au focus (le clic automatique ou un appui), la perte du focus (`TYPE_VIEW_TEXT_SELECTION_CHANGED` du champ, source non focalisée, observé dans les trois sorties de recherche des enregistrements du A23) est le second Retour : redirection vers Messages. Cinquième type d'événement, regardé seulement sur l'onglet Recherche. Non vu : la validation d'une recherche (Entrée), qui pourrait elle aussi retirer le focus.
- **Rechargement des Reels** (0.7) : après une redirection depuis l'onglet Reels, la page recharge son pager seule ; les événements de la visionneuse sont ignorés pendant 2,5 s, pour qu'un spam sur le bouton ne ferme rien (déduit, non mesuré).
- **Champ de recherche** (écrit, 0.5) : quand l'onglet Recherche apparaît (sélection ou affichage de la fenêtre principale) ou est retouché alors qu'il est actif (REC-07), l'hôte attend 350 ms puis clique `action_bar_search_edit_text` (0.6 : jusqu'à cinq tentatives, de 250 ms à 1,3 s, tant que le champ n'est pas là ; clic sur un parent s'il n'est pas cliquable ; rien si le champ a déjà le focus). Pas de minuteur de surveillance : des délais courts après l'événement. Un clic de focus ne compte pas dans le disjoncteur. Non essayé sur le téléphone ; la mesure du A23 (clic sur le champ : 100 à 300 ms, grille remplacée) est celle d'un clic fait 1,4 s après l'arrivée sur l'onglet.
- **Règles en données** : JSON embarqué (identifiants, dispositions, versions), importable à la main, schéma fermé (actions autorisées : Retour, clic sur onglet, focus de la recherche ; paquet Instagram uniquement) (ROB-09).
- **Processus** : service dans son propre processus, UI séparée, config lue depuis un petit fichier surveillé.

## Décisions (prises le 4 décembre 2026)

| ID | Sujet | Décision | Priorité |
|---|---|---|---|
| D1 | Retour depuis la racine de la messagerie | Quitter Instagram, vers l'écran d'accueil du téléphone | Avec la règle d'onglets |
| D2 | Stories | Autorisées, on n'y touche pas : l'Accueil étant inaccessible, leur bandeau l'est aussi | Aucune |
| D3 | Reels reçus via les demandes de messages | Bloqués | Basse |
| D4 | Reel via lien externe ou notification | Un seul reel | Avec la règle « un seul reel » |
| D5 | Reels vus depuis un profil (le sien, un ami, ses reels enregistrés ou aimés) | Autorisés, un seul reel, jamais de défilement | Avec la règle « un seul reel » |
| D6 | Canaux de diffusion | Ignorés pour le moment | Aucune |
| D7 | Meta AI | À désactiver si c'est possible, au mieux : son interface change souvent | Basse |
| D8 | Créer (caméra, publication, story) | Autorisé | Aucune |
| D9 | Overlay anti-flash | Absent, sans réglage expérimental | Aucune |
| D10 | Blend | Bloqué ; repli : la règle « un seul reel » | Après P04 |

Cas du tableau à mettre à jour, car leur comportement attendu date d'avant ces décisions : REE-14 et REE-16 (visionneuse depuis un profil : un seul reel, plus fermée), REE-17 (Enregistrés, et à préciser pour Archive et Votre activité), REE-21 (ses propres reels : un seul reel), MSG-13 (canaux : ignorés).

## Risques principaux

1. **Levé sur le A23 (P04).** Le changement de page de la visionneuse émet un `TYPE_VIEW_SCROLLED` fiable (14 à 500 ms de retard), sans fausse alerte sur un reel immobile pendant 60 s. À remesurer avec le vrai moteur : le reel suivant reste visible le temps du retard plus celui de `performGlobalAction`, soit 0,1 à 1 s. Non vu : un défilement dans la visionneuse ouverte depuis un profil (même pager, même signature d'ouverture) ; reels ouverts par un lien ou une notification (parcours P07).
2. **Estimé, à remesurer.** Latence de redirection et exposition du contenu interdit sans overlay (NAV-04, NAV-07, PER-07) : 0,2 à 0,5 s en médiane, voir le budget de réaction plus haut.
3. **Levé sur le A23.** Les identifiants de vues sont exposés et le clic sur l'onglet par identifiant réussit (VAR-08, ROB-01).
4. **Contourné, à vérifier sur le téléphone.** Distinguer Retour d'un appui sur l'onglet Accueil : le moteur n'utilise pas les `TYPE_TOUCH_INTERACTION_*` (inconnus pour de vrais doigts) mais l'absence de clic dans les 250 ms (voir Moteur). À confirmer avec de vrais appuis (P02) ; si le clic arrivait plus de 250 ms après, un appui sur Accueil ferait quitter Instagram.
5. **Ouvert.** Lancement à froid et reprise : voir « Lancement » plus haut (premier événement après 15 s de silence, puis sondage toutes les 100 ms). Mesuré sur les enregistrements : la reprise émet bien deux `TYPE_WINDOW_STATE_CHANGED` de `InstagramMainActivity` (P04, P05). À vérifier : une reprise de moins de 15 s ne ramène pas sur Messages (voulu).
6. **Ouvert.** La règle de l'Explorer se déclenche sur un clic d'une cellule de la grille (ids `layout_container`, `grid_card_layout_container`, `image_preview`, `image_button`) dans l'onglet Recherche, suivi d'une autre fenêtre dans les 2 s : ces ids servent peut-être aussi à d'autres écrans de la recherche.

## Distribution

- F-Droid et GitHub Releases d'abord.
- Android 13 et plus : une APK installée à la main peut exiger « Autoriser les paramètres restreints » avant l'activation du service.
- Android 17 : le mode Protection avancée révoque l'accès à l'API pour les apps qui ne sont pas des outils d'accessibilité. Ne pas déclarer `isAccessibilityTool` à tort.
- Play Store : la politique de Google interdit les usages de l'API qui exécutent des actions de façon autonome ; la redirection d'onglet entre dans ce cas. Risque de refus.

## Projets à étudier (sans copier de code hors licence)

- AwayDoomscrollin' (GPL-3.0) : https://f-droid.org/packages/com.resolvecommunity.awaydoomscrollin/ — mode « Balanced » proche du besoin (un reel ouvert, le balayage suivant ramène en arrière).
- Shorts Blocker : https://github.com/atick-faisal/Shorts-Blocker — Kotlin, Compose, pas de télémétrie.
- FeedLock : https://github.com/caasion/FeedLock — bloque feed, reels et Explorer, garde les messages.
- Scrolless : https://github.com/DuarteBarbosaDev/Scrolless — Kotlin, Compose, GPL-3.0.
