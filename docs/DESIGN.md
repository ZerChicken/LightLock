# LightLock : design produit

Comportement de l'app et décisions. Le moteur est écrit (voir `CHANGELOG.md`). Les mesures sur Instagram sont dans `docs/OBSERVATIONS.md`, les cas (NAV-03, REE-07…) dans `docs/cases.csv`.

## Principe

Liste blanche d'écrans : Messages, Profil et Recherche sont autorisés ; tout le reste est redirigé vers Messages. L'app n'agit que sur Instagram, reste hors ligne et n'affiche rien par elle-même.

- **Pas d'overlay** (D9) : un masque resté affiché après un plantage serait pire qu'un flash court. Instagram reste donc visible environ 0,2 à 0,5 s avant la redirection (1,5 s au pire).
- **Ouvert par défaut** : un écran non reconnu ne déclenche aucune action. Un disjoncteur coupe les actions si elles bouclent.
- **Le chargement n'est pas bloquable** : on empêche l'usage, pas les requêtes (aucun accès réseau).

## Contraintes venant d'Instagram

- Barre d'onglets variable : nouvelle disposition (Accueil, Reels, Messages, Recherche, Profil ; ids `feed_tab`, `clips_tab`, `direct_tab`, `search_tab`, `profile_tab`) ou classique (messages en icône sur l'Accueil). **Mesuré sur le A23 (Instagram 457.0.0.55.73) : la nouvelle** ; la classique n'est pas gérée.
- On peut glisser entre les onglets sans clic : un balayage émet le même `TYPE_VIEW_SELECTED` qu'un clic. La redirection réagit donc à la sélection.
- Pas de réglage d'onglet par défaut : la redirection au démarrage clique l'onglet Messages.

## Politique par écran

| Écran | Règle |
|---|---|
| Messagerie, fils, demandes | Autorisé |
| Accueil | Consultable par défaut (D11) : le fil s'arrête à l'encart « Vous êtes à jour ». Interrupteur « Accueil bloqué » : redirection vers Messages |
| Onglet Reels | Redirection vers Messages |
| Reel reçu en message, ouvert depuis un profil (D5), un lien ou une notification (D4) | Un seul reel : au moindre changement de page, Retour |
| Reel ouvert depuis la grille de recherche | Fermé aussitôt |
| Story, caméra, Créer, paramètres | Autorisés, sans règle propre (D2, D8) |
| Recherche | Clic automatique sur le champ à chaque arrivée ; Retour qui quitte l'écran de recherche : retour sur Messages |
| Blend | Bloqué ; repli : « un seul reel » (D10) |

**Chaque fois qu'un reel est permis, le défilement est empêché.**

## Moteur

Paquet `engine` (logique pure, temps explicite, testé par rejeu d'extraits du A23) et `EngineHost` (branche le moteur sur un service d'accessibilité et exécute ses actions). Les deux éditions l'hébergent.

- **Signaux** : classification par id de vue et classe, jamais par texte. Changement d'onglet = `TYPE_VIEW_SELECTED` dont la source est `*_tab` (émis deux fois à 30 ms d'écart : dédoublonné). Conversations et visionneuses de l'Explorer sont des activités distinctes (`TYPE_WINDOW_STATE_CHANGED`). Le moteur n'écoute que cinq types : sélection, clic, défilement (conteneurs de pages seulement), changement de fenêtre, sélection de texte (champ de la Recherche seulement).
- **Redirection** : clic sur l'onglet Messages (ou son ancêtre cliquable). Un balayage vers un onglet bloqué, ou un appui, est redirigé ; le clic d'un vrai appui arrive 10 à 200 ms après la sélection. Un clic peut ne pas prendre (barre d'onglets pas encore prête à l'ouverture) : après toute redirection, l'hôte relit l'onglet toutes les 100 ms pendant 2,5 s et le moteur refait le clic tant qu'un onglet bloqué est affiché (toutes les 400 ms au plus, sans compter pour le disjoncteur, jamais en pause du disjoncteur, jamais pendant qu'un Retour est en train d'être distingué d'un appui). Une redirection reste « en cours » (les 400 ms de délai) jusqu'à ce qu'un onglet autorisé soit sélectionné ; ensuite, un onglet bloqué sélectionné de nouveau est un nouvel appui, renvoyé aussitôt (0.14 ; avant, un second appui sur Reels moins de 400 ms après le premier était ignoré sans nouvelle tentative et l'utilisateur restait sur Reels).
- **Accueil consultable** (D11, par défaut depuis 0.13) : règle « Accueil bloqué » coupée, la sélection de l'Accueil n'est plus renvoyée. Retour depuis la racine des Messages quitte toujours Instagram (le clic d'un appui évite le départ). Un reel ouvert depuis l'Accueil passe par la règle « un seul reel ». **Limite « Vous êtes à jour »** : tant que l'Accueil est consultable et la limite active, chaque défilement de liste de l'Accueil (au plus un toutes les 300 ms) fait chercher l'encart par id de vue ; s'il est visible et que son bord haut passe au-dessus de la moitié de l'écran, l'Accueil est **actualisé** (`Move.RefreshFeed` : un appui sur l'onglet Accueil, qui ramène le fil en haut, puis un second 900 ms plus tard qui le recharge), au plus toutes les 2 s, sans compter pour le disjoncteur. L'encart est `end_of_feed_demarcator_container`, mesuré sur le A23 (build 28 : 24 actualisations sur 90 balayages, l'encart disparaît ensuite) ; `end_of_feed_demarcator_title` n'a pas été vu et ne sert que de recours. Seule une vue visible compte : la page de l'Accueil reste dans l'arbre, hors écran, quand un autre onglet est sélectionné. La moitié d'écran est une valeur de départ. **Filet « passé sous l'encart » (0.16)** : l'encart sort de l'arbre dès qu'il quitte l'écran par le haut, donc un défilement qui le dépasse entre deux recherches (élan fort, fil qui défile seul) laissait l'utilisateur sous l'encart sans que rien ne le voie. Chaque défilement vertical du fil porte `fromIndex`, `toIndex` et `itemCount` (gratuits : aucun appel vers Instagram ; sens vertical lu par `scrollDeltaY`/`scrollDeltaX`, API 28 et plus, pour écarter la bande des stories). Quand l'encart est vu, il est au plus à l'index du dernier élément affiché alors (`markerAtMost`, la plus petite valeur vue). Dès que le premier élément affiché dépasse cet index, l'encart est forcément passé : même actualisation, même délai de 2 s, pas comptée pour le disjoncteur. La valeur est oubliée à l'actualisation, quand le nombre d'éléments diminue (fil rechargé) et après 30 min ; un encart vu pendant une actualisation ne compte pas. **Limite connue** : un encart jamais vu depuis la dernière actualisation (fil ouvert déjà sous l'encart, saut direct) n'est pas détecté ; les lignes `feed` du journal portent désormais `fi=`, `ti=`, `ic=`, `max=` pour voir ce qui s'est passé. **Onglet fiable après un retour (0.18)** : le retour d'une conversation (`ModalActivity`) ne s'accompagne d'aucun `TYPE_VIEW_SELECTED`, seulement de deux `TYPE_WINDOW_STATE_CHANGED` de la fenêtre principale ; le moteur ne sait l'onglet que par une lecture de la barre, qui peut être trop tôt ou périmée (sinon vide : onglet inconnu, et alors aucune des vérifications de l'Accueil ne tourne). Après une autre fenêtre, l'onglet est donc relu toutes les 100 ms pendant 0,8 s au plus (`settleMs`) ; un onglet différent de celui que le moteur croyait est traité comme l'arrivée de la fenêtre principale (Accueil bloqué ou Reels renvoyés, champ de la Recherche cliqué). Deux lectures qui concordent d'affilée arrêtent la relecture ; un événement de sélection d'onglet ou une autre fenêtre l'annule. Si l'onglet reste inconnu (barre sans onglet sélectionné), l'encart « Vous êtes à jour » est cherché sur les défilements, au plus toutes les secondes : il n'existe que dans le fil de l'Accueil, donc le voir vaut preuve que l'Accueil est affiché, et les vérifications de l'Accueil reprennent.
- **Retour depuis la racine de la messagerie** (D1) : Instagram répond en sélectionnant l'Accueil, sans clic. Le moteur attend 250 ms : un clic sur `feed_tab` = appui (redirection) ; sinon c'est Retour, et le moteur clique Messages puis envoie l'action globale Accueil du téléphone.
- **Un seul reel** : un `TYPE_VIEW_SCROLLED` du `clips_viewer_view_pager` visible avec un index de page ≥ 1 déclenche Retour ; les événements suivants sont ignorés 3 s jusqu'à l'ouverture d'une nouvelle visionneuse (événement du pager sans nombre d'éléments). Le pager masqué de l'onglet Reels est écarté par l'indicateur « visible ». Après une redirection depuis Reels, la page recharge son pager seule : ses événements sont ignorés 2,5 s, pour qu'un spam sur le bouton ne ferme rien (sauf si le moteur voit l'utilisateur revenu sur l'onglet Reels).
- **Onglet Reels atteint malgré tout** (0.14, règle « onglet Reels ») : si le moteur croit l'utilisateur sur l'onglet Reels bloqué (redirection qui n'a pas pris, disjoncteur en pause, appuis rapides) et que le pager visible change de page (index ≥ 1), il clique Messages, comme pour un reel reçu en message mais par un clic d'onglet. Ce clic répond au geste de l'utilisateur : il n'est ni compté ni retenu par le disjoncteur. Le premier reel affiché n'est pas visé par cette règle, l'onglet l'étant déjà par la règle de l'onglet.
- **Reel ouvert depuis l'Explorer** : un clic sur une cellule de la grille, suivi dans les 2 s d'un reel ou d'une autre fenêtre, est refermé par Retour. Le clic d'un appui peut arriver sans source quand il est livré en retard (ENG-REE-15) : un clic sans identifiant compte aussi tant que la grille est affichée, donc que l'écran de recherche n'est pas ouvert, et sauf dans les 1,5 s qui suivent le clic du moteur sur le champ ; l'hôte écarte les clics de liste et de champ de saisie.
- **Champ de recherche** : quand l'onglet apparaît ou est retouché, l'hôte attend 350 ms puis clique `action_bar_search_edit_text` (jusqu'à 5 tentatives de 250 ms à 1,3 s ; clic sur un parent si besoin ; rien si le champ a déjà le focus).
- **Retour depuis la recherche** : le premier Retour ferme le clavier sans événement ; le second retire le focus du champ (`TYPE_VIEW_TEXT_SELECTION_CHANGED`, source non focalisée) : redirection vers Messages. Non vu : la validation d'une recherche (Entrée).
- **Ouverture d'Instagram** (exception voulue à « pas de minuteur ») : Instagram n'émet rien hors de l'écran et chaque navigation interne commence par un clic ou un défilement. Le **premier événement de fenêtre après 5 s de silence**, quelle que soit sa classe, est donc une ouverture, sauf une fenêtre principale qui suit une autre fenêtre d'Instagram (retour d'une conversation) ; la mémoire de l'autre fenêtre est effacée dès qu'un onglet est sélectionné. Quitter Instagram et y revenir prend plus de 5 s ; seul l'enregistreur de la dev ré-annonce la fenêtre quelques secondes après un marqueur, et le moteur est alors en pause. L'hôte lit alors l'onglet sélectionné **toutes les 100 ms**, 8 s au plus, et clique Messages tant que c'en est un autre (un clic au plus tous les 400 ms, jamais compté par le disjoncteur). Si la barre d'onglets manque, elle est guettée 2 s. **Si elle est là sans aucun onglet sélectionné** (Instagram peut s'ouvrir ainsi sur le fil, 13 s au moins : build 31), le moteur clique Messages à l'aveugle après 0,5 s, toutes les 400 ms, 5 fois au plus, sans compter pour le disjoncteur. Un appui sur Recherche ou Profil met fin à la recherche ; une bascule tardive vers l'Accueil dans les 4 s est une redirection, pas une sortie. Limite : une reprise de moins de 5 s n'est pas une ouverture (un Accueil ou un Reels affiché est tout de même redirigé).
- **Disjoncteur** : détecte une boucle de l'app, pas un utilisateur qui insiste. Ne comptent que les actions non provoquées (pas un balayage vu moins de 800 ms avant la sélection, pas un clic sur l'onglet). Plus de 4 actions en 3 s : pause de 15 s et message bref. Pendant la pause, un appui sur un onglet bloqué est tout de même redirigé.
- **Interrupteurs** (`Rule`, `Group`, `BlockingRules`, `RulesStore`) : un par règle, quatre groupes (Messages : ouverture, Retour quitte ; Accueil : bloqué, limite ; Reels : onglet, un seul reel, Explorer ; Recherche : champ, retour) et un général. Chaque groupe a trois positions : *Aucun* (règles coupées), *Au choix* (neutre : chaque règle selon son interrupteur), *Tous* (règles actives). Aucun et Tous grisent les interrupteurs du groupe sans changer leur position ; « active » veut toujours dire que LightLock agit. Réglages dans `SharedPreferences` (seules les règles coupées et les groupes non neutres sont écrits), lus à chaque événement. Interrupteur général coupé : les services ne demandent plus aucun type d'événement.
- **Service actif** : le service d'accessibilité passe au premier plan (`startForeground`, type `specialUse`) avec une notification discrète : LightLock figure dans les applications actives, et l'arrêter depuis cette liste arrête l'app (Android force l'arrêt, ce qui coupe aussi le service). Si Android refuse le démarrage depuis l'arrière-plan, il est retenté à l'ouverture de l'écran de LightLock.
- **Évolution possible** : règles en JSON embarqué (schéma fermé : Retour, clic sur onglet, focus de la recherche, paquet Instagram uniquement) ; service dans son propre processus.

## YouTube Shorts (0.19)

Même principe qu'Instagram, retombée sur l'Accueil de YouTube : paquet `engine` (`ShortsEngine`, logique pure) et `ShortsHost` (hôte Android), un seul Retour comme geste. **Mesuré en partie sur le A23** (YouTube 21.49, build 46, voir `docs/OBSERVATIONS.md`) : la barre `pivot_bar` (quatre boutons sans id), le lecteur `reel_player_page_container` et le défilement de `reel_recycler` sont confirmés, et « un seul short » a marché. L'appui sur l'onglet Shorts avec le moteur actif et les entrées par l'étagère de l'Accueil, un lien ou un ami restent à vérifier.

- **Signaux** : les mêmes cinq types d'événements que pour Instagram ; YouTube en utilise trois (clic, fenêtre, défilement). Le service écoute les paquets des applis dont l'interrupteur est sur marche (`watchedPackages`, `serviceInfo.packageNames` changé à l'exécution) ; chaque événement va à l'hôte de son paquet (`BlockingHosts`).
- **Le lecteur** : cherché par id de vue (`reel_player_page_container`, `reel_watch_player`, `reel_watch_fragment_root`, `shorts_video_pager`, une vue visible suffit ; seul le premier est vu sur le A23, les trois autres viennent d'autres bloqueurs). `reel_recycler` et `shorts_container` existent aussi dans les étagères de l'Accueil : ils ne prouvent rien. La recherche (4 appels au plus) a lieu 250 ms après un clic ou un changement de fenêtre, pendant 2,5 s au plus, et s'arrête dès que le lecteur est vu ; avant chaque Retour, une dernière fois.
- **Onglet Shorts** : YouTube n'expose pas d'identifiant propre à l'onglet (et le libellé ne se lit pas). Un clic dont la source est sous `pivot_bar` (jusqu'à 5 niveaux) ou centrée dans le bas de l'écran (au-delà de 88 % de la hauteur) est un appui sur la barre ; un lecteur qui apparaît dans les 2,5 s qui suivent est l'onglet, refermé s'il est encore là 250 ms plus tard (l'Accueil tapé depuis un lecteur le laisse à l'écran un instant : un Retour le ferait quitter YouTube). Retour depuis l'onglet Shorts ramène à l'Accueil.
- **Un seul short** : un lecteur ouvert autrement (étagère, lien, message) est permis. Un défilement vertical d'un conteneur dont l'id commence par `reel_` ou `shorts_`, lecteur visible, avec un index de page ≥ 1 (ou sans index), plus de 0,7 s après l'ouverture, déclenche Retour ; les événements du lecteur qui se ferme sont ignorés 2 s. Si la façon d'entrer n'est pas reconnue, c'est cette règle qui reste : le premier défilement referme.
- **Disjoncteur et reprise** : même disjoncteur (4 actions en 3 s, pause de 15 s, message). Un Retour qui laisse le lecteur à l'écran est répété une fois après 0,9 s.
- **Coût** : aucun parcours d'arbre. Défilements de YouTube : rien tant qu'aucun lecteur n'est connu ouvert ; ensuite un appel pour l'id de la source, un de plus (la recherche du lecteur) si l'id ressemble au pager. Trois défilements d'autres listes d'affilée pendant un lecteur supposé ouvert déclenchent une recherche du lecteur, qui referme la session si elle ne le trouve plus.
- **À ajouter plus tard** : une appli de plus = une entrée de `App`, ses groupes et ses règles, son hôte dans `BlockingHosts`, sa section dans `BlockingScreen`, son paquet dans les deux `accessibility_service_config.xml`, ses routes dans `auto.json`.

## Décisions (4 décembre 2026)

| ID | Sujet | Décision |
|---|---|---|
| D1 | Retour depuis la racine de la messagerie | Quitter Instagram, vers l'écran d'accueil du téléphone |
| D2 | Stories | Autorisées (l'Accueil étant inaccessible, leur bandeau l'est aussi) |
| D3 | Reels des demandes de messages | Bloqués (basse priorité, pas écrit) |
| D4 | Reel par lien ou notification | Un seul reel |
| D5 | Reels vus depuis un profil (le sien, un ami, enregistrés, aimés) | Un seul reel, jamais de défilement |
| D6 | Canaux de diffusion | Ignorés |
| D7 | Meta AI | À désactiver si possible (basse priorité, pas écrit) |
| D8 | Créer (caméra, publication, story) | Autorisé |
| D9 | Overlay anti-flash | Absent, sans réglage expérimental |
| D10 | Blend | Bloqué ; repli : « un seul reel » (pas écrit) |
| D11 | Accueil | Consultable par défaut (0.13 ; bloqué jusqu'en 0.12), avec un arrêt du fil à « Vous êtes à jour » (second interrupteur, actif par défaut) ; « Accueil bloqué » renvoie vers Messages |
| D12 | Shorts de YouTube | Onglet refermé (Retour, retombée sur l'Accueil de YouTube), un seul short pour ceux ouverts ailleurs (0.19 ; lecteur, pager et « un seul short » mesurés, onglet à rejouer) |

## Risques ouverts

1. **Ouverture d'Instagram** : trois ratés signalés dans l'usage réel (0.6, 0.7, 0.8 : Instagram restait sur l'Accueil). Cause retenue pour les deux premiers : un clic sur Messages sans nouvelle tentative pendant que la barre d'onglets n'était pas prête ; corrigé en 0.8. Le build 28 n'avait pas reproduit le raté ; le build 31 l'a reproduit (ENG-DEM-01) : Instagram affichait le fil avec la barre d'onglets sans aucun onglet sélectionné, et le moteur attendait une sélection qui ne venait pas. Corrigé en 0.12 (clic à l'aveugle sur Messages), à confirmer sur le téléphone ; d'autres causes restent possibles (service arrêté par One UI, groupe sur *Aucun*), à départager avec Réglages > Journal du moteur après un raté. La reprise émet bien deux `TYPE_WINDOW_STATE_CHANGED` de `InstagramMainActivity` (P04, P05).
2. **Latence** : le reel suivant reste visible 0,1 à 1 s avant Retour ; un onglet interdit 0,2 à 0,5 s avant redirection. À remesurer avec le vrai moteur.
3. **Appui sur Accueil ou Retour ?** Si le clic d'un vrai appui arrivait plus de 250 ms après la sélection, un appui sur Accueil ferait quitter Instagram (parcours P02).
4. **Reels hors parcours mesurés** : défilement dans une visionneuse ouverte depuis un profil, reels ouverts par un lien ou une notification (P07).
5. **Encart « Vous êtes à jour »** : id et position mesurés (build 28) ; reste à voir ce que l'utilisateur ressent pendant l'actualisation (ACC-01, ACC-02, P11) et si la moitié d'écran est la bonne limite.
6. **Règle de l'Explorer** : elle se déclenche sur un clic dans la grille (ids `layout_container`, `grid_card_layout_container`, `image_preview`, `image_button`, ou sans id), qui servent peut-être à d'autres écrans de la recherche.
7. **Pas couvert** faute de mesures : reels des demandes (D3), Meta AI (D7), Blend, disposition d'onglets classique.
8. **Shorts de YouTube, mesurés en partie** (0.19) : lecteur, barre et pager confirmés sur le A23. **Reste** : l'appui par geste sur l'onglet Shorts n'a produit aucun `TYPE_VIEW_CLICKED` au premier passage (test faussé par son état de départ) ; si le rejeu du test corrigé (`AUTO-YT-ENG-SHORTS`) confirme que la barre ne signale pas cet appui, la reconnaissance de l'onglet est à refaire sur un autre signal, et « un seul short » reste le filet. Les entrées par l'étagère de l'Accueil, un lien ou un ami se voient avec `AUTO-YT-SCAN` (défilement de l'Accueil) puis un enregistrement libre.

## Distribution

- Android 13+ : une APK installée à la main demande « Autoriser les paramètres restreints » avant l'activation du service.
- Android 17 : la Protection avancée révoque l'API pour les apps qui ne sont pas des outils d'accessibilité ; ne pas déclarer `isAccessibilityTool` à tort.
- Mise à jour par GitHub (config pilotée par des données, manifeste signé, APK installée sur confirmation) : écrite en 0.19 puis abandonnée le 7 décembre 2026 à la demande de l'utilisateur. L'app reste sans permission réseau et se réinstalle à la main (`INSTALL_ANDROID.md`). Le code reste dans l'historique git (commits `9edaadd` à `27e6e5f`).
- Play Store : la politique de Google interdit les actions autonomes via l'API d'accessibilité ; la redirection d'onglet y entre. Risque de refus. F-Droid et GitHub Releases d'abord.

## Projets à étudier (sans copier de code hors licence)

- [AwayDoomscrollin'](https://f-droid.org/packages/com.resolvecommunity.awaydoomscrollin/) (GPL-3.0) : mode « Balanced » proche du besoin.
- [Shorts Blocker](https://github.com/atick-faisal/Shorts-Blocker) : Kotlin, Compose.
- [FeedLock](https://github.com/caasion/FeedLock) : garde les messages.
- [Scrolless](https://github.com/DuarteBarbosaDev/Scrolless) : Kotlin, Compose, GPL-3.0.
