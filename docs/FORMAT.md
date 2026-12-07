# Format des sessions (version 1)

Un fichier JSON Lines par session, dans le stockage privé de l'app (`files/sessions/`), nommé `<ID-DU-CAS>_<yyyyMMdd-HHmmss>.jsonl`. Une ligne = un objet JSON. Aucune donnée textuelle d'Instagram n'est enregistrée : uniquement des identifiants de vues, des noms de classes, des drapeaux, des bornes et des compteurs.

Tous les temps sont en millisecondes depuis le démarrage de la session (horloge de démarrage du téléphone, la même que `eventTime`).

## Lignes

| `k` | Rôle |
|---|---|
| `hdr` | En-tête, première ligne |
| `e` | Un événement d'accessibilité |
| `cc` | Mode compact : changements de contenu comptés par seconde et par vue |
| `m` | Un marqueur posé par l'utilisateur (ou, en test automatique, le début d'un cas) |
| `a` | Une action jouée par un test automatique |
| `eng` | Une décision du moteur de blocage (tests du moteur, et journal `MOTEUR_…`) |
| `s` | Un snapshot : la structure de l'écran d'Instagram à un instant |
| `cap` | Plafond de taille atteint : les lignes suivantes sont ignorées |
| `end` | Résumé, dernière ligne |

### `hdr`
`fmt` (version du format), `case`, `wallMs` (heure murale, ms depuis 1970), `mfr`, `model`, `sdk`, `release`, `locale`, `dpi`, `fontScale`, `app` et `appCode` (version de LightLock : `versionName`, puis numéro de build de la CI), `igName` et `igCode` (version d'Instagram, absents si Instagram n'est pas visible par l'app), `ytName` et `ytCode` (même chose pour YouTube), `evMask` (types d'événements demandés), `timeoutMs` (`notificationTimeout`), `flags` (drapeaux du service), `compact` (mode compact actif), `capMb` (plafond de taille en Mo). Pour une session de test automatique : `auto` vaut `true` (le nom de fichier commence par `AUTO-`). Pour une session de parcours : `route` (identifiant du parcours, ex. `P04`) et `steps` (les identifiants des cas, dans l'ordre) ; `case` vaut alors l'identifiant du parcours.

### `e`
- `t` : réception par LightLock ; `et` : `eventTime` donné par le système ; `lag` : `t - et`, le retard de livraison.
- `type` : nom du type d'événement (`TYPE_VIEW_CLICKED`, `TYPE_WINDOW_STATE_CHANGED`, …) ; `cls` : classe de la source ; `pkg` ; `win` : identifiant de fenêtre.
- Seulement s'ils sont non nuls : `ctc` (types de changement de contenu), `act` (action), `wc` (changements de fenêtre), `sx`, `sy`, `msx`, `msy` (position et maximum de défilement), `dx`, `dy` (écart de défilement), `fi`, `ti`, `ic`, `cur` (index de début et de fin, nombre d'éléments, index courant).
- `src` (si le système fournit la source) : `id` (identifiant de la vue), `cls`, `fl` (drapeaux), `b` (`[gauche, haut, droite, bas]` en pixels), `n` (nombre d'enfants), `anc` (jusqu'à 8 ancêtres, du plus proche au plus lointain, chacun avec `id` et `cls`).

Drapeaux `fl`, une lettre par drapeau vrai : `c` cliquable, `l` clic long, `s` sélectionné, `f` focalisé, `F` focalisable, `r` défilable, `v` visible, `e` activé, `k` coché, `i` important pour l'accessibilité.

### `cc` (mode compact seulement)
Remplace les événements `TYPE_WINDOW_CONTENT_CHANGED` : `t` (début de la seconde), `id` (identifiant de la vue source, absent si elle n'en a pas), `c` (nombre d'événements). Les lignes d'une seconde sont écrites à l'arrivée du premier événement de la seconde suivante : elles peuvent donc apparaître légèrement après des lignes `e` de leur seconde. Tous les autres événements restent des lignes `e`. Les compteurs de `end` incluent les événements agrégés.

### `m`
`t` (l'heure de l'appui sur la touche, pas celle du traitement), `n` (numéro du marqueur, à partir de 1). Volume bas = marqueur, ou le bouton Marqueur de l'écran.

Dans une session de parcours, un marqueur sert à passer au cas suivant : `case` donne l'identifiant du cas qui **commence** à cet instant. Le premier (`t` ≈ 0) est écrit au démarrage ; l'appui qui suit le dernier cas écrit `done` à `true` au lieu de `case`. Les événements entre deux marqueurs appartiennent au cas du premier.

### `a` (tests automatiques seulement)
Une action scriptée de `assets/auto.json`, jouée par LightLock dans Instagram. `t` : début de l'action ; `do` : `toMain` (Retour jusqu'à voir la barre d'onglets), `click`, `tap`, `bar` (élément de la barre du bas de YouTube, `item` = son rang à partir de 0), `swipe`, `back`, `setText`, `snapshot`, et pour les tests du moteur `await` (attendre qu'Instagram soit à l'écran), `launch` (le rouvrir si besoin), `home`, `expect`, `rules` ; la cible : `id` (identifiant de vue, jamais un texte), `x` et `y` (fractions de l'écran), `dir` (`up`, `down`, `left`, `right` : sens du doigt), `len` (longueur du texte saisi, qui n'est pas écrit) ; `ok` ; `via` (`action` = clic d'accessibilité, `tap` = geste, `bar` = appui au centre de l'élément trouvé, `barGuess` = barre non trouvée, appui là où il serait, `swipe`, `global`, `already`, `backN`) ; `why` si l'action a échoué (`notFound`, `notInstagram`, `noTabBar`, `cancelled`, `rejected`, `noSnapshot`, `noGestureCapability`) ; `ms` : durée de l'action. Pour `expect` : `exp` (ce qui est attendu : `tab=MESSAGES`, `view=<id>`, `noview=<id>`, `focus=<id>`, `out`), `to` (délai en ms), `ok`, `via` (ce qui a été vu quand c'est réussi), `why` = `got:<ce qui a été vu>` sinon (`got:HOME`, `got:notInstagram`, `got:absent`, `got:notFocused`, `got:instagram`) ; `ms` est le temps mis à voir le résultat. Pour `launch` : `via` = `already`, `intent` (le service a rouvert Instagram), `recents`, ou `button` (le bouton du test, au début) ; `why` = `timeout`, `refused`, `intentIgnored`. Pour `rules` : `rules` (le texte du script). Les attentes ne sont pas journalisées : les `t` des actions suivantes les montrent. Les événements d'accessibilité causés par l'action suivent dans les lignes `e`.

Dans une session automatique, le marqueur `m` de début de cas n'a pas de vibration ni de bulle. Les cas dont l'identifiant commence par `SCAN-` ne sont pas des cas du tableau : ce sont des étapes de découverte (écrans dont les identifiants de vues ne sont pas encore connus), enregistrées avec des snapshots.

### `eng` (tests du moteur et journal du moteur)
Une décision du moteur ou de son hôte : `t` (ms depuis le début de la session ; dans un journal `MOTEUR_…`, depuis la première entrée, avec `wall` pour l'heure murale), `w` (nature) et `d` (détail, des codes seulement : onglets, identifiants de vues, nombres ; jamais un texte d'Instagram).

| `w` | `d` |
|---|---|
| `win` | fenêtre d'Instagram annoncée : `main` ou `other`, `quiet=` (premier événement après 5 s de silence), `gap=` (silence en ms, -1 au tout premier événement), `cls=` (nom court de la classe) |
| `main` | onglet sélectionné lu à l'arrivée de la fenêtre principale (`sel=HOME`, `none` si pas de barre d'onglets) |
| `sel`, `clk` | onglet sélectionné, clic reçu (id de la vue) |
| `pager` | défilement d'un conteneur de pages : id, `from`, `to`, `count`, `visible` |
| `launch` | `started`, puis `MESSAGES`, `TIMEOUT` ou `USER` avec la durée |
| `probe` | sondage de l'onglet pendant une ouverture, après une redirection ou après le retour d'une autre fenêtre : `sel=` l'onglet lu, `probing=` |
| `move` | mouvement demandé (`ClickTab MESSAGES`, `Back`, `Leave`, `FocusSearch`, `RefreshFeed`) avec `tab=` l'onglet que le moteur croit affiché |
| `click` | issue du clic sur un onglet : `MESSAGES DONE`, `ABSENT` (vue introuvable), `REFUSED` (clic refusé), `NO_WINDOW` (fenêtre d'Instagram absente) |
| `focus` | issue d'un essai de clic sur le champ de la Recherche, avec `left=` les essais restants |
| `breaker` | garde-fou de boucle de l'Accueil (0.21, dev seulement) : `linger <signal> for 15000ms` (signal rémanent), `linger-ignored`, `linger-cleared`, `backoff gap= wait=` (l'attente avant la prochaine actualisation double), `backoff-reset gap=` |
| `feed` | recherche de l'encart « Vous êtes à jour » : `top=` bord haut ou `none`, `limit=` la ligne à ne pas dépasser, `sugg=` la suggestion vue (`REELS_SHELF`, `SUGGESTED_POST`) ou `none` (0.20, seulement avec la règle « Retour en haut devant les suggestions »), puis `fi=`, `ti=`, `ic=` (premier et dernier éléments affichés, nombre d'éléments, d'après le dernier défilement vertical du fil) et `max=` (index maximal de l'encart appris quand il a été vu, -1 si inconnu). Ligne `past fi= ti= ic= max=` : le fil a dépassé l'encart sans qu'on le voie, actualisation demandée |
| `pause` | le disjoncteur a arrêté le moteur |
| `yclk` | YouTube : clic reçu, `bar=` s'il est sur la barre du bas, `open=` si un lecteur de Shorts est connu ouvert |
| `ywin` | YouTube : fenêtre annoncée (nom court de la classe) |
| `yprobe` | YouTube : recherche du lecteur de Shorts : `player=` vu ou non, `id=` la vue trouvée |
| `yscroll` | YouTube, lecteur ouvert : défilement d'un conteneur dont l'id commence par `reel_` ou `shorts_` : `id=`, `from=`, `to=`, `count=`, `vertical=`, `visible=` ; ou `stray … gone` : le lecteur n'était plus là |
| `ymove` | YouTube : `Back` envoyé, ou `Back skipped, player gone` (le lecteur avait disparu au moment de l'appui) |
| `ypause` | YouTube : le disjoncteur a arrêté le moteur |
| `rules` | règles en vigueur : `master=`, `off=` règles coupées alors qu'elles sont actives par défaut, `on=` règles actives alors qu'elles sont coupées par défaut (l'Accueil bloqué), `modes=` groupes hors « Au choix » |

Dans un test du moteur, ces lignes se mêlent aux lignes `e` : le moteur entend les mêmes événements que l'enregistreur (ses cinq types), et les décisions suivent l'événement qui les cause. Les sessions `MOTEUR_…` (Réglages > Journal du moteur) ne contiennent que ces lignes, plus `hdr` (`engineLog` vaut `true`) et `end` (`reason` = `engine_log`).

### `s`
Pris par Volume haut (ou par l'action `snapshot` d'un test automatique), seulement si Instagram est au premier plan, au plus un par seconde.
- `t` : début de la capture ; `ms` : coût de la capture, qui s'exécute dans le processus d'Instagram ; `n` : nombre de nœuds ; `trunc` : vrai si la capture a été coupée (plafond de 2000 nœuds ou de 2,5 s).
- `nodes` : parcours en profondeur d'abord de la fenêtre active. Chaque nœud : `d` (profondeur), `cls`, `id` (absent si la vue n'en a pas), `fl` (mêmes lettres que pour `e`), `b` (bornes), `n` (nombre d'enfants), et `ci` (`r` lignes, `c` colonnes, `h` hiérarchique) si le nœud est une collection.

### `end`
`t` (durée), `reason` (`user`, `service_lost`, ou en test automatique `auto`, `auto_abort`, `auto_cancel`), `events`, `markers`, `snapshots`, `dropped` (lignes refusées après le plafond), `types` (nombre d'événements par type), `perSec` (nombre d'événements pour chaque seconde de la session).

## Limites
- Plafond de taille par session : 20 Mo par défaut, réglable (5, 10, 20, 50 Mo).
- Pendant une session, le filtrage des touches est actif ; hors session, il ne l'est pas. La touche volume n'est interceptée que si Instagram est au premier plan.
- Pendant une session, le service demande tous les types d'événements ; hors session il n'en demande aucun.
- Extraire la source d'un événement interroge le processus d'Instagram : c'est acceptable pour un enregistreur, mais un enregistrement ralentit légèrement Instagram. Les mesures de fluidité (PER-03) se font donc sans enregistrement.
