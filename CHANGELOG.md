# Changelog

Numérotation `MAJEUR.MINEUR`. La version est `versionName` dans `app/build.gradle.kts` ; chaque build de la CI a en plus son numéro (`versionCode`).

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
- Début du moteur : le paquet `engine` (logique pure, non branchée à un service) contient la règle d'onglets (Messages, Recherche et Profil autorisés ; Accueil et Reels renvoient vers Messages) et le disjoncteur, testés sur des extraits des enregistrements du A23 (`app/src/testDev/fixtures/a23`, produits par `scripts/extract-fixture.py`).
