package com.leilani.bolsillo.core.backup

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

/**
 * Arma el JSON que recibe el Worker en POST /respaldo.
 * Lee las tablas de Room de forma genérica: cada fila se manda con los mismos nombres
 * de columna que tiene en el teléfono (y en D1, ver cloudflare/d1/schema.sql).
 */
object BackupPayload {

    /** Tablas que se respaldan, en el orden en que D1 debe insertarlas (padres antes que hijos). */
    val TABLES = listOf("categories", "loans", "loan_payments", "movements")

    fun build(device: String, db: SupportSQLiteDatabase): JSONObject {
        val tables = JSONObject()
        for (table in TABLES) {
            tables.put(table, db.query("SELECT * FROM `$table` ORDER BY id").use(::rows))
        }
        return JSONObject().put("device", device).put("tables", tables)
    }

    private fun rows(cursor: Cursor): JSONArray {
        val out = JSONArray()
        while (cursor.moveToNext()) {
            val row = JSONObject()
            for (i in 0 until cursor.columnCount) {
                val value: Any = when (cursor.getType(i)) {
                    Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                    Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                    Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                    else -> cursor.getString(i)
                }
                row.put(cursor.getColumnName(i), value)
            }
            out.put(row)
        }
        return out
    }

    /** Acepta "mi-worker.cuenta.workers.dev", con o sin https:// y con o sin "/" final. */
    fun endpoint(base: String, path: String): String {
        var url = base.trim().trimEnd('/')
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        return "$url/$path"
    }
}
