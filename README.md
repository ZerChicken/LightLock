<p align="center"><img src="docs/logo.png" width="128" alt="LightLock"></p>

# LightLock

**Keep the best of Instagram and YouTube. Lose the endless scroll.**

LightLock is a free, open-source Android app that stops the infinite scrolling of reels and Shorts *inside* the real Instagram and YouTube apps. Your messages, your profile and what you came for keep working.

[![Download from GitHub](https://img.shields.io/badge/Download-GitHub-3DDC84?style=for-the-badge&logo=github&logoColor=white)](https://github.com/ZerChicken/LightLock/releases/latest/download/LightLock.apk)
![Google Play: coming soon](https://img.shields.io/badge/Google%20Play-coming%20soon-lightgrey?style=for-the-badge&logo=googleplay&logoColor=white)

## What you get

### Instagram becomes a messaging app

- **Messages first**: Instagram opens on your messages, and Back from there leaves the app.
- **Reels, one at a time**: a reel a friend sent you, or one opened from a profile, a link or your saved and liked videos, plays once. Then the scrolling is off.
- **No reels tab**: tapping it takes you back to Messages. The Explore viewer is closed too.
- **Home, your way**: the feed stops at "You're all caught up" (past that, it goes back to the top), or you can block Home entirely.
- **Search stays**: the search field opens straight away.

### YouTube, same idea

- The Shorts tab closes and sends you back to Home.
- A Short opened from the Home shelf, a link or a friend plays once, with no swiping to the next one.
- Everything else in YouTube is untouched.

### Yours to tune

Every app has its own switch, and every rule can be turned off or on. Nothing is blocked that you did not choose.

**Coming soon:** TikTok and Snapchat.

## Private by design

- **No internet permission.** LightLock cannot send anything anywhere (checked at every build).
- **No telemetry, no ads, no account, no tracking.**
- **It never reads any text** on your screen: no messages, names or captions. It only looks at which screen is open.
- **Open source**, GPL-3.0-or-later. Read the code yourself.

See the [privacy policy](https://zerchicken.github.io/LightLock/).

## Download

| Where | How |
| --- | --- |
| **GitHub** | [Download the latest APK](https://github.com/ZerChicken/LightLock/releases/latest/download/LightLock.apk), then follow the [install guide](INSTALL_ANDROID.md). |
| **Google Play** | Coming soon. |

Android 8.0 or later. Tested on a Samsung Galaxy A23. Android only: iOS does not allow this kind of control.

## For contributors

A development edition adds a recorder and automatic tests to measure what the apps expose (see the [install guide](INSTALL_ANDROID.md)). Design notes, measurements and working rules (currently in French): [`docs/DESIGN.md`](docs/DESIGN.md), [`docs/OBSERVATIONS.md`](docs/OBSERVATIONS.md), [`docs/FORMAT.md`](docs/FORMAT.md), [`CHANGELOG.md`](CHANGELOG.md), [`CLAUDE.md`](CLAUDE.md).

## Licence

GPL-3.0-or-later, see [`LICENSE`](LICENSE).

LightLock is independent and is not affiliated with Instagram, Meta, YouTube or Google. Their names are used only to say which apps it works with.
