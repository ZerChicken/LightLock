# LightLock

[![Download for Android](https://img.shields.io/badge/Download%20for%20Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ZerChicken/LightLock/releases/latest/download/LightLock.apk)
[![Install with Obtainium](https://img.shields.io/badge/Install%20with-Obtainium-6750A4?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.zerchicken.lightlock%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FZerChicken%2FLightLock%22%2C%22author%22%3A%22ZerChicken%22%2C%22name%22%3A%22LightLock%22%7D)

Android app that turns Instagram into messaging-only. Offline, zero telemetry, very light.

LightLock est une application Android open source qui ne laisse utilisables dans Instagram que les messages, les profils et la recherche, et qui bloque les reels, sauf un reel envoyé par un ami.

## Installer sur un téléphone Android

Deux voies, au choix. Dans les deux cas, installe la dernière version par-dessus la précédente pour garder tes réglages.

**A. Avec Obtainium (recommandé si Play Protect bloque le fichier).**
1. Installe [Obtainium](https://github.com/ImranR98/Obtainium/releases) une fois (il est aussi sur F-Droid).
2. Depuis le téléphone, appuie sur le bouton violet **Install with Obtainium** ci-dessus, puis **Ajouter** et **Installer**.
3. Obtainium propose ensuite les mises à jour tout seul.

**B. Avec le fichier APK.** Appuie sur le bouton vert **Download for Android**, ouvre `LightLock.apk`, autorise le navigateur à installer des applications inconnues si Android le demande, puis valide.

Ensuite, dans les deux cas :
1. Android 13 et plus : **Paramètres > Applications > LightLock**, menu ⋮ en haut à droite, **Autoriser les paramètres restreints**. Sans cela, l'étape suivante est grisée.
2. Ouvre LightLock et appuie sur **Ouvrir les réglages d'accessibilité** (ou va dans **Paramètres > Accessibilité > Applications téléchargées > LightLock**), puis active le service.

Android impose ces étapes à toute application installée hors du Play Store : aucun bouton ne peut les faire à ta place.

### Si Google Play Protect affiche « Appli bloquée pour protéger votre appareil »

Google bloque les applis qui déclarent un service d'accessibilité quand elles arrivent par un navigateur, une messagerie ou un gestionnaire de fichiers, ce qui est le cas de la voie B. Le contenu de l'APK n'y change rien. Options :
- Passer par la voie A : Google indique que les magasins d'applications tiers ne sont pas concernés. Cela n'est pas vérifié pour Obtainium sur tous les téléphones.
- Désactiver temporairement l'analyse : Play Store, ton profil, Play Protect, l'engrenage, « Analyser les applications avec Play Protect ». Installe, puis réactive-la.
- Installer depuis un ordinateur (débogage USB activé) avec `scripts/install-android.sh`. Il installe, autorise les paramètres restreints et, avec `--enable-service`, peut activer le service.

## État

Projet en phase d'analyse. La première version est un **enregistreur de tests** : il collecte, sur un téléphone réel, ce qu'Instagram expose au service d'accessibilité, cas de test par cas de test. Le moteur de blocage sera écrit à partir de ces enregistrements.

- Aucune permission réseau, aucune télémétrie : la CI vérifie à chaque build que l'APK n'en déclare aucune.
- Android uniquement pour l'instant (iOS ne permet pas ce blocage fin).
- Design : [`docs/DESIGN.md`](docs/DESIGN.md). Format des enregistrements : [`docs/FORMAT.md`](docs/FORMAT.md). Contexte de travail : [`CLAUDE.md`](CLAUDE.md).

## Sécurité de l'APK de test

L'APK publié est signé avec la clé de debug publique du dépôt (`app/debug.keystore`). Cela permet les mises à jour par-dessus l'installation précédente, mais n'importe qui pourrait signer un faux APK avec la même clé : n'installe que le fichier publié par ce dépôt. Les versions réelles seront signées avec une clé privée.

## Licence

GPL-3.0-or-later (voir `LICENSE`).
