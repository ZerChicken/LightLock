# LightLock

Android app that turns Instagram into a messaging-only app. Offline, zero telemetry, very light.

LightLock est une application Android open source qui ne laisse utilisables dans Instagram que les messages, les profils et la recherche, et qui bloque les reels, sauf un reel envoyé par un ami.

## État

Projet en phase d'analyse. La première version est un **enregistreur de tests** : il collecte, sur un téléphone réel, ce qu'Instagram expose au service d'accessibilité, cas de test par cas de test. Le moteur de blocage sera écrit à partir de ces enregistrements.

- Aucune permission réseau, aucune télémétrie.
- Android uniquement pour l'instant (iOS ne permet pas ce blocage fin).
- Design : [`docs/DESIGN.md`](docs/DESIGN.md). Contexte de travail : [`CLAUDE.md`](CLAUDE.md).

## Installation (développement)

Télécharger l'APK debug produit par la CI (onglet Actions, artefact), l'installer, puis activer le service dans Accessibilité > Applications téléchargées. Sur Android 13 et plus, autoriser d'abord les paramètres restreints dans les infos de l'appli.

## Licence

GPL-3.0-or-later (voir `LICENSE`).
