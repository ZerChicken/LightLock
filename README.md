# LightLock

[![Install on Android](https://img.shields.io/badge/Install%20on%20Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](INSTALL_ANDROID.md)

Android app that turns Instagram into messaging-only. Offline, zero telemetry, very light.

LightLock est une application Android open source qui ne laisse utilisables dans Instagram que les messages, les profils et la recherche, et qui bloque les reels, sauf un reel envoyé par un ami.

**Installation :** voir le [guide d'installation Android](INSTALL_ANDROID.md).

## État

Projet en phase d'analyse. La première version est un **enregistreur de tests** : il collecte, sur un téléphone réel, ce qu'Instagram expose au service d'accessibilité, cas de test par cas de test. Le moteur de blocage sera écrit à partir de ces enregistrements.

- Aucune permission réseau, aucune télémétrie : la CI vérifie à chaque build que l'APK n'en déclare aucune.
- Android uniquement pour l'instant (iOS ne permet pas ce blocage fin).
- Design : [`docs/DESIGN.md`](docs/DESIGN.md). Format des enregistrements : [`docs/FORMAT.md`](docs/FORMAT.md). Contexte de travail : [`CLAUDE.md`](CLAUDE.md).

## Sécurité de l'APK de test

L'APK publié est signé avec la clé de debug publique du dépôt (`app/debug.keystore`). Cela permet les mises à jour par-dessus l'installation précédente, mais n'importe qui pourrait signer un faux APK avec la même clé : n'installe que le fichier publié par ce dépôt. Les versions réelles seront signées avec une clé privée.

## Licence

GPL-3.0-or-later (voir `LICENSE`).
