// OMEN free-service proxy for Cloudflare Workers.
// Secrets to set in Cloudflare: GROQ_KEY (your Groq key) and APP_TOKEN (any long random text; the same text goes in Config.kt).
const GROQ = "https://api.groq.com/openai/v1";
const ALLOWED = ["/chat/completions", "/models"];
const MAX_TOKENS = 2000;        // cap per request so nobody can ask for huge outputs
const PER_IP_PER_MIN = 40;
const PER_IP_PER_DAY = 400;
const MAX_BODY = 8000000;       // 8 MB (photos are sent as base64)
const hits = new Map();         // best-effort limiter (resets when Cloudflare recycles the worker)

function limited(ip) {
  const now = Date.now();
  const rec = hits.get(ip) || { min: [], day: [] };
  rec.min = rec.min.filter(t => now - t < 60000);
  rec.day = rec.day.filter(t => now - t < 86400000);
  if (rec.min.length >= PER_IP_PER_MIN || rec.day.length >= PER_IP_PER_DAY) { hits.set(ip, rec); return true; }
  rec.min.push(now); rec.day.push(now); hits.set(ip, rec);
  if (hits.size > 5000) hits.clear();
  return false;
}
const json = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: { "content-type": "application/json" } });
const fail = (msg, status) => json({ error: { message: msg } }, status);

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/") return json({ ok: true, service: "omen-proxy" });
    if (!env.GROQ_KEY) return fail("Server is not configured (GROQ_KEY missing)", 500);
    if (env.APP_TOKEN && request.headers.get("x-omen-token") !== env.APP_TOKEN) return fail("Unauthorized", 401);
    const path = url.pathname.replace(/^\/openai\/v1/, "");
    if (!ALLOWED.includes(path)) return fail("Path not allowed", 403);
    const ip = request.headers.get("cf-connecting-ip") || "unknown";
    if (limited(ip)) return fail("Free service limit reached for now. Try again later, or add your own free Groq key in Settings.", 429);
    let body;
    if (request.method === "POST") {
      if ((Number(request.headers.get("content-length")) || 0) > MAX_BODY) return fail("Request too large", 413);
      let j;
      try { j = await request.json(); } catch (e) { return fail("Bad request", 400); }
      if (!j.max_tokens || j.max_tokens > MAX_TOKENS) j.max_tokens = Math.min(j.max_tokens || 800, MAX_TOKENS);
      body = JSON.stringify(j);
    }
    const r = await fetch(GROQ + path, {
      method: request.method,
      headers: { "content-type": "application/json", authorization: "Bearer " + env.GROQ_KEY },
      body,
    });
    return new Response(r.body, { status: r.status, headers: { "content-type": r.headers.get("content-type") || "application/json" } });
  },
};
