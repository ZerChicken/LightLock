# Changelog

Numérotation `MAJEUR.MINEUR`. La version est `versionName` dans `app/build.gradle.kts` ; chaque build de la CI a en plus son numéro (`versionCode`).

## 0.7

Messages dès l'ouverture, interrupteur général, service visible en arrière-plan.

- Ouverture d'Instagram : un sondage de l'onglet sélectionné toutes les 100 ms (8 s au plus) clique Messages tant qu'un autre onglet est affiché, au lieu de deux relectures espacées. C'est une exception voulue à la règle « pas de minuteur » (CLAUDE.md). L'ouverture est reconnue au premier événement d'Instagram après 15 s de silence (une reprise plus courte reste sur l'onglet où l'on était) : les événements de fenêtre principale seuls ne suffisent pas, Instagram en émet à chaque navigation interne.
- Interrupteur général en tête de l'écran d'accueil (les deux éditions) : coupé, LightLock ne fait plus rien et les services n'écoutent plus aucun événement. L'ancien interrupteur « Blocage » de la dev disparaît.
- Service actif en arrière-plan : une notification discrète (bouton « Désactiver ») met LightLock dans les applications actives d'Android. L'arrêter depuis cette liste arrête l'application. Android 13 et plus demande une fois l'autorisation d'afficher des notifications.
- Retour depuis la Recherche : quitter l'écran de recherche avec Retour ramène sur Messages (le premier Retour ne ferme que le clavier). Cinquième type d'événement écouté, regardé seulement sur l'onglet Recherche.
- Spam sur Reels : le rechargement de l'onglet juste après une redirection n'est plus pris pour une visionneuse (rien n'est refermé).
- Deux interrupteurs de règle de plus : ouverture sur Messages, retour depuis la recherche.

## 0.6

Un disjoncteur qui ne gêne plus, des interrupteurs par règle, un lancement plus rapide.

- Disjoncteur : il ne compte plus que ce que personne n'a demandé. Un appui sur un onglet bloqué (clic vu sur l'onglet) ou un balayage vers cet onglet n'est jamais compté : on peut marteler Accueil ou Reels sans que le blocage s'arrête. Il se déclenche seulement quand l'application tourne seule : plus de quatre actions non provoquées en 3 s, puis pause de 15 s (avant : trois en 2 s, une minute). Pendant une pause, un appui reste redirigé (le clic prouve qu'un doigt est là).
- Interface : un interrupteur par règle sur l'écran d'accueil (Accueil, Reels, un seul reel, Explorer, champ de Recherche, Retour = quitter), tous activés par défaut, pris en compte à l'événement suivant, sans redémarrer le service.
- Lancement : le contrôle au lancement et à la reprise relit l'onglet actif dès la première fenêtre (neuf tentatives rapprochées, jusqu'à environ 2 s, au lieu de deux), sans attendre une sélection d'onglet. Une redirection instantanée n'est pas possible sans surcouche (D9) : Instagram affiche l'onglet un court instant.
- Recherche : le clic sur le champ est plus robuste (cinq tentatives de 250 ms à 1,3 s, clic sur un parent si le champ n'est pas cliquable, plus de dépendance à l'onglet connu du moteur). L'édition dev affiche un bref message qui dit pourquoi un clic n'a pas abouti (fenêtre absente, champ introuvable, clic refusé).
- Tests : disjoncteur, appuis et balayages rapides, chaque règle coupée ; le rejeu NAV compte les redirections provoquées par un appui sur un onglet déjà affiché.

## 0.5

Le blocage des reels devient le centre de l'application.

- Recherche : à chaque arrivée sur l'onglet, et quand on le retouche alors qu'il est déjà actif (REC-07), le champ de saisie est cliqué (après 350 ms, avec une seconde tentative), ce qui remplace la grille Explorer par l'écran de recherche. Non essayé sur le téléphone.
- Disjoncteur : quand il se déclenche, un message bref dit pourquoi le blocage s'arrête une minute.
- Interface : un écran d'accueil commun aux deux éditions (état du service, règles actives, ce qui reste libre, ce qui n'est pas encore couvert). Dans la dev, l'interrupteur « Blocage » y est, et l'enregistreur (parcours, cas, sessions, réglages) est rangé derrière « Outils de test ».
- Pas couvert, faute de mesures : reels des demandes de messages (D3), Meta AI (D7), Blend (repli « un seul reel »), disposition d'onglets classique.

## 0.4

Le blocage est activé par défaut dans les deux éditions, et l'interface est allégée.

- L'édition de développement bloque comme la normale (même moteur, `EngineHost`) : réglage « Blocage » sur l'écran d'accueil, activé par défaut. Il est mis en pause pendant un enregistrement et pendant un test automatique, pour que les enregistrements montrent ce qu'Instagram fait seul ; il reprend ensuite. Au repos, le service de la dev écoute les quatre types d'événements du moteur (aucun si le blocage est coupé).
- Les deux éditions bloquent : n'activer qu'un seul service à la fois.
- Interface : l'accueil de la normale tient en une phrase et une remarque ; l'accueil de la dev gagne l'interrupteur de blocage et perd les textes d'aide de la carte des tests automatiques ; la liste des parcours n'affiche le nombre de sessions que s'il y en a ; Réglages : textes d'aide raccourcis, informations sur l'appareil en deux lignes.
- Licence GPL-3.0-or-later (`LICENSE`). Tableau des cas mis à jour d'après P04, P05 et les décisions D1 à D10.

## 0.3

Un seul reel : la règle est écrite d'après les parcours P04 et P05 enregistrés sur le A23.

- Un reel reçu en message, ouvert depuis un profil ou depuis un lien se regarde une fois : le passage au reel suivant ferme la visionneuse (Retour).
- Une cellule de la grille de recherche qui ouvre un reel (et pas seulement une vidéo longue) est refermée aussitôt.
- Le service de la normale écoute un quatrième type d'événement, le défilement, mais ne regarde que les conteneurs de pages (`ViewPager`) ; la CI vérifie la liste des types.
- Observations de P04 et P05 dans `docs/OBSERVATIONS.md`, deux fixtures de plus pour le rejeu (`run3-P04`, `run3-P05`).
- Pas encore vérifié : défilement dans une visionneuse ouverte depuis un profil, reels ouverts par un lien ou une notification, et tout ce qui est de la 0.2 (non essayé sur le téléphone).

## 0.2

L'édition normale bloque pour de bon (première version du moteur).

- Les onglets Accueil et Reels renvoient vers Messages, qu'on y touche ou qu'on y glisse ; au lancement et à la reprise, l'onglet affiché est contrôlé.
- Retour depuis la racine des Messages quitte Instagram vers l'écran d'accueil du téléphone (D1), sans boucle.
- Une vidéo ouverte depuis la grille de la recherche est refermée.
- Disjoncteur : trois actions en deux secondes, puis une minute de pause.
- Le service de la normale écoute trois types d'événements (sélection, clic, changement de fenêtre), pas plus ; la CI le vérifie. Toujours aucun texte lu, aucune permission réseau.
- Pas encore : un seul reel pour les cartes de messages, les profils et les liens (il manque les parcours P04 et P05). Non essayé sur le téléphone.
- Les deux éditions écoutent Instagram : désactiver le service de la normale pendant un enregistrement ou un test automatique de la dev.

## 0.1

Première version : l'enregistreur de tests (v0).

- Service d'accessibilité limité à Instagram, silencieux hors enregistrement, sans permission réseau et sans lecture de texte.
- Enregistrement de sessions JSON Lines (événements, marqueurs, snapshots), format décrit dans `docs/FORMAT.md`.
- 107 cas, 10 parcours manuels (Volume bas = cas suivant, Volume haut = snapshot).
- Tests automatiques : un bouton joue seul 20 cas dans Instagram (4 parcours `AUTO-…`) et crée le zip dans Téléchargements.
- Réglages (délai de notification, mode compact, vues non importantes, plafond de taille), export zip.
- Interface sobre : noir et blanc, service sur une ligne, filtres des cas repliés.
- La version s'affiche dans l'app et dans chaque session.
- Deux éditions : **développement** (`LightLock-dev.apk`, version « 0.1-dev » : tout l'outillage de test, même identifiant et même service qu'avant) et **normale** (`LightLock.apk` : l'app réelle, pour l'instant une coque avec l'état du service ; identifiant `…lightlock.normal`, installable à côté).
- Tests automatiques : le champ de recherche est cliqué par son vrai identifiant (`action_bar_search_edit_text`) ; `search_row` appartenait à la boîte de réception. Premières observations du A23 dans `docs/OBSERVATIONS.md`.
- Tests automatiques : plafond de capture porté à 2,5 s et attentes plus longues avant les trois snapshots qui étaient tronqués ; durée estimée plus juste (environ 4 min).
- Début du moteur : le paquet `engine` (logique pure) contient la règle d'onglets (Messages, Recherche et Profil autorisés ; Accueil et Reels renvoient vers Messages) et le disjoncteur, testés sur des extraits des enregistrements du A23 (`app/src/testDev/fixtures/a23`, produits par `scripts/extract-fixture.py`).
