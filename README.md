# LightLock

[![Download for Android](https://img.shields.io/badge/Download%20for%20Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ZerChicken/LightLock/releases/download/debug-latest/LightLock.apk)

Android app that turns Instagram into messaging-only. Offline, zero telemetry, very light.

LightLock est une application Android open source qui ne laisse utilisables dans Instagram que les messages, les profils et la recherche, et qui bloque les reels, sauf un reel envoyé par un ami.

## Installer sur un téléphone Android

1. Appuie sur le bouton vert **Download for Android** depuis le téléphone, puis ouvre le fichier `LightLock.apk` téléchargé.
2. Si Android le demande, autorise ton navigateur à installer des applications inconnues, puis valide l'installation. Une mise à jour s'installe par-dessus la version précédente, sans rien perdre.
3. Android 13 et plus : ouvre **Paramètres > Applications > LightLock**, menu ⋮ en haut à droite, **Autoriser les paramètres restreints**. Sans cela, l'étape suivante est grisée.
4. Ouvre LightLock et appuie sur **Ouvrir les réglages d'accessibilité**, ou va dans **Paramètres > Accessibilité > Applications téléchargées > LightLock**, puis active le service.

Android impose les étapes 2 à 4 à toute application installée hors du Play Store : aucun bouton ne peut les faire à ta place.

Pour installer depuis un ordinateur (débogage USB activé), `scripts/install-android.sh` fait l'installation, autorise les paramètres restreints et peut activer le service.

## État

Projet en phase d'analyse. La première version est un **enregistreur de tests** : il collecte, sur un téléphone réel, ce qu'Instagram expose au service d'accessibilité, cas de test par cas de test. Le moteur de blocage sera écrit à partir de ces enregistrements.

- Aucune permission réseau, aucune télémétrie : la CI vérifie à chaque build que l'APK n'en déclare aucune.
- Android uniquement pour l'instant (iOS ne permet pas ce blocage fin).
- Design : [`docs/DESIGN.md`](docs/DESIGN.md). Format des enregistrements : [`docs/FORMAT.md`](docs/FORMAT.md). Contexte de travail : [`CLAUDE.md`](CLAUDE.md).

## Sécurité de l'APK de test

L'APK publié est signé avec la clé de debug publique du dépôt (`app/debug.keystore`). Cela permet les mises à jour par-dessus l'installation précédente, mais n'importe qui pourrait signer un faux APK avec la même clé : n'installe que le fichier téléchargé depuis ce dépôt. Les versions réelles seront signées avec une clé privée.

## Licence

GPL-3.0-or-later (voir `LICENSE`).
