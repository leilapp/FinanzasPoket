package com.leilani.bolsillo.core.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.leilani.bolsillo.feature.categories.data.CategoryEntity
import com.leilani.bolsillo.feature.movements.data.MovementEntity
import com.leilani.bolsillo.feature.movements.domain.MovementSource
import com.leilani.bolsillo.feature.movements.domain.MovementType
import com.leilani.bolsillo.feature.movements.domain.PaymentMethod
import com.leilani.bolsillo.feature.movements.domain.Profile
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupPayloadTest {

    // Deben ser exactamente las columnas que espera el Worker (cloudflare/worker/worker.js).
    private val categoryCols = setOf("id", "parent_id", "type", "name", "color", "icon", "sort_order", "system_key", "created_at")
    private val movementCols = setOf(
        "id", "type", "amount_cents", "category_id", "payment_method", "profile", "date",
        "minute_of_day", "note", "source", "source_ref_id", "created_at", "updated_at",
    )

    @Test
    fun buildsJsonWithWorkerColumnsAndNulls() {
        val categories = listOf(
            CategoryEntity(1, null, MovementType.EXPENSE, "Alimentación", 0xFFF08A4B, "restaurant", 0, null, 10),
            CategoryEntity(2, 1, MovementType.EXPENSE, "Café", null, "local_cafe", 0, "k", 10),
        )
        val movements = listOf(
            MovementEntity(7, MovementType.EXPENSE, 12550, 2, PaymentMethod.CASH, Profile.PERSONAL, 20800, 610, null, MovementSource.MANUAL, null, 1, 2),
        )

        val json = JSONObject(BackupPayload.build("Pixel 9", categories, movements))

        assertEquals("Pixel 9", json.getString("device"))
        val cats = json.getJSONArray("categories")
        assertEquals(2, cats.length())
        val parent = cats.getJSONObject(0)
        assertEquals(categoryCols, parent.keys().asSequence().toSet())
        assertTrue(parent.isNull("parent_id"))
        assertEquals(0xFFF08A4B, parent.getLong("color"))
        assertTrue(cats.getJSONObject(1).isNull("color"))
        assertEquals(1L, cats.getJSONObject(1).getLong("parent_id"))

        val m = json.getJSONArray("movements").getJSONObject(0)
        assertEquals(movementCols, m.keys().asSequence().toSet())
        assertEquals(12550L, m.getLong("amount_cents"))
        assertEquals("CASH", m.getString("payment_method"))
        assertEquals("PERSONAL", m.getString("profile"))
        assertTrue(m.isNull("note"))
        assertTrue(m.isNull("source_ref_id"))
    }

    @Test
    fun normalizesWorkerAddress() {
        val expected = "https://bolsillo.ana.workers.dev/respaldo"
        assertEquals(expected, BackupPayload.endpoint("bolsillo.ana.workers.dev", "respaldo"))
        assertEquals(expected, BackupPayload.endpoint(" https://bolsillo.ana.workers.dev/ ", "respaldo"))
    }
}
