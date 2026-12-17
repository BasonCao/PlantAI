# PlantAI

PlantAI is an open-source Android plant companion, built with Kotlin and Jetpack Compose. The long-term product scope includes plant identification, plant disease triage, a Vietnamese plant encyclopedia, personal garden, care reminders, exploration, and hybrid offline/online AI.

## Current status: Alpha foundation

This repository currently contains the Android application foundation, Vietnamese Compose UI shell, navigation tabs, Gradle dependency catalog, and GitHub Actions build workflows. Camera capture, gallery import, PlantNet API, offline inference, Room persistence, disease models, care scheduling, and backup are planned milestones and are **not yet implemented**.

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
- Local data: Room + DataStore (dependencies staged; repositories/schema are next milestone)
- Camera: CameraX (dependency staged)
- AI runtime: LiteRT (dependency staged; no model weights included)
- Online plant identification: provider adapter for Pl@ntNet (integration pending)
- Taxonomy: GBIF-backed lookup (integration pending)

## GitHub Actions

- `android-ci.yml`: debug build on source changes; ignores documentation-only changes.
- `release.yml`: release build on `v*` tags or manual dispatch. It publishes an unsigned release APK at this stage. Signing is deliberately not enabled until the owner adds a stable keystore through GitHub Actions secrets.

The release workflow does not delete prior artifacts yet. A safe artifact-pruning job will be added only after successful upload and verification, with safeguards to preserve GitHub Releases and tags.

## Security and privacy

No API keys, signing keys, or model files are included. Plant photos should remain local unless the user explicitly initiates an online identification request. Provider terms, rate limits, attribution, and image/data licensing must be reviewed before production integration.

## License

Apache-2.0 for original source code in this repository. Third-party libraries, datasets, images, and model weights retain their own licenses and must be audited separately.
