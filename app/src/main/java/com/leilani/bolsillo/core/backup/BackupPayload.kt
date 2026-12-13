package com.leilani.bolsillo.core.backup

import com.leilani.bolsillo.feature.categories.data.CategoryEntity
import com.leilani.bolsillo.feature.movements.data.MovementEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Arma el JSON que recibe el Worker en POST /respaldo.
 * Los nombres de los campos son los mismos que las columnas de D1 (cloudflare/d1/schema.sql).
 */
object BackupPayload {

    fun build(device: String, categories: List<CategoryEntity>, movements: List<MovementEntity>): String =
        JSONObject()
            .put("device", device)
            .put("categories", JSONArray(categories.map(::category)))
            .put("movements", JSONArray(movements.map(::movement)))
            .toString()

    private fun category(c: CategoryEntity) = JSONObject()
        .put("id", c.id)
        .put("parent_id", c.parentId ?: JSONObject.NULL)
        .put("type", c.type.name)
        .put("name", c.name)
        .put("color", c.color ?: JSONObject.NULL)
        .put("icon", c.icon)
        .put("sort_order", c.sortOrder)
        .put("system_key", c.systemKey ?: JSONObject.NULL)
        .put("created_at", c.createdAt)

    private fun movement(m: MovementEntity) = JSONObject()
        .put("id", m.id)
        .put("type", m.type.name)
        .put("amount_cents", m.amountCents)
        .put("category_id", m.categoryId)
        .put("payment_method", m.paymentMethod.name)
        .put("profile", m.profile.name)
        .put("date", m.date)
        .put("minute_of_day", m.minuteOfDay)
        .put("note", m.note ?: JSONObject.NULL)
        .put("source", m.source.name)
        .put("source_ref_id", m.sourceRefId ?: JSONObject.NULL)
        .put("created_at", m.createdAt)
        .put("updated_at", m.updatedAt)

    /** Acepta "mi-worker.cuenta.workers.dev", con o sin https:// y con o sin "/" final. */
    fun endpoint(base: String, path: String): String {
        var url = base.trim().trimEnd('/')
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        return "$url/$path"
    }
}
