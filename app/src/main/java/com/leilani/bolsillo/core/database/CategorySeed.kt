package com.leilani.bolsillo.core.database

import androidx.sqlite.db.SupportSQLiteDatabase
import com.leilani.bolsillo.feature.categories.domain.SystemCategoryKeys
import com.leilani.bolsillo.feature.movements.domain.MovementType

/** Categorías iniciales. Se insertan una sola vez al crear la base de datos. */
object CategorySeed {

    const val WRITE_OFF_NAME = "Préstamo no recuperado"

    data class Sub(val name: String, val icon: String, val systemKey: String? = null)
    data class Main(val name: String, val color: Long, val icon: String, val subs: List<Sub>)

    private fun s(name: String, icon: String, key: String? = null) = Sub(name, icon, key)

    val income: List<Main> = listOf(
        Main("Ingreso laboral fijo", 0xFF0E7C5A, "work", listOf(
            s("Sueldo base", "payments"), s("Prestaciones fijas", "card_giftcard"), s("Pensión", "elderly"),
        )),
        Main("Actividad / Negocio", 0xFF2F9E6F, "storefront", listOf(
            s("Honorarios", "receipt"), s("Proyectos", "lightbulb"), s("Ventas", "sell"),
            s("Ventas de ropa", "checkroom"), s("Rentas vacacionales", "house"),
        )),
        Main("Rendimientos financieros", 0xFF1D4ED8, "trending_up", listOf(
            s("Intereses (CETES/pagarés)", "savings"), s("Dividendos", "pie_chart"), s("Trading", "show_chart"),
            s("Intereses de préstamos", "handshake", SystemCategoryKeys.LOAN_INTEREST_INCOME),
        )),
        Main("Ingresos extraordinarios", 0xFF7C3AED, "star", listOf(
            s("Aguinaldo", "redeem"), s("Fondo de ahorro", "savings"), s("Devolución SAT", "account_balance"),
            s("Ventas ocasionales", "sell"), s("Otros ingresos", "add_circle"),
        )),
    )

    val expense: List<Main> = listOf(
        Main("Vivienda y servicios", 0xFFC2410C, "home", listOf(
            s("Hipoteca/renta", "home"), s("Luz (CFE)", "bolt"), s("Agua", "water_drop"), s("Gas", "local_fire_department"),
            s("Internet/teléfono", "wifi"), s("Mantenimiento hogar", "build"), s("Predial", "account_balance"),
        )),
        Main("Alimentación", 0xFFF08A4B, "restaurant", listOf(
            s("Supermercado/despensa", "shopping_cart"), s("Comida rápida/restaurantes", "restaurant"), s("Cafés/snacks", "local_cafe"),
        )),
        Main("Transporte y auto", 0xFF1D4ED8, "directions_car", listOf(
            s("Gasolina", "local_gas_station"), s("Seguro de auto", "shield"), s("Mantenimiento/refacciones", "build"),
            s("Tenencia/verificación", "fact_check"), s("Casetas/Uber", "local_taxi"),
        )),
        Main("Salud y cuidado personal", 0xFFDB2777, "favorite", listOf(
            s("Consultas médicas", "medical_services"), s("Medicamentos", "medication"), s("Seguro médico", "health_and_safety"),
            s("Gimnasio", "fitness_center"), s("Estética/artículos personales", "spa"),
        )),
        Main("Estilo de vida y ocio", 0xFF7C3AED, "celebration", listOf(
            s("Suscripciones digitales", "subscriptions"), s("Salidas/entretenimiento", "theater_comedy"), s("Viajes", "flight"),
            s("Ropa/accesorios", "checkroom"), s("Hobbies", "palette"),
        )),
        Main("Educación y desarrollo", 0xFF0891B2, "school", listOf(
            s("Cursos", "school"), s("Libros", "menu_book"), s("Colegiaturas", "school"), s("Herramientas de trabajo/software", "computer"),
        )),
        Main("Deudas e impuestos", 0xFF64748B, "account_balance", listOf(
            s("Comisiones bancarias", "account_balance"), s("Impuestos (ISR/IVA)", "receipt_long"), s("Intereses de tarjetas", "credit_card"),
            s("Intereses de préstamos", "handshake", SystemCategoryKeys.LOAN_INTEREST_EXPENSE),
            s(WRITE_OFF_NAME, "handshake", SystemCategoryKeys.LOAN_WRITE_OFF),
        )),
        Main("Negocio", 0xFF0E7C5A, "storefront", listOf(
            s("Mercancía (ropa)", "checkroom"), s("Envíos", "local_shipping"), s("Empaques", "inventory"), s("Publicidad", "campaign"),
        )),
    )

    fun insert(db: SupportSQLiteDatabase, now: Long) {
        insertType(db, MovementType.INCOME, income, now)
        insertType(db, MovementType.EXPENSE, expense, now)
    }

    private fun insertType(db: SupportSQLiteDatabase, type: MovementType, mains: List<Main>, now: Long) {
        mains.forEachIndexed { mainIndex, main ->
            db.execSQL(
                "INSERT INTO categories (parent_id, type, name, color, icon, sort_order, system_key, created_at) VALUES (NULL, ?, ?, ?, ?, ?, NULL, ?)",
                arrayOf<Any?>(type.name, main.name, main.color, main.icon, mainIndex, now),
            )
            val parentId = db.query("SELECT last_insert_rowid()").use { c -> c.moveToFirst(); c.getLong(0) }
            main.subs.forEachIndexed { subIndex, sub ->
                db.execSQL(
                    "INSERT INTO categories (parent_id, type, name, color, icon, sort_order, system_key, created_at) VALUES (?, ?, ?, NULL, ?, ?, ?, ?)",
                    arrayOf<Any?>(parentId, type.name, sub.name, sub.icon, subIndex, sub.systemKey, now),
                )
            }
        }
    }
}
