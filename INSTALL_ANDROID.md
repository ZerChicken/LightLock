# Installer LightLock sur Android

Deux versions, installables ensemble :

[![Version normale](https://img.shields.io/badge/Version%20normale-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ZerChicken/LightLock/releases/latest/download/LightLock.apk)
L'application elle-même.

[![Version de développement](https://img.shields.io/badge/Version%20de%20d%C3%A9veloppement-F59E0B?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ZerChicken/LightLock/releases/latest/download/LightLock-dev.apk)
En plus : les cas de test, les parcours, les tests automatiques et l'enregistreur.

1. **Télécharge** l'APK avec le bouton de ton choix, puis touche le fichier pour l'installer. Si Android le demande, autorise le navigateur à installer des applis.
2. **« Appli bloquée pour protéger votre appareil » ?** Play Store > ton profil > Play Protect > ⚙ > désactive « Analyser les applications avec Play Protect ». Réinstalle, puis réactive-le.
3. **Android 13 ou plus :** Paramètres > Applications > LightLock (ou LightLock Dev) > ⋮ > **Autoriser les paramètres restreints**.
4. **Active le service :** Paramètres > Accessibilité > Applications téléchargées > LightLock (ou LightLock (enregistreur)) > activer.

**Les deux versions bloquent Instagram.** N'active qu'un seul service à la fois : pour enregistrer des tests avec la version de développement, désactive d'abord celui de la version normale (Accessibilité > Applications téléchargées > LightLock > désactiver).

**Mise à jour :** la configuration (identifiants Instagram, durées) se met à jour seule à l'ouverture de l'appli ; une nouvelle version de l'appli est proposée dans une fenêtre (Android demande aussi sa confirmation). À défaut, refais l'étape 1, par-dessus l'ancienne version. Détails : [`docs/UPDATES.md`](docs/UPDATES.md).

**Toujours bloqué ?** Installe depuis un ordinateur, débogage USB activé : `scripts/install-android.sh --enable-service` (développement) ou `scripts/install-android.sh --normal --enable-service` (normale).
