const heartbeatPath = "/api/v1/presence/heartbeat";
const summaryPath = "/api/v1/presence/summary";
const activeWindow = 3 * 60 * 1000;
const dayLength = 24 * 60 * 60 * 1000;

function reply(body, status = 200) {
  return Response.json(body, { status, headers: { "Cache-Control": "no-store" } });
}

export default {
  fetch(request, env) {
    const { pathname } = new URL(request.url);
    if (!((request.method === "POST" && pathname === heartbeatPath) ||
          (request.method === "GET" && pathname === summaryPath))) {
      return reply({ error: "not_found" }, 404);
    }
    return env.PRESENCE.get(env.PRESENCE.idFromName("public")).fetch(request);
  }
};

async function readHeartbeat(request) {
  const reader = request.body?.getReader();
  if (!reader) return null;
  const decoder = new TextDecoder("utf-8", { fatal: true });
  let body = "";
  let bytes = 0;
  try {
    for (;;) {
      const chunk = await reader.read();
      if (chunk.done) break;
      bytes += chunk.value.byteLength;
      if (bytes > 512) { await reader.cancel(); return null; }
      body += decoder.decode(chunk.value, { stream: true });
    }
    const value = JSON.parse(body + decoder.decode());
    const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
    const version = /^\d{1,4}\.\d{1,4}\.\d{1,4}(?:[-_][a-zA-Z0-9]{1,20})?$/;
    if (!value || Object.keys(value).length !== 3 ||
        typeof value.sessionId !== "string" || !uuid.test(value.sessionId) ||
        typeof value.version !== "string" || !version.test(value.version) ||
        value.platform !== "android") return null;
    return value;
  } catch {
    return null;
  }
}

export class Presence {
  constructor(ctx) {
    this.storage = ctx.storage;
    this.sql = ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS sessions (id TEXT PRIMARY KEY, version TEXT NOT NULL, platform TEXT NOT NULL, seen INTEGER NOT NULL)");
    this.sql.exec("CREATE INDEX IF NOT EXISTS sessions_seen ON sessions(seen)");
  }

  async fetch(request) {
    if (request.method === "POST") {
      const value = await readHeartbeat(request);
      if (!value) return reply({ error: "invalid_heartbeat" }, 400);
      const now = Date.now();
      this.sql.exec(
        "INSERT INTO sessions VALUES (?, ?, ?, ?) ON CONFLICT(id) DO UPDATE SET version = excluded.version, platform = excluded.platform, seen = excluded.seen",
        value.sessionId, value.version, value.platform, now
      );
      if (await this.storage.getAlarm() == null) await this.storage.setAlarm(now + 60 * 60 * 1000);
    }
    const now = Date.now();
    const today = Math.floor(now / dayLength) * dayLength;
    const onlineCount = this.sql.exec("SELECT count(*) AS count FROM sessions WHERE seen >= ?", now - activeWindow).one().count;
    const activeToday = this.sql.exec("SELECT count(*) AS count FROM sessions WHERE seen >= ?", today).one().count;
    return reply({ onlineCount, activeToday, serverTime: now });
  }

  async alarm() {
    const now = Date.now();
    this.sql.exec("DELETE FROM sessions WHERE seen < ?", now - dayLength);
    if (this.sql.exec("SELECT 1 FROM sessions LIMIT 1").toArray().length) {
      await this.storage.setAlarm(now + 60 * 60 * 1000);
    }
  }
}
