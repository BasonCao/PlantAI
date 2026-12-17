# PlantAI Pl@ntNet proxy (Cloudflare Worker)

Default identification path for PlantAI users who have not entered their
own Pl@ntNet API key. The Worker holds the owner's key as a secret so it
never ships inside the APK. Users who enter their own key in
Settings → Nhận diện Pl@ntNet call Pl@ntNet directly and bypass this
Worker entirely.

## Status

Source only — **not deployed yet**. Live-testing the default path needs
the owner's Pl@ntNet key set as a Worker secret (below).

## Deploy

```bash
cd worker/plantnet-proxy
wrangler kv namespace create RATE_LIMIT   # then fill the id in wrangler.toml
wrangler secret put PLANTNET_API_KEY      # paste the key when prompted
wrangler deploy
```

Then put the deployed URL (e.g.
`https://plantai-plantnet-proxy.<account>.workers.dev/`) into the app:
either build with `-PplantnetProxyUrl=<url>` (becomes the BuildConfig
default) or paste it in Settings → URL máy chủ nhận diện mặc định.

## Behaviour

- Accepts `POST multipart/form-data` with `images` (1–5 JPEG/PNG,
  ≤10 MB each) and `organs` (`leaf|flower|fruit|bark|auto`).
- Forwards to Pl@ntNet `POST /v2/identify/all` with the secret key,
  `lang=en`, `nb-results=5`, and returns the upstream status/body
  unchanged (including 404 non-plant and 429 quota).
- Rate limits: global 450 identifications/day (below the 500/day free
  quota) and 30/day per IP, counted in KV by UTC day. Over-cap
  requests get HTTP 429 with a message telling the user to add their
  own key.
- Never logs image bytes or the API key.
