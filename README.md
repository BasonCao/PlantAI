# PlantAI

PlantAI is an open-source Android plant companion, built with Kotlin and Jetpack Compose. The long-term product scope includes plant identification, plant disease triage, a Vietnamese plant encyclopedia, personal garden, care reminders, exploration, and hybrid offline/online AI.

## Current status: Alpha — M2 identification

This repository currently contains the Android application foundation and the redesigned iOS-inspired botanical Compose UI (light/dark design system, five tabs: Home, Identify, My Garden, Explore, Settings; theme, components and screens split into `ui/theme`, `ui/components` and `ui/screens`), the Gradle dependency catalog, and GitHub Actions build workflows. Screens show honest empty states where data/AI are not connected yet; botanical placeholder artwork is vector-drawn until licensed plant photography is available. Room persistence (identification history, favorites, My Garden plants and care tasks), DataStore settings and Keystore-encrypted storage of the user-entered Pl@ntNet API key are implemented (M1). CameraX capture, Photo Picker, EXIF/resize/JPEG processing and real Pl@ntNet identification are implemented (M2). Identification is hybrid: a user-entered API key (Keystore-encrypted, direct Pl@ntNet calls) or a Cloudflare Worker proxy holding the default key server-side (`worker/plantnet-proxy/`, source included, **not deployed yet** — until it is deployed and its URL configured, users without their own key are told the default server is not ready). GBIF networking, offline inference, disease models, care notifications and backup are later milestones and are **not yet implemented**.

## Requirements

- Android Studio with a compatible Android Gradle Plugin toolchain
- JDK 17
- Android SDK 35
- Gradle 8.11.1 (CI installs this directly)

Open the project in Android Studio and sync Gradle. To build from a shell with Gradle 8.11.1 installed:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/`.

## Architecture direction

- UI: Jetpack Compose + Material 3
- App structure: feature-oriented packages, MVVM and Clean Architecture boundaries
- Local data: Room + DataStore with feature packages (`feature/home`, `feature/identification`, `feature/diagnosis`, `feature/encyclopedia`, `feature/garden`, `feature/care`, `feature/history`, `feature/settings`) plus `data`, `network` and `ai` layers
- Camera: CameraX preview/capture + Android Photo Picker, EXIF orientation, resize to 1280 px, JPEG compression
- AI runtime: LiteRT (dependency staged; no model weights included)
- Online plant identification: Pl@ntNet adapter (multipart, organ selection, timeout/offline/429/invalid-key handling); hybrid key architecture — user key direct or Worker proxy (`worker/plantnet-proxy/`)
- Taxonomy: GBIF-backed lookup (integration pending)

## GitHub Actions

- `android-ci.yml`: debug build on source changes; ignores documentation-only changes.
- `release.yml`: release build on `v*` tags or manual dispatch. It publishes an unsigned release APK at this stage. Signing is deliberately not enabled until the owner adds a stable keystore through GitHub Actions secrets.

The release workflow does not delete prior artifacts yet. A safe artifact-pruning job will be added only after successful upload and verification, with safeguards to preserve GitHub Releases and tags.

## Security and privacy

No API keys, signing keys, or model files are included. Plant photos should remain local unless the user explicitly initiates an online identification request. Provider terms, rate limits, attribution, and image/data licensing must be reviewed before production integration.

## License

Apache-2.0 for original source code in this repository. Third-party libraries, datasets, images, and model weights retain their own licenses and must be audited separately.
