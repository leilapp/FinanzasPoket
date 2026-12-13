package com.leilani.bolsillo.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Crea una base con el esquema exportado de la versión 1, la abre con Room v2 y
 * verifica que la migración conserve los datos y deje el esquema que Room espera
 * (Room valida tablas, columnas, índices y llaves foráneas al abrir).
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migracion-test.db"

    private fun createV1() {
        context.deleteDatabase(name)
        val schema = JSONObject(File("schemas/com.leilani.bolsillo.core.database.BolsilloDatabase/1.json").readText())
            .getJSONObject("database")
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
            e.optJSONArray("indices")?.let { idx ->
                for (j in 0 until idx.length()) db.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        // Datos de la v1
        db.execSQL("INSERT INTO categories (id, parent_id, type, name, color, icon, sort_order, system_key, created_at) VALUES (1, NULL, 'EXPENSE', 'Deudas e impuestos', 4284773515, 'account_balance', 0, NULL, 0)")
        db.execSQL("INSERT INTO categories (id, parent_id, type, name, color, icon, sort_order, system_key, created_at) VALUES (2, 1, 'EXPENSE', 'Comisiones bancarias', NULL, 'account_balance', 0, NULL, 0)")
        db.execSQL("INSERT INTO categories (id, parent_id, type, name, color, icon, sort_order, system_key, created_at) VALUES (3, 1, 'EXPENSE', 'Intereses de préstamos', NULL, 'handshake', 1, 'loan_interest_expense', 0)")
        db.execSQL(
            "INSERT INTO movements (type, amount_cents, category_id, payment_method, profile, date, minute_of_day, note, source, source_ref_id, created_at, updated_at) " +
                "VALUES ('EXPENSE', 12345, 2, 'CASH', 'PERSONAL', 20000, 600, 'v1', 'MANUAL', NULL, 0, 0)",
        )
        db.version = 1
        db.close()
    }

    @Test
    fun `migracion 1 a 2 conserva datos y agrega cuentas`() = runTest {
        createV1()
        val room = Room.databaseBuilder(context, BolsilloDatabase::class.java, name)
            .addMigrations(*BolsilloDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            // Abrir dispara la migración y la validación del esquema.
            assertEquals(0, room.loanDao().getActiveLoans().size)
            val movement = room.movementDao().getById(1)
            assertNotNull(movement)
            assertEquals(12345L, movement!!.amountCents)
            val writeOff = room.categoryDao().getBySystemKey("loan_write_off")
            assertNotNull(writeOff)
            assertEquals(1L, writeOff!!.parentId)
            assertEquals(2, writeOff.sortOrder)
            assertEquals(CategorySeed.WRITE_OFF_NAME, writeOff.name)
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }
}
