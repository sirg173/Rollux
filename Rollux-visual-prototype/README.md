# Rollux — visual engine prototype

Native Android/Kotlin prototype for a minimal, offline D6 dice roller.

- Procedural perspective dice drawn with Android Canvas.
- Animated roll with easing and a selected result.
- `SecureRandom` chooses the result before the animation.
- No `INTERNET` permission, analytics, ads, images, video, or third-party runtime libraries.

## Build
Open this folder in Android Studio with JDK 17 and Android SDK 35. Let Gradle sync, then use **Build > Build APK(s)**.

## Honest status
This is an early D6 visual-engine prototype, not a finished application. It has not been compiled or tested on a physical Android device in this environment. It still needs build verification, device testing, animation polish, and additional die shapes (D4/D8/D10/D12/D20/D100) before release.
