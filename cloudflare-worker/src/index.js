const DEFAULT_MODEL = "gemini-3.5-flash-lite";
const DAILY_LIMIT = 25;
const TWO_DAYS_SECONDS = 2 * 24 * 60 * 60; // 172800
const MODEL_PATTERN = /^[a-zA-Z0-9._-]{1,64}$/;
const DEVICE_ID_PATTERN = /^[a-zA-Z0-9._:-]{1,128}$/;

const DAILY_LIMIT_MESSAGE =
  "Aaj ki free AI limit khatam ho gayi. Apni free key daalo Settings me (2 min)";

function jsonResponse(payload, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=UTF-8",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers":
        "Content-Type, X-Device-Id, X-Proxy-Token, Authorization",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      ...extraHeaders,
    },
  });
}

function constantTimeEquals(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  if (ab.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < ab.length; i++) {
    diff |= ab[i] ^ bb[i];
  }
  return diff === 0;
}

function extractProxyToken(request) {
  const direct = request.headers.get("X-Proxy-Token");
  if (direct && direct.trim()) return direct.trim();
  const auth = request.headers.get("Authorization");
  if (auth && auth.toLowerCase().startsWith("bearer ")) {
    return auth.slice(7).trim();
  }
  return "";
}

function utcDateKey(now = new Date()) {
  return now.toISOString().slice(0, 10); // YYYY-MM-DD
}

function nextUtcMidnightIso(now = new Date()) {
  const next = new Date(
    Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + 1)
  );
  return next.toISOString();
}

function buildGeminiPayload(body) {
  if (!body || typeof body !== "object") {
    return { error: "Invalid JSON body." };
  }

  const rawModel =
    typeof body.model === "string" && body.model.trim()
      ? body.model.trim()
      : DEFAULT_MODEL;
  if (!MODEL_PATTERN.test(rawModel)) {
    return { error: "Invalid model name." };
  }

  const payload = {};
  if (Array.isArray(body.contents) && body.contents.length > 0) {
    payload.contents = body.contents;
    if (body.systemInstruction && typeof body.systemInstruction === "object") {
      payload.systemInstruction = body.systemInstruction;
    }
    if (body.generationConfig && typeof body.generationConfig === "object") {
      payload.generationConfig = body.generationConfig;
    }
  } else if (typeof body.prompt === "string" && body.prompt.trim().length > 0) {
    payload.contents = [{ parts: [{ text: body.prompt }] }];
    if (body.systemInstruction && typeof body.systemInstruction === "object") {
      payload.systemInstruction = body.systemInstruction;
    }
    if (body.generationConfig && typeof body.generationConfig === "object") {
      payload.generationConfig = body.generationConfig;
    }
  } else {
    return { error: "Missing 'prompt' (or 'contents') in request body." };
  }

  return { model: rawModel, payload };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "Access-Control-Allow-Origin": "*",
          "Access-Control-Allow-Headers":
            "Content-Type, X-Device-Id, X-Proxy-Token, Authorization",
          "Access-Control-Allow-Methods": "POST, OPTIONS",
        },
      });
    }

    const url = new URL(request.url);
    if (url.pathname !== "/generate") {
      return jsonResponse(
        { error: { code: "NOT_FOUND", message: "Endpoint not found." } },
        404
      );
    }

    if (request.method !== "POST") {
      return jsonResponse(
        { error: { code: "METHOD_NOT_ALLOWED", message: "Use POST /generate." } },
        405
      );
    }

    // Optional shared proxy token check (enforced only when AI_PROXY_TOKEN secret is set).
    const expectedToken =
      typeof env.AI_PROXY_TOKEN === "string" ? env.AI_PROXY_TOKEN.trim() : "";
    if (expectedToken) {
      const providedToken = extractProxyToken(request);
      if (!constantTimeEquals(providedToken, expectedToken)) {
        return jsonResponse(
          { error: { code: "UNAUTHORIZED", message: "Invalid proxy token." } },
          401
        );
      }
    }

    const deviceId = (request.headers.get("X-Device-Id") || "").trim();
    if (!deviceId || !DEVICE_ID_PATTERN.test(deviceId)) {
      return jsonResponse(
        {
          error: {
            code: "MISSING_DEVICE_ID",
            message: "Valid X-Device-Id header is required.",
          },
        },
        400
      );
    }

    if (!env.GEMINI_API_KEY || !String(env.GEMINI_API_KEY).trim()) {
      return jsonResponse(
        {
          error: {
            code: "SERVER_MISCONFIGURED",
            message: "Proxy API key is not configured.",
          },
        },
        500
      );
    }

    if (!env.RATE_LIMIT_KV) {
      return jsonResponse(
        {
          error: {
            code: "SERVER_MISCONFIGURED",
            message: "Rate limit KV store is not configured.",
          },
        },
        500
      );
    }

    let requestBody;
    try {
      requestBody = await request.json();
    } catch {
      return jsonResponse(
        { error: { code: "BAD_REQUEST", message: "Request body must be valid JSON." } },
        400
      );
    }

    const built = buildGeminiPayload(requestBody);
    if (built.error) {
      return jsonResponse(
        { error: { code: "BAD_REQUEST", message: built.error } },
        400
      );
    }

    // Daily per-device rate limit in KV (key: deviceId:YYYY-MM-DD, TTL: 2 days).
    const now = new Date();
    const kvKey = `${deviceId}:${utcDateKey(now)}`;
    const resetAt = nextUtcMidnightIso(now);
    const currentRaw = await env.RATE_LIMIT_KV.get(kvKey);
    const currentCount = Number.parseInt(currentRaw || "0", 10) || 0;

    if (currentCount >= DAILY_LIMIT) {
      return jsonResponse(
        {
          error: {
            code: "DAILY_LIMIT",
            message: DAILY_LIMIT_MESSAGE,
          },
        },
        429,
        {
          "X-RateLimit-Limit": String(DAILY_LIMIT),
          "X-RateLimit-Remaining": "0",
          "X-RateLimit-Reset": resetAt,
        }
      );
    }

    const nextCount = currentCount + 1;
    await env.RATE_LIMIT_KV.put(kvKey, String(nextCount), {
      expirationTtl: TWO_DAYS_SECONDS,
    });

    const remaining = Math.max(0, DAILY_LIMIT - nextCount);
    const rateHeaders = {
      "X-RateLimit-Limit": String(DAILY_LIMIT),
      "X-RateLimit-Remaining": String(remaining),
      "X-RateLimit-Reset": resetAt,
    };

    const geminiUrl = `https://generativelanguage.googleapis.com/v1beta/models/${built.model}:generateContent`;

    try {
      // Never log prompts, device IDs, tokens, or API keys.
      const upstream = await fetch(geminiUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json; charset=UTF-8",
          "x-goog-api-key": String(env.GEMINI_API_KEY).trim(),
        },
        body: JSON.stringify(built.payload),
      });

      const responseText = await upstream.text();
      return new Response(responseText, {
        status: upstream.status,
        headers: {
          "Content-Type": "application/json; charset=UTF-8",
          "Access-Control-Allow-Origin": "*",
          ...rateHeaders,
        },
      });
    } catch {
      return jsonResponse(
        {
          error: {
            code: "UPSTREAM_ERROR",
            message: "Unable to reach Gemini right now. Please try again shortly.",
          },
        },
        502,
        rateHeaders
      );
    }
  },
};
