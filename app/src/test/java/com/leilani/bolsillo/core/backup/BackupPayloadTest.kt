package com.leilani.bolsillo.core.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.leilani.bolsillo.core.database.DatabaseTestBase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class BackupPayloadTest : DatabaseTestBase() {

    /** Columnas que espera el Worker, leídas de cloudflare/worker/worker.js. */
    private val workerTables: Map<String, Set<String>> by lazy {
        val js = listOf(File("../cloudflare/worker/worker.js"), File("cloudflare/worker/worker.js"))
            .first { it.exists() }.readText()
        Regex("""name: "(\w+)", softDelete: \w+,\s*cols: \[([^\]]*)]""").findAll(js).associate { m ->
            m.groupValues[1] to Regex("\"(\\w+)\"").findAll(m.groupValues[2]).map { it.groupValues[1] }.toSet()
        }
    }

    @Test
    fun payloadHasEveryTableAndColumnTheWorkerNeeds() = runTest {
        db.movementDao().insert(movement(subcategoryId("Gasolina"), 12550, LocalDate.of(2026, 12, 11)))
        db.openHelper.writableDatabase.execSQL(
            """INSERT INTO loans (direction, person_name, phone, principal_cents, start_date, monthly_rate, frequency,
               installment_capital_cents, first_due_date, profile, notes, status, closed_date, created_at, updated_at)
               VALUES ('LENT', 'Ana', NULL, 1000000, 20790, '5', 'MONTHLY', 100000, 20820, 'PERSONAL', NULL, 'ACTIVE', NULL, 1, 1)""",
        )

        val json = BackupPayload.build("Pixel 9", db.openHelper.readableDatabase)

        assertEquals("Pixel 9", json.getString("device"))
        val tables = json.getJSONObject("tables")
        assertEquals(BackupPayload.TABLES, workerTables.keys.toList())
        for ((table, cols) in workerTables) {
            val rows = tables.getJSONArray(table)
            if (rows.length() == 0) continue
            val keys = rows.getJSONObject(0).keys().asSequence().toSet()
            assertTrue("$table: faltan ${cols - keys}", keys.containsAll(cols))
        }
        assertTrue(tables.getJSONArray("categories").length() > 10)
        val m = tables.getJSONArray("movements").getJSONObject(0)
        assertEquals(12550L, m.getLong("amount_cents"))
        assertEquals("MANUAL", m.getString("source"))
        assertTrue(m.isNull("note"))
        val loan = tables.getJSONArray("loans").getJSONObject(0)
        assertEquals("5", loan.getString("monthly_rate"))
        assertTrue(loan.isNull("phone"))
        assertEquals(0, tables.getJSONArray("loan_payments").length())
    }

    @Test
    fun normalizesWorkerAddress() {
        val expected = "https://bolsillo.ana.workers.dev/respaldo"
        assertEquals(expected, BackupPayload.endpoint("bolsillo.ana.workers.dev", "respaldo"))
        assertEquals(expected, BackupPayload.endpoint(" https://bolsillo.ana.workers.dev/ ", "respaldo"))
    }
}
