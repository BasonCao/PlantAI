# PlantAI

PlantAI is an open-source Android plant companion, built with Kotlin and Jetpack Compose. The long-term product scope includes plant identification, plant disease triage, a Vietnamese plant encyclopedia, personal garden, care reminders, exploration, and hybrid offline/online AI.

## Current status: Alpha

Implemented in the staged source: iOS-style white/mint UI with pastel
action tiles, Discover plant cards, floating pill bottom navigation with a
raised center scan button, camera screen with scan-corner frame and
Identify / Plant Care / Diagnose segmented control, species Details screen
and first-launch onboarding (shown once, flag in DataStore, skippable and
replayable from Settings). Feature packages (`home`, `identification`,
`diagnosis`, `encyclopedia`, `garden`, `care`, `history`, `settings`,
`onboarding`, `update`) sit on `data` / `network` / `ai` layers: Room
(identification history, favorites, My Garden, care tasks), DataStore
settings, Keystore-encrypted user Pl@ntNet API key, CameraX + Photo Picker
with EXIF/resize, Pl@ntNet identification (user key direct, or the default
Cloudflare Worker proxy in `worker/plantnet-proxy/` once deployed), GBIF
taxonomy search/detail/synonyms, LiteRT model manager with SHA-256
verification, disease triage that abstains without a real model,
WorkManager care reminders and JSON backup/restore. Screens show honest
empty states; no fake plants, care metrics or AI results, and no
unlicensed photography (vector placeholder artwork only).

## Signing and in-app updates

Debug and release builds are signed with one **fixed key** whenever the
`RELEASE_STORE_FILE` / `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_ALIAS` /
`RELEASE_KEY_PASSWORD` environment variables are present (CI decodes the
`ANDROID_KEYSTORE_BASE64` secret to a temp file), so every new build
installs directly over the previous one without uninstalling. The debug
build deliberately has no `applicationIdSuffix`. `versionCode` must
increase monotonically with every published build. The app also
self-updates from GitHub Releases (the `releases` list, so pre-release
alphas are included; `releases/latest` would skip them): it downloads the
`.apk` asset, verifies SHA-256 when a checksum asset is present, and opens
the system installer. See `docs/RELEASE.md` for the full signing, release
and update procedure. Keystores, passwords and API keys are never committed.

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
- Camera: CameraX capture + Photo Picker, EXIF-aware resize/compression
- AI runtime: LiteRT model manager (on-demand download, SHA-256, license; no model weights included)
- Online plant identification: Pl@ntNet (user key encrypted with Android Keystore, or default Worker proxy)
- Taxonomy: GBIF-backed lookup (Backbone dataset pinned, synonyms, vernacular names)

## GitHub Actions

- `android-ci.yml`: lint, unit tests and signed debug build on source changes; ignores documentation-only changes.
- `release.yml`: signed release build on `v*` tags or manual dispatch, publishing the APK plus `SHA256SUMS.txt` to the GitHub Release for in-app self-update.

Signing secrets (`ANDROID_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`,
`RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) are supplied through GitHub
Actions secrets only. Artifact pruning keeps only the newest CI artifact
after a successful upload and never deletes GitHub Releases or tags.

## Security and privacy

No API keys, signing keys, or model files are included. Plant photos should remain local unless the user explicitly initiates an online identification request. Provider terms, rate limits, attribution, and image/data licensing must be reviewed before production integration.

## License

Apache-2.0 for original source code in this repository. Third-party libraries, datasets, images, and model weights retain their own licenses and must be audited separately.
