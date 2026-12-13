-- Bolsillo: tablas para Cloudflare D1 (respaldo en la nube)
-- Copia fiel del esquema local de la app (Room, versión 2: incluye préstamos).
-- Pega TODO este texto en: Cloudflare > Storage & Databases > D1 > tu base > Console.
-- Se puede correr varias veces sin romper nada (IF NOT EXISTS). Si ya la corriste
-- antes de que existieran los préstamos, vuelve a correrla completa: solo agrega lo nuevo.

-- 1) Categorías y subcategorías (parent_id NULL = categoría principal)
CREATE TABLE IF NOT EXISTS categories (
  id          INTEGER PRIMARY KEY NOT NULL,          -- mismo id que en el teléfono
  parent_id   INTEGER REFERENCES categories(id) ON DELETE RESTRICT,
  type        TEXT    NOT NULL CHECK (type IN ('INCOME','EXPENSE')),
  name        TEXT    NOT NULL,
  color       INTEGER,                               -- color ARGB, ej. 0xFF0E7C5A
  icon        TEXT    NOT NULL,
  sort_order  INTEGER NOT NULL,
  system_key  TEXT,                                  -- categorías especiales de la app
  created_at  INTEGER NOT NULL,                      -- milisegundos epoch
  synced_at   INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
);
CREATE INDEX IF NOT EXISTS index_categories_parent_id ON categories (parent_id);
CREATE INDEX IF NOT EXISTS index_categories_type_sort_order ON categories (type, sort_order);
CREATE UNIQUE INDEX IF NOT EXISTS index_categories_system_key ON categories (system_key);

-- 2) Préstamos (los que das y los que debes)
CREATE TABLE IF NOT EXISTS loans (
  id                         INTEGER PRIMARY KEY NOT NULL,
  direction                  TEXT    NOT NULL CHECK (direction IN ('LENT','BORROWED')),  -- LENT = tú prestaste
  person_name                TEXT    NOT NULL,
  phone                      TEXT,
  principal_cents            INTEGER NOT NULL,
  start_date                 INTEGER NOT NULL,     -- días desde 1970-01-01
  monthly_rate               TEXT    NOT NULL,     -- tasa mensual en %, como texto decimal
  frequency                  TEXT    NOT NULL CHECK (frequency IN ('WEEKLY','BIWEEKLY','MONTHLY','SINGLE')),
  installment_capital_cents  INTEGER NOT NULL,
  first_due_date             INTEGER NOT NULL,
  profile                    TEXT    NOT NULL CHECK (profile IN ('PERSONAL','BUSINESS')),
  notes                      TEXT,
  status                     TEXT    NOT NULL CHECK (status IN ('ACTIVE','PAID','WRITTEN_OFF')),
  closed_date                INTEGER,
  created_at                 INTEGER NOT NULL,
  updated_at                 INTEGER NOT NULL,
  deleted_at                 INTEGER,              -- se borró en el teléfono (NULL = activo)
  synced_at                  INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
);
CREATE INDEX IF NOT EXISTS index_loans_direction_status ON loans (direction, status);

-- 3) Pagos de préstamos
CREATE TABLE IF NOT EXISTS loan_payments (
  id                          INTEGER PRIMARY KEY NOT NULL,
  loan_id                     INTEGER NOT NULL REFERENCES loans(id) ON DELETE CASCADE,
  type                        TEXT    NOT NULL CHECK (type IN ('NORMAL','ADVANCE','CAPITAL','WRITE_OFF')),
  date                        INTEGER NOT NULL,
  amount_cents                INTEGER NOT NULL,
  interest_cents              INTEGER NOT NULL,
  capital_cents               INTEGER NOT NULL,
  balance_after_cents         INTEGER NOT NULL,
  interest_carry_after_cents  INTEGER NOT NULL,
  installment_number          INTEGER,
  payment_method              TEXT    NOT NULL CHECK (payment_method IN ('CASH','DEBIT','CREDIT','TRANSFER')),
  note                        TEXT,
  created_at                  INTEGER NOT NULL,
  deleted_at                  INTEGER,
  synced_at                   INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
);
CREATE INDEX IF NOT EXISTS index_loan_payments_loan_id ON loan_payments (loan_id);

-- 4) Movimientos (ingresos y gastos)
CREATE TABLE IF NOT EXISTS movements (
  id              INTEGER PRIMARY KEY NOT NULL,      -- mismo id que en el teléfono
  type            TEXT    NOT NULL CHECK (type IN ('INCOME','EXPENSE')),
  amount_cents    INTEGER NOT NULL CHECK (amount_cents >= 0),  -- $125.50 = 12550
  category_id     INTEGER NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
  payment_method  TEXT    NOT NULL CHECK (payment_method IN ('CASH','DEBIT','CREDIT','TRANSFER')),
  profile         TEXT    NOT NULL CHECK (profile IN ('PERSONAL','BUSINESS')),
  date            INTEGER NOT NULL,                  -- días desde 1970-01-01 (hora de México)
  minute_of_day   INTEGER NOT NULL CHECK (minute_of_day BETWEEN 0 AND 1439),
  note            TEXT,
  source          TEXT    NOT NULL CHECK (source IN ('MANUAL','LOAN_INTEREST','LOAN_WRITE_OFF')),
  source_ref_id   INTEGER,                           -- id en loan_payments si viene de un préstamo
  created_at      INTEGER NOT NULL,                  -- milisegundos epoch
  updated_at      INTEGER NOT NULL,
  deleted_at      INTEGER,                           -- se borró en el teléfono (NULL = activo)
  synced_at       INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
);
CREATE INDEX IF NOT EXISTS index_movements_date ON movements (date);
CREATE INDEX IF NOT EXISTS index_movements_category_id ON movements (category_id);
CREATE INDEX IF NOT EXISTS index_movements_profile_date ON movements (profile, date);
CREATE INDEX IF NOT EXISTS index_movements_updated_at ON movements (updated_at);

-- 5) Bitácora de respaldos (cuándo y desde qué teléfono se subieron datos)
CREATE TABLE IF NOT EXISTS sync_log (
  id               INTEGER PRIMARY KEY AUTOINCREMENT,
  device_name      TEXT,
  categories_count INTEGER NOT NULL DEFAULT 0,
  movements_count  INTEGER NOT NULL DEFAULT 0,
  created_at       INTEGER NOT NULL DEFAULT (unixepoch() * 1000)
);

-- 6) Vistas para leer los movimientos "en bonito" desde la consola de D1
CREATE VIEW IF NOT EXISTS movimientos_legibles AS
SELECT
  m.id,
  date(m.date * 86400, 'unixepoch')                              AS fecha,
  printf('%02d:%02d', m.minute_of_day / 60, m.minute_of_day % 60) AS hora,
  CASE m.type WHEN 'INCOME' THEN 'Ingreso' ELSE 'Gasto' END      AS tipo,
  printf('%.2f', m.amount_cents / 100.0)                          AS monto,
  p.name                                                          AS categoria,
  c.name                                                          AS subcategoria,
  m.payment_method                                                AS metodo_pago,
  CASE m.profile WHEN 'PERSONAL' THEN 'Personal' ELSE 'Negocio' END AS perfil,
  m.note                                                          AS nota
FROM movements m
JOIN categories c ON c.id = m.category_id
LEFT JOIN categories p ON p.id = c.parent_id
WHERE m.deleted_at IS NULL;

CREATE VIEW IF NOT EXISTS prestamos_legibles AS
SELECT
  l.id,
  CASE l.direction WHEN 'LENT' THEN 'Yo presté' ELSE 'Yo debo' END AS tipo,
  l.person_name                                                AS persona,
  printf('%.2f', l.principal_cents / 100.0)                    AS monto_prestado,
  l.monthly_rate || '%'                                        AS tasa_mensual,
  date(l.start_date * 86400, 'unixepoch')                      AS inicio,
  l.status                                                     AS estado,
  (SELECT printf('%.2f', p.balance_after_cents / 100.0) FROM loan_payments p
     WHERE p.loan_id = l.id AND p.deleted_at IS NULL
     ORDER BY p.date DESC, p.created_at DESC, p.id DESC LIMIT 1) AS saldo_despues_ultimo_pago,
  (SELECT COUNT(*) FROM loan_payments p WHERE p.loan_id = l.id AND p.deleted_at IS NULL) AS pagos
FROM loans l
WHERE l.deleted_at IS NULL;
