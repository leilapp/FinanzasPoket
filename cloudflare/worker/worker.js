// Bolsillo: Worker que recibe el respaldo del teléfono y lo guarda en D1.
//
// Configuración en el panel de Cloudflare (Workers & Pages > tu Worker > Settings):
//   - Bindings > Add > D1 database: nombre de variable  DB  → base  bolsillo
//   - Variables and Secrets > Add > tipo Secret: nombre  CLAVE  → la clave que tú inventes
//
// Rutas:
//   GET  /         → prueba rápida, responde "Bolsillo listo" (no muestra datos)
//   GET  /estado   → cuántos registros hay y el último respaldo (pide la clave)
//   POST /respaldo → guarda categorías, préstamos, pagos y movimientos (pide la clave)

// Tablas en el orden en que se insertan (padres antes que hijos).
// softDelete: lo que ya no viene del teléfono se marca con deleted_at (nunca se elimina).
const TABLES = [
  { name: "categories", softDelete: false,
    cols: ["id", "parent_id", "type", "name", "color", "icon", "sort_order", "system_key", "created_at"] },
  { name: "loans", softDelete: true,
    cols: ["id", "direction", "person_name", "phone", "principal_cents", "start_date", "monthly_rate", "frequency",
      "installment_capital_cents", "first_due_date", "profile", "notes", "status", "closed_date", "created_at", "updated_at"] },
  { name: "loan_payments", softDelete: true,
    cols: ["id", "loan_id", "type", "date", "amount_cents", "interest_cents", "capital_cents", "balance_after_cents",
      "interest_carry_after_cents", "installment_number", "payment_method", "note", "created_at"] },
  { name: "movements", softDelete: true,
    cols: ["id", "type", "amount_cents", "category_id", "payment_method", "profile", "date", "minute_of_day",
      "note", "source", "source_ref_id", "created_at", "updated_at"] },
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
  const input = body && typeof body.tables === "object" && body.tables ? body.tables : {};
  const stamp = Date.now();
  const rowsOf = (name) => (Array.isArray(input[name]) ? input[name] : []);

  // Categorías principales primero para respetar parent_id.
  rowsOf("categories").sort((a, b) => (a.parent_id == null ? 0 : 1) - (b.parent_id == null ? 0 : 1) || a.id - b.id);

  const statements = [];
  for (const t of TABLES) {
    for (const row of rowsOf(t.name)) statements.push(upsert(db, t, row, stamp));
  }
  for (let i = 0; i < statements.length; i += CHUNK) {
    await db.batch(statements.slice(i, i + CHUNK));
  }

  const result = { ok: true, fecha: stamp, tablas: {}, marcados_borrados: {} };
  for (const t of TABLES) {
    result.tablas[t.name] = rowsOf(t.name).length;
    if (!t.softDelete) continue;
    const r = await db
      .prepare(`UPDATE ${t.name} SET deleted_at = ?1 WHERE deleted_at IS NULL AND synced_at < ?1`)
      .bind(stamp)
      .run();
    result.marcados_borrados[t.name] = r.meta ? r.meta.changes : 0;
  }
  await db
    .prepare("INSERT INTO sync_log (device_name, categories_count, movements_count, created_at) VALUES (?1, ?2, ?3, ?4)")
    .bind(String(body.device || "").slice(0, 100) || null, result.tablas.categories, result.tablas.movements, stamp)
    .run();
  return result;
}

function upsert(db, { name: table, cols, softDelete }, row, stamp) {
  for (const c of cols) if (!(c in row)) throw new Error(`Falta el campo ${c} en ${table}`);
  const all = [...cols, "synced_at"];
  const placeholders = all.map((_, i) => `?${i + 1}`).join(", ");
  const updates = [...cols.filter((c) => c !== "id"), "synced_at"].map((c) => `${c} = excluded.${c}`);
  if (softDelete) updates.push("deleted_at = NULL");
  const sql = `INSERT INTO ${table} (${all.join(", ")}) VALUES (${placeholders}) ` +
    `ON CONFLICT(id) DO UPDATE SET ${updates.join(", ")}`;
  return db.prepare(sql).bind(...cols.map((c) => row[c] ?? null), stamp);
}

async function status(db) {
  const res = await db.batch([
    ...TABLES.map((t) => db.prepare(`SELECT COUNT(*) AS n FROM ${t.name}${t.softDelete ? " WHERE deleted_at IS NULL" : ""}`)),
    db.prepare("SELECT * FROM sync_log ORDER BY id DESC LIMIT 1"),
  ]);
  const tablas = {};
  TABLES.forEach((t, i) => (tablas[t.name] = res[i].results[0].n));
  return { ok: true, tablas, ultimo_respaldo: res[TABLES.length].results[0] || null };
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
