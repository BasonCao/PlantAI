# AI model policy

PlantAI uses a hybrid design: a provider adapter for online species identification and a LiteRT runtime for optional on-device models.

No model weights are bundled in this alpha scaffold. Each downloadable model must have a manifest entry with: model ID, semantic version, task, input dimensions, preprocessing, output labels, quantization, minimum app version, byte size, SHA-256, source URL, license URL, attribution and evaluation notes.

Do not combine raw confidence scores from different models/providers as if calibrated on the same scale. Preserve provider/model provenance and present candidates separately unless a validated calibration/fusion strategy exists.

Offline disease predictions are preliminary visual triage only. Add an unknown class/abstention threshold and avoid treatment recommendations when evidence is weak. Validate on independent field images, not only curated training data.
