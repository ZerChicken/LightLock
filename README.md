<p align="center"><img src="docs/logo.png" width="128" alt="LightLock"></p>

# LightLock

[![Install on Android](https://img.shields.io/badge/Install%20on%20Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](INSTALL_ANDROID.md)

Android app that turns Instagram into messaging-only and blocks YouTube Shorts. Offline, zero telemetry, very light.

LightLock ne laisse utilisables dans Instagram que les messages, les profils et la recherche. L'onglet Reels ramène sur Messages, l'Accueil ne se défile pas au-delà de « Vous êtes à jour » (il peut aussi être bloqué), et un reel (envoyé par un ami, ouvert depuis un profil ou un lien) se regarde une fois, sans défilement. Dans YouTube, l'onglet Shorts est refermé et un short (étagère de l'Accueil, lien, ami) se regarde une fois. Chaque appli a son menu et son interrupteur.

- **Hors ligne** : aucune permission réseau (la CI le vérifie à chaque build), aucune télémétrie, aucun texte d'Instagram lu.
- **Deux versions** : *normale* (l'application) et *développement* (la normale plus un enregistreur et des tests automatiques, pour mesurer ce qu'Instagram expose). Voir [`INSTALL_ANDROID.md`](INSTALL_ANDROID.md).
- **Android uniquement** : iOS ne permet pas ce blocage fin. Testé sur un Galaxy A23.

Documentation : [`CHANGELOG.md`](CHANGELOG.md), [`docs/DESIGN.md`](docs/DESIGN.md) (comportement et décisions), [`docs/OBSERVATIONS.md`](docs/OBSERVATIONS.md) (mesures), [`docs/FORMAT.md`](docs/FORMAT.md) (enregistrements), [`CLAUDE.md`](CLAUDE.md) (règles de travail).

Les APK publiés sont signés avec la clé de debug publique du dépôt (`app/debug.keystore`) : les mises à jour s'installent par-dessus, mais n'installe que les fichiers publiés ici. Les versions réelles seront signées avec une clé privée.

Licence : GPL-3.0-or-later (voir `LICENSE`).
