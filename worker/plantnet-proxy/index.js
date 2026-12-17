// PlantAI Pl@ntNet proxy — Cloudflare Worker.
//
// Holds the default Pl@ntNet API key as a Worker secret
// (PLANTNET_API_KEY) so the key never ships inside the APK.
// The Android app POSTs multipart `images` + `organs` here when the
// user has not entered their own key; users with their own key call
// Pl@ntNet directly and never touch this Worker.
//
// Limits (free Pl@ntNet tier is 500 identifications/day):
//   - global cap: stop at DAILY_CAP (default 450) identifications/day
//   - per-IP cap: PER_IP_DAILY_CAP (default 30) identifications/day
// Counters live in the RATE_LIMIT KV namespace when bound; without KV
// they fall back to per-isolate memory (best effort only — bind KV in
// production, see README).
//
// Never logs image bytes or the API key. Upstream status codes
// (including 429) are passed through unchanged for the app to handle.

const PLANTNET_URL =
  "https://my-api.plantnet.org/v2/identify/all?lang=en&include-related-images=false&nb-results=5";
const VALID_ORGANS = new Set(["leaf", "flower", "fruit", "bark", "auto"]);
const MAX_IMAGE_BYTES = 10 * 1024 * 1024;

const memoryCounters = new Map();

async function bumpCounter(env, key) {
  if (env.RATE_LIMIT) {
    const current = parseInt((await env.RATE_LIMIT.get(key)) || "0", 10);
    const next = current + 1;
    // Expire a little after the UTC day ends.
    await env.RATE_LIMIT.put(key, String(next), { expirationTtl: 60 * 60 * 30 });
    return next;
  }
  const next = (memoryCounters.get(key) || 0) + 1;
  memoryCounters.set(key, next);
  return next;
}

function jsonError(status, message) {
  return new Response(JSON.stringify({ error: message }), {
    status,
    headers: { "content-type": "application/json" },
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "access-control-allow-origin": "*",
          "access-control-allow-methods": "POST, OPTIONS",
          "access-control-allow-headers": "content-type",
        },
      });
    }
    if (request.method !== "POST") {
      return jsonError(405, "Only POST is supported.");
    }
    if (!env.PLANTNET_API_KEY) {
      return jsonError(503, "Proxy is not configured yet.");
    }

    const contentType = request.headers.get("content-type") || "";
    if (!contentType.includes("multipart/form-data")) {
      return jsonError(400, "Expected multipart/form-data with images and organs.");
    }

    let form;
    try {
      form = await request.formData();
    } catch {
      return jsonError(400, "Could not parse multipart body.");
    }
    const images = form.getAll("images").filter((v) => typeof v !== "string");
    const organs = form.getAll("organs").map((v) => String(v));
    if (images.length === 0 || images.length > 5) {
      return jsonError(400, "Send 1-5 images of the same plant.");
    }
    for (const image of images) {
      if (image.size > MAX_IMAGE_BYTES) {
        return jsonError(413, "Image too large (max 10 MB).");
      }
      if (!["image/jpeg", "image/png"].includes(image.type)) {
        return jsonError(400, "Only JPEG or PNG images are accepted.");
      }
    }
    const safeOrgans = images.map((_, i) =>
      VALID_ORGANS.has(organs[i]) ? organs[i] : "auto"
    );

    const day = new Date().toISOString().slice(0, 10); // UTC day
    const dailyCap = parseInt(env.DAILY_CAP || "450", 10);
    const perIpCap = parseInt(env.PER_IP_DAILY_CAP || "30", 10);
    const ip = request.headers.get("cf-connecting-ip") || "unknown";

    const globalCount = await bumpCounter(env, `global:${day}`);
    if (globalCount > dailyCap) {
      return jsonError(
        429,
        "Daily identification quota for the default server is reached. Try again after 00:00 UTC or add your own Pl@ntNet key in Settings."
      );
    }
    const ipCount = await bumpCounter(env, `ip:${day}:${ip}`);
    if (ipCount > perIpCap) {
      return jsonError(
        429,
        "Too many identifications from this device today. Try again after 00:00 UTC or add your own Pl@ntNet key in Settings."
      );
    }

    const upstreamForm = new FormData();
    images.forEach((image, i) => {
      upstreamForm.append("images", image, image.name || `plant_${i}.jpg`);
      upstreamForm.append("organs", safeOrgans[i]);
    });

    let upstream;
    try {
      upstream = await fetch(
        `${PLANTNET_URL}&api-key=${encodeURIComponent(env.PLANTNET_API_KEY)}`,
        { method: "POST", body: upstreamForm }
      );
    } catch {
      return jsonError(502, "Could not reach Pl@ntNet.");
    }

    const body = await upstream.arrayBuffer();
    return new Response(body, {
      status: upstream.status,
      headers: {
        "content-type":
          upstream.headers.get("content-type") || "application/json",
      },
    });
  },
};
