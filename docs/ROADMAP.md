# PlantAI implementation roadmap

## M0 — Project foundation (done)
- Kotlin/Compose Android shell, Vietnamese navigation tabs.
- Gradle version catalog and CI debug build.
- Release workflow scaffold; signing intentionally deferred pending owner keystore.

## M1 — Architecture and storage (done, alpha02)
- Feature packages: home, identification, diagnosis, encyclopedia, garden, care, history, settings, plus data/network/ai layers; iOS-inspired botanical design system (light/dark, foldable-adaptive).
- Room entities/DAOs for identifications, garden plants, care tasks and favorites; history, favorites and My Garden (add/edit/delete, care schedule) run on real local data.
- DataStore settings (theme, care notifications, model manifest URL); Pl@ntNet API key entered by the user and encrypted with Android Keystore.
- Backup/export/import moved to M7.

## M2 — Plant identification (done, alpha03)
- CameraX preview/capture with runtime permission, Android Photo Picker.
- Image normalization: EXIF orientation, resize to 1280 px, JPEG compression, invalid-image errors.
- Pl@ntNet real API (multipart images+organs, timeout, offline, HTTP 429/401/403/404/400 handling), candidate list with confidence, history saving, favorite and save-to-garden.
- Hybrid key architecture: user-entered key stored Keystore-encrypted for direct calls, or Cloudflare Worker proxy (`worker/plantnet-proxy/`) holding the default key as a server secret with daily/per-IP caps below the 500/day free quota. Worker source is in-repo but **not deployed yet**; live-testing the default path needs the owner's key set as a Worker secret.
- GBIF taxonomy lookup follows in M3.

## M3 — Offline AI
- Model manager with manifest, version, size, SHA-256 and license metadata.
- LiteRT inference abstraction and interpreter lifecycle.
- Download-on-demand, integrity verification, storage controls and inference benchmarks.
- Do not ship model weights until license and redistribution rights are verified.

## M4 — Disease triage
- Disease model interface, class mapping and per-class calibration.
- Unknown/low-confidence state, image quality gate and safety guidance.
- Explicitly label output as preliminary visual triage, not definitive diagnosis.

## M5 — Encyclopedia and Explore
- GBIF taxonomy lookup, Vietnamese aliases/local content pack, source attribution.
- Offline cache, search, favorites, related species.

## M6 — Garden and Care
- User-owned plant records, care schedules, WorkManager notifications.
- Growth photo timeline, care logs, disease history.

## M7 — Release hardening
- Unit/UI/instrumentation tests, offline/error/rate-limit tests.
- Stable keystore stored as GitHub Actions secrets; signed APK verification.
- Privacy review, dependency/model/dataset license audit, release notes.
