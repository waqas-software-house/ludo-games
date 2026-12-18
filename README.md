<div align="center">

<img src="docs/royal_arcade_banner.png" alt="Royal Arcade 3D Banner" width="100%" />

# Royal Arcade 3D

**A luxury, OpenGL ES 3.0 PBR 3D tabletop and casual arcade suite for Android — featuring custom 2–4 player pass-and-play, smart AI, and real-time Firebase multiplayer.**

[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![OpenGL ES 3.0](https://img.shields.io/badge/OpenGL%20ES%203.0-PBR%203D-F5B731?style=for-the-badge&logo=opengl&logoColor=black)](https://www.khronos.org/opengles/)
[![Firebase](https://img.shields.io/badge/Firebase-Firestore%20%26%20Auth-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](https://firebase.google.com)

[Games](#-the-five-3d-games) • [3D Engine](#-ultra-cinematic-3d-pbr-engine) • [Manual Multiplayer](#-manual-multiplayer--ai-studio) • [Build & Release APK](#-building-for-github-release) • [Architecture](#-architecture)

</div>

---

## Overview

**Royal Arcade 3D** brings five classic tabletop and casual games together inside a cohesive, dark-studio Material Design 3 lobby powered by a custom **OpenGL ES 3.0 Physically Based Rendering (PBR)** engine. Jump straight into **instant offline play** with zero login required—including full 2–4 player pass-and-play with custom player studios—or sign in with Google via Jetpack `CredentialManager` to unlock cloud progression, private online rooms, friend invites, and global leaderboards.

---

## The Five 3D Games

| Game | Highlights & Mechanics | Modes |
| :--- | :--- | :--- |
| **Ludo Royal** | Textured 6-sided 3D die, spring-animated pawns, crown finish halos, capture bursts, safe-star tiles, triple-6 rule, and tactical AI | 2P / 3P / 4P Manual Pass-and-Play, vs AI, Custom Mix, Online Rooms |
| **Carrom Board** | Realistic 2D/3D collision physics, baseline striker placement & power drag, Queen + Cover validation, foul penalties, and beveled pocket rims | 2P Singles, 3P Manual, 4P Doubles, vs AI, Custom Seat Studio |
| **Bubble Shooter** | Glossy 3D PBR spheres, dynamic aim-line laser with wall bank bounces, cluster-pop particles, Bomb & Rainbow boosters, progressive stages | Solo Stages & Daily Seeded Challenge |
| **Ball Sort** | Translucent Fresnel 3D glass vials, smooth parabolic ball transfers, multi-step Undo, smart Hint solver, and scaling vial complexity | Progressive Puzzle Tiers & Daily Seeded Challenge |
| **Casual 2048** | Chamfered 3D metallic keycap tiles, crisp numeric textures, smooth slide/merge pop physics, swipe + D-pad controls, Undo & streak tracking | Classic 4×4 & Expanded 5×5 Boards |

---

## Ultra-Cinematic 3D PBR Engine

- **Genuine OpenGL ES 3.0 Pipeline**: Custom Cook-Torrance GGX specular microfacet BRDF, Schlick Fresnel, linear-space sRGB albedo conversion, ACES Filmic tone mapping, clearcoat highlights, and studio image-based reflections (`sampleStudioEnv`).
- **Compose-Native `EGL14` TextureView Renderer**: Runs on a dedicated paced `RenderThread` with lock-synchronized pause/resume lifecycle—preventing `SurfaceView`/`SurfaceSyncGroup` stalls across scrolling lobby cards, dialogs, and rounded containers.
- **Interactive Camera Studio**: Switch smoothly between **Cinematic 3D**, **Top View**, and **Low Angle** presets, with two-finger 360° orbit and pinch-to-zoom during gameplay.
- **4 Luxury Board Themes**: **Mahogany**, **Emerald**, **Obsidian**, and **Marble**, paired with **Dark** and **Light** UI studio themes.
- **Scalable Performance**: Switch between **Low**, **Balanced**, and **Ultra PBR** quality, **30 / 60 FPS** target pacing, and **Battery Saver** mode from any in-game **Settings** menu.

---

## Manual Multiplayer & AI Studio

- **Pre-Game Player Selection**: Launch **2P Manual**, **3P Manual**, **4P Manual**, or open the **Players Studio** directly from the Ludo Royal and Carrom Board cards before a match starts.
- **Independent Per-Seat Configuration**: Customize every seat's **display name**, **avatar emblem**, **color**, **team**, and **Human / AI / Disabled** status.
- **Strict Human Turn Protection**: AI never takes over human seats—each human seat displays active turn badges, manual dice/striker controls, and individual pawn selection pills.
- **Clean Match Lifecycle**: Dedicated **New Game**, **Resume Match**, **Restart**, **Settings**, and **Home** controls via the top bar menu ensure saved match snapshots never override a newly configured manual match.

---

## Offline & Online Ecosystem

- **Zero-Login Offline Mode**: Local stats, XP, match history, board preferences, and per-game **Match Recovery Snapshots** persist automatically via `LocalArcadeStore`.
- **Live Online 3D Arena**: Optional Google Sign-In (`CredentialManager`) connects to **Firebase Firestore** for public & private room codes, friend invites, real-time synced gameplay, and cloud profile backup.
- **Progression Loops**: **Daily Seeded Challenges**, **Royal Cup** multi-round knockout tournaments, **Achievements**, and **Leaderboards**.

---

## Building for GitHub Release

### Prerequisites

- **JDK 11+**
- **Android SDK** (`compileSdk = 37`, `minSdk = 24`)
- Optional for Cloud Arena: Firebase `app/google-services.json` (already pre-wired for the project)
- For Release Signing: an Android upload keystore (`my-upload-key.jks`)

### Quick Local Build

```bash
# 1. Run unit & Robolectric UI tests
./gradlew :app:testDebugUnitTest

# 2. Build installable Debug APK (pre-signed with debug.keystore)
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# 3. Build signed Release APK & AAB (requires upload keystore env vars)
export KEYSTORE_PATH="my-upload-key.jks"
export STORE_PASSWORD="your_store_password"
export KEY_PASSWORD="your_key_password"
./gradlew :app:assembleRelease :app:bundleRelease
# Outputs:
#   app/build/outputs/apk/release/app-release.apk
#   app/build/outputs/bundle/release/app-release.aab
```

### Automated GitHub Releases

This repository includes `.github/workflows/android-release.yml`. Pushing a version tag (e.g., `git tag v1.0.0 && git push origin v1.0.0`) runs `:app:testDebugUnitTest`, builds the APK/AAB, and attaches the artifacts to a GitHub Release automatically.

To enable release signing in GitHub Actions, add these repository secrets under **Settings → Secrets and variables → Actions**:

- `KEYSTORE_BASE64` — Base64-encoded `.jks` keystore (`base64 -w 0 my-upload-key.jks`)
- `STORE_PASSWORD` — Keystore password
- `KEY_PASSWORD` — `upload` key alias password

If release secrets are not configured, the workflow automatically publishes the verified `app-debug.apk` so testers can still install directly from the Release page.

---

## Architecture

```
app/src/main/java/com/example/
├── MainActivity.kt              # Edge-to-edge host, theme & auth root
├── ArcadeNavHost.kt             # Navigation graph & match launch/recovery routing
├── audio/                       # Synthesized SFX & tactile haptic feedback
├── auth/                        # Google Sign-In via Credential Manager & Firebase Auth
├── data/                        # Models, LocalArcadeStore, Firestore ArcadeRepository
├── engine3d/                    # EGL14 TextureView, PbrShaderProgram, MeshFactory, TextureFactory, Camera3DController
├── games/
│   ├── ludo/                    # LudoViewModel, Ludo3DScene, LudoSetupDialog, LudoScreen
│   ├── carrom/                  # CarromViewModel, Carrom3DScene, CarromSetupDialog, CarromScreen
│   ├── bubble/                  # BubbleViewModel, Bubble3DScene, BubbleScreen
│   ├── ballsort/                # BallSortViewModel, BallSort3DScene, BallSortScreen
│   ├── casual2048/              # Casual2048ViewModel, Casual20483DScene, Casual2048Screen
│   └── online/                  # OnlineArenaScreen (rooms, invites, live sync)
└── ui/
    ├── hub/                     # ArcadeHubScreen, quick settings, tournaments, stats, components
    └── theme/                   # Material 3 Color, Typography & Royal Arcade studio palette
```

---

## Testing

Automated JVM & Robolectric coverage in `app/src/test/java/com/example/` verifies:
- Ludo & Carrom 2P/3P/4P pass-and-play turn rotation and non-blocking AI turns
- Bubble Shooter, Ball Sort, and 2048 core engine rules, undo stacks, and seeded generation
- Lobby pre-game manual launch options vs explicit match recovery
- In-game top bar lifecycle controls (`New Game`, `Resume Match`, `Restart`, `Settings`, `Home`)

Run the full test suite with:

```bash
./gradlew :app:testDebugUnitTest
```
