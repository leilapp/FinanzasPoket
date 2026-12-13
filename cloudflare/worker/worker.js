// Bolsillo: Worker que recibe el respaldo del teléfono y lo guarda en D1.
//
// Configuración en el panel de Cloudflare (Workers & Pages > tu Worker > Settings):
//   - Bindings > Add > D1 database: nombre de variable  DB  → base  bolsillo
//   - Variables and Secrets > Add > tipo Secret: nombre  CLAVE  → la clave que tú inventes
//
// Rutas:
//   GET  /         → prueba rápida, responde "Bolsillo listo" (no muestra datos)
//   GET  /estado   → cuántos registros hay y el último respaldo (pide la clave)
//   POST /respaldo → guarda categorías y movimientos (pide la clave)

const CATEGORY_COLS = ["id", "parent_id", "type", "name", "color", "icon", "sort_order", "system_key", "created_at"];
const MOVEMENT_COLS = [
  "id", "type", "amount_cents", "category_id", "payment_method", "profile", "date",
  "minute_of_day", "note", "source", "source_ref_id", "created_at", "updated_at",
];
const CHUNK = 50; // sentencias por lote

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    try {
      if (request.method === "GET" && url.pathname === "/") {
        return json({ ok: true, mensaje: "Bolsillo listo" });
      }
      if (!env.DB) return json({ ok: false, error: "Falta conectar la base D1 con el nombre DB" }, 500);
      if (!env.CLAVE) return json({ ok: false, error: "Falta crear el secreto CLAVE en el Worker" }, 500);
      if (!(await authorized(request, env.CLAVE))) return json({ ok: false, error: "Clave incorrecta" }, 401);

      if (request.method === "GET" && url.pathname === "/estado") return json(await status(env.DB));
      if (request.method === "POST" && url.pathname === "/respaldo") return json(await backup(request, env.DB));
      return json({ ok: false, error: "Ruta no encontrada" }, 404);
    } catch (e) {
      return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
    }
  },
};

async function backup(request, db) {
  const body = await request.json();
  const categories = Array.isArray(body.categories) ? body.categories : [];
  const movements = Array.isArray(body.movements) ? body.movements : [];
  const stamp = Date.now();

  // Las categorías principales van primero para respetar parent_id.
  categories.sort((a, b) => (a.parent_id == null ? 0 : 1) - (b.parent_id == null ? 0 : 1) || a.id - b.id);

  const statements = [
    ...categories.map((c) => upsert(db, "categories", CATEGORY_COLS, c, stamp, false)),
    ...movements.map((m) => upsert(db, "movements", MOVEMENT_COLS, m, stamp, true)),
  ];
  for (let i = 0; i < statements.length; i += CHUNK) {
    await db.batch(statements.slice(i, i + CHUNK));
  }

  // Lo que ya no viene del teléfono se marca como borrado (no se elimina).
  const removed = await db
    .prepare("UPDATE movements SET deleted_at = ?1 WHERE deleted_at IS NULL AND synced_at < ?1")
    .bind(stamp)
    .run();
  await db
    .prepare("INSERT INTO sync_log (device_name, categories_count, movements_count, created_at) VALUES (?1, ?2, ?3, ?4)")
    .bind(String(body.device || "").slice(0, 100) || null, categories.length, movements.length, stamp)
    .run();

  return {
    ok: true,
    categorias: categories.length,
    movimientos: movements.length,
    marcados_borrados: removed.meta ? removed.meta.changes : 0,
    fecha: stamp,
  };
}

function upsert(db, table, cols, row, stamp, withDeleted) {
  for (const c of cols) if (!(c in row)) throw new Error(`Falta el campo ${c} en ${table}`);
  const all = [...cols, "synced_at"];
  const placeholders = all.map((_, i) => `?${i + 1}`).join(", ");
  const updates = [...cols.filter((c) => c !== "id"), "synced_at"].map((c) => `${c} = excluded.${c}`);
  if (withDeleted) updates.push("deleted_at = NULL");
  const sql = `INSERT INTO ${table} (${all.join(", ")}) VALUES (${placeholders}) ` +
    `ON CONFLICT(id) DO UPDATE SET ${updates.join(", ")}`;
  return db.prepare(sql).bind(...cols.map((c) => row[c] ?? null), stamp);
}

async function status(db) {
  const [c, m, last] = await db.batch([
    db.prepare("SELECT COUNT(*) AS n FROM categories"),
    db.prepare("SELECT COUNT(*) AS n FROM movements WHERE deleted_at IS NULL"),
    db.prepare("SELECT * FROM sync_log ORDER BY id DESC LIMIT 1"),
  ]);
  return { ok: true, categorias: c.results[0].n, movimientos: m.results[0].n, ultimo_respaldo: last.results[0] || null };
}

async function authorized(request, secret) {
  const header = request.headers.get("Authorization") || "";
  const given = header.startsWith("Bearer ") ? header.slice(7) : "";
  const enc = new TextEncoder();
  const [a, b] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(given)),
    crypto.subtle.digest("SHA-256", enc.encode(secret)),
  ]);
  return crypto.subtle.timingSafeEqual(a, b);
}

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8" },
  });
}
