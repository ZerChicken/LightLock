<p align="center"><img src="docs/logo.png" width="128" alt="LightLock"></p>

# LightLock

[![Install on Android](https://img.shields.io/badge/Install%20on%20Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](INSTALL_ANDROID.md)

Android app that turns Instagram into messaging-only. Zero telemetry, read-only network (its own GitHub releases, to update itself), very light.

LightLock ne laisse utilisables dans Instagram que les messages, les profils et la recherche. L'onglet Reels ramène sur Messages, l'Accueil ne se défile pas au-delà de « Vous êtes à jour » (il peut aussi être bloqué), et un reel (envoyé par un ami, ouvert depuis un profil ou un lien) se regarde une fois, sans défilement.

- **Réseau minimal** : une seule permission, `INTERNET`, pour lire les releases de ce dépôt (config et APK signées, [`docs/UPDATES.md`](docs/UPDATES.md)) ; rien n'est jamais envoyé, la CI vérifie à chaque build que le code réseau tient dans une classe en lecture seule. Aucune télémétrie, aucun texte d'Instagram lu. Un interrupteur coupe les vérifications.
- **Deux versions** : *normale* (l'application) et *développement* (la normale plus un enregistreur et des tests automatiques, pour mesurer ce qu'Instagram expose). Voir [`INSTALL_ANDROID.md`](INSTALL_ANDROID.md).
- **Android uniquement** : iOS ne permet pas ce blocage fin. Testé sur un Galaxy A23.

Documentation : [`CHANGELOG.md`](CHANGELOG.md), [`docs/UPDATES.md`](docs/UPDATES.md) (mises à jour), [`docs/DESIGN.md`](docs/DESIGN.md) (comportement et décisions), [`docs/OBSERVATIONS.md`](docs/OBSERVATIONS.md) (mesures), [`docs/FORMAT.md`](docs/FORMAT.md) (enregistrements), [`CLAUDE.md`](CLAUDE.md) (règles de travail).

Les APK publiés ici sont signés par la clé privée du propriétaire ; les mises à jour (configuration et APK) sont vérifiées par une signature dont la clé publique est dans l'app. N'installe que les fichiers publiés ici. Un build fait sans ces secrets (clone, pull request) est signé avec la clé de debug publique `app/debug.keystore`.

Licence : GPL-3.0-or-later (voir `LICENSE`).
