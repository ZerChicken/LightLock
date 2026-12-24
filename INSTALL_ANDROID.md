# Install LightLock on Android

[![Download LightLock](https://img.shields.io/badge/Download-LightLock.apk-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ZerChicken/LightLock/releases/latest/download/LightLock.apk)

1. **Download** the APK, then tap the file to install it. If Android asks, allow your browser to install apps.
2. **"App blocked to protect your device"?** Play Store > your profile > Play Protect > ⚙ > turn off "Scan apps with Play Protect". Install again, then turn it back on.
3. **Android 13 or later:** Settings > Apps > LightLock > ⋮ > **Allow restricted settings**.
4. **Turn the service on:** Settings > Accessibility > Downloaded apps > LightLock > on. LightLock first shows what it does and asks for your agreement.

**Update:** repeat step 1, over the old version. The APKs on GitHub are signed with the repository's public debug key so that each build installs over the previous one.

**Still blocked?** Install from a computer with USB debugging on: `scripts/install-android.sh --normal --enable-service`.

## Development edition

For contributors: the same app plus a recorder, test cases and automatic tests. It installs next to the normal one (`zerchicken.lightlock.dev`).

[![Development edition](https://img.shields.io/badge/Development%20edition-F59E0B?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ZerChicken/LightLock/releases/latest/download/LightLock-dev.apk)

Both editions limit Instagram and YouTube: **turn on only one service at a time**. To record tests with the development edition, first turn off the normal one (Accessibility > Downloaded apps > LightLock > off). Its steps are the same, and its service is called "LightLock (enregistreur)". Without the USB script: `scripts/install-android.sh --enable-service`.
