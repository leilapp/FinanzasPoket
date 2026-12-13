# Respaldo de Bolsillo en Cloudflare D1

Todo se hace desde el panel de Cloudflare (dash.cloudflare.com), sin tokens ni terminal.

## 1. Crear la base de datos
1. **Storage & Databases → D1 SQL Database → Create database**. Nombre: `bolsillo`.
2. Abre la base → pestaña **Console** → pega todo `d1/schema.sql` → **Execute**.
   Si marca error, pega un bloque a la vez (están numerados del 1 al 4).

## 2. Crear el Worker
1. **Workers & Pages → Create → Worker → Start with Hello World**. Nombre: `bolsillo`. **Deploy**.
2. **Edit code** → borra lo que trae → pega todo `worker/worker.js` → **Deploy**.

## 3. Conectar la base y poner la clave
En el Worker → **Settings**:
1. **Bindings → Add binding → D1 database**. Variable name: `DB`. Base: `bolsillo`. Guardar.
2. **Variables and Secrets → Add**. Type: **Secret**. Name: `CLAVE`. Value: una clave larga que tú inventes. Guardar.

Prueba: abre `https://bolsillo.<tu-cuenta>.workers.dev/` en el navegador. Debe decir `"Bolsillo listo"`.

## 4. En la app
**Ajustes → Respaldo en la nube**: escribe la dirección del Worker (`bolsillo.<tu-cuenta>.workers.dev`)
y la misma clave, y toca **Respaldar ahora**.

## Ver tus datos
En D1 → Console:
```sql
SELECT * FROM movimientos_legibles ORDER BY fecha DESC;
SELECT * FROM prestamos_legibles;
SELECT * FROM sync_log ORDER BY id DESC;
```

Notas: cada respaldo sube todo. Si borras un movimiento en el teléfono, en D1 no se elimina,
solo se marca con `deleted_at`. La app nunca lee de D1; si borras la app, los ids nuevos
pisarían los viejos al respaldar, así que antes de reinstalar desde cero avísale a Claude.
