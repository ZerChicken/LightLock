# Mises à jour

LightLock se met à jour seul quand c'est possible : les **identifiants Instagram, les durées et les défauts des règles** sont des données (`config.json`), qu'on peut corriger sans réinstaller l'APK ni refaire l'activation du service d'accessibilité. Ce qui change le **code** exige toujours une nouvelle APK, et cela ne se fait jamais sans un oui de l'utilisateur.

## Ce que fait l'app

À l'ouverture de l'écran principal (au plus une fois tous les 15 minutes), une requête en lecture seule demande à GitHub le manifeste de la dernière version, et un état s'affiche sous « Service actif » :

| État | Sens |
| --- | --- |
| *À jour · configuration N* | Vérifié : rien de plus récent. |
| *Configuration mise à jour (vN)* | Un `config.json` plus récent a été vérifié et appliqué, sans rien demander. |
| *Mise à jour de l'application nécessaire (X.Y)* | Une fenêtre demande de télécharger et installer l'APK. |
| *Version X.Y disponible* | Une APK plus récente existe mais rien ne l'exige : on peut la toucher pour l'installer, rien ne s'ouvre seul. |
| *Configuration vN abandonnée* | La configuration téléchargée a fait sauter le disjoncteur à répétition : l'app est revenue à celle de l'APK, et ne reprend pas cette version. |
| *Signature invalide…*, *Mise à jour impossible (code)* | Rien n'a été pris. Le code dit pourquoi (`signature`, `hash config.json`, `io`, `http 500`…). |

Un interrupteur en bas de l'accueil coupe les vérifications : plus aucune requête ne part.

## Règles

1. **Une seule adresse** : les *releases* de `ZerChicken/LightLock` sur GitHub (`github.com` et les hôtes `*.githubusercontent.com` vers lesquels GitHub redirige les téléchargements), en HTTPS. Chaque redirection est revérifiée. Tout le code réseau est dans `update/GitHubClient.kt`.
2. **Lecture seule** : une requête GET, sans corps, sans cookie, sans compte ; seuls le nom de l'app et sa version partent dans le `User-Agent`. Rien de ce que l'app sait de l'utilisateur ou d'Instagram ne sort. `scripts/check-network-policy.sh` (CI) échoue si du code réseau apparaît ailleurs, si la classe fait autre chose qu'un GET, ou si une permission réseau autre que `INTERNET` est déclarée.
3. **Tout est signé** : le manifeste est signé en ECDSA (P-256, SHA-256) ; la clé publique est dans l'APK (`UpdateKey.kt`) et rien de téléchargé ne peut la remplacer. Chaque fichier est vérifié contre le hash du manifeste avant d'être lu, puis passe par le lecteur strict (`ConfigParser`) : types, bornes, forme des identifiants. Une configuration ne contient que des nombres, des drapeaux et des identifiants de vues : elle ne peut ni lire un texte, ni parler au réseau, ni ajouter un comportement. Le disjoncteur garde des bornes plancher qu'un fichier ne peut pas franchir, et rien ne peut sonder plus vite que toutes les 100 ms.
4. **Pas de retour en arrière** : le manifeste a un numéro de série qui ne fait que croître (un ancien manifeste, même bien signé, est ignoré) ; une configuration n'est prise que si sa `version` est supérieure à celle en vigueur.
5. **Repli** : une configuration téléchargée qui fait sauter le disjoncteur 3 fois en 10 minutes est abandonnée : la configuration intégrée à l'APK reprend, et cette version n'est plus reprise.
6. **Fichier inconnu = nouvelle APK** : le manifeste liste les fichiers de la version. Si l'un n'est pas connu de l'app (ou demande une app plus récente, `minApp`), l'app ne peut pas l'utiliser : elle propose l'APK entière, et n'applique rien d'autre en attendant.
7. **L'APK n'est jamais installée seule** : l'utilisateur confirme dans la fenêtre de LightLock, puis Android demande lui-même sa confirmation (il ne la demande pas quand il autorise l'app à se mettre à jour sans interaction). Android n'accepte qu'une APK signée par la même clé ; le service d'accessibilité reste activé après une mise à jour.

## Ce qui est une donnée, ce qui est du code

`app/src/main/assets/config.json` (copié tel quel dans la release) :

- `views` : les identifiants des onglets, du champ de recherche, du pager des reels, du pager des onglets, des cases de l'Explorer, de l'encart « Vous êtes à jour ».
- `timings` : toutes les durées du moteur et les limites du disjoncteur ; `host` : limite du fil, délai d'actualisation, silence qui annonce une ouverture, délais du clic sur la recherche.
- `rules` : la position par défaut de chaque interrupteur.
- `version` (entier, à augmenter à chaque changement : la CI refuse sinon) et `minApp` (version de l'app minimale pour comprendre le fichier).

Ce que fait une règle reste dans le code. Si un défaut de règle change, les interrupteurs que l'utilisateur n'a pas touchés (ou qu'il a remis à leur défaut) suivent.

## Publier

Chaque push sur `main` crée une release `build-N` avec les deux APK, `config.json`, `manifest.json` et `manifest.sig`. Pour corriger un identifiant Instagram : modifier `config.json`, augmenter `version`, pousser. Les téléphones la prennent à leur prochaine ouverture de l'app (au plus 15 minutes plus tard, sans réinstallation). La configuration est publiée dès le push, sans étape intermédiaire.

Sans les secrets ci-dessous, la CI signe avec la clé de debug publique et ne publie pas de manifeste : l'app affiche « Aucune mise à jour publiée ».

## Clés

| Secret GitHub | Contenu | Sert à |
| --- | --- | --- |
| `LIGHTLOCK_KEYSTORE_B64` | le keystore PKCS12 (`lightlock-release.p12`) en base64 | signer les APK : Android n'installe une mise à jour que si la clé est la même |
| `LIGHTLOCK_KEYSTORE_PASSWORD` | son mot de passe (clé et keystore) | idem |
| `LIGHTLOCK_UPDATE_KEY` | la clé privée ECDSA (`update-signing-key.pem`) | signer le manifeste |

La CI refuse de publier si la clé de `LIGHTLOCK_UPDATE_KEY` ne correspond pas à la clé publique de `UpdateKey.kt` (elle vérifie la signature comme le fera l'app). Les clés privées ne sont **jamais** dans le dépôt ; en garder une copie (gestionnaire de mots de passe) : perdre le keystore oblige à réinstaller l'app, perdre la clé de manifeste oblige à publier une nouvelle APK avec une nouvelle clé publique.

Le passage de la clé de debug à la clé privée oblige à **désinstaller puis réinstaller une fois** chaque édition (Android refuse une mise à jour signée par une autre clé) ; les sessions et notes de la version de développement sont perdues, les exporter avant.

## Générer les clés (si besoin)

```
openssl ecparam -name prime256v1 -genkey -noout -out update-signing-key.pem
openssl ec -in update-signing-key.pem -pubout -outform DER | base64 -w0     # à coller dans UpdateKey.kt
keytool -genkeypair -keystore lightlock-release.p12 -storetype PKCS12 -alias lightlock \
  -keyalg RSA -keysize 4096 -validity 36500
base64 -w0 lightlock-release.p12                                             # LIGHTLOCK_KEYSTORE_B64
```
L'alias du keystore doit être `lightlock` (`app/build.gradle.kts`).
