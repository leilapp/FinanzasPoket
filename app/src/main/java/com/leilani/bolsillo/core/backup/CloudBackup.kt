package com.leilani.bolsillo.core.backup

import android.os.Build
import com.leilani.bolsillo.core.datastore.UserPreferences
import com.leilani.bolsillo.core.time.AppClock
import com.leilani.bolsillo.feature.categories.data.CategoryDao
import com.leilani.bolsillo.feature.movements.data.MovementDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class BackupResult(val categories: Int, val movements: Int)

/** Error con un mensaje listo para mostrar a la usuaria. */
class BackupException(message: String) : Exception(message)

/** Respaldo manual: sube TODAS las categorías y movimientos al Worker, que los guarda en D1. */
@Singleton
class CloudBackup @Inject constructor(
    private val categoryDao: CategoryDao,
    private val movementDao: MovementDao,
    private val preferences: UserPreferences,
    private val clock: AppClock,
) {

    suspend fun backupNow(): BackupResult = withContext(Dispatchers.IO) {
        val config = preferences.backup.first()
        if (config.url.isBlank() || config.key.isBlank()) {
            throw BackupException("Escribe la dirección del Worker y la clave antes de respaldar.")
        }
        val categories = categoryDao.getAll()
        val movements = movementDao.getAll()
        val body = BackupPayload.build(deviceName(), categories, movements)

        val response = post(BackupPayload.endpoint(config.url, "respaldo"), config.key, body)
        val json = runCatching { JSONObject(response.body) }.getOrNull()
        if (response.code != 200 || json?.optBoolean("ok") != true) {
            val reason = json?.optString("error")?.takeIf { it.isNotBlank() }
            throw BackupException(
                when (response.code) {
                    401 -> "La clave no coincide con la del Worker."
                    404 -> "No se encontró el Worker. Revisa la dirección."
                    else -> reason ?: "El Worker respondió con error ${response.code}."
                },
            )
        }
        preferences.setLastBackupAt(clock.millis())
        BackupResult(categories.size, movements.size)
    }

    private class HttpResponse(val code: Int, val body: String)

    private fun post(url: String, key: String, body: String): HttpResponse {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw BackupException("La dirección del Worker no es válida.")
        }
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Authorization", "Bearer $key")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            HttpResponse(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } catch (e: IOException) {
            throw BackupException("No hay conexión con el Worker. Revisa tu internet y la dirección.")
        } finally {
            connection.disconnect()
        }
    }

    private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
}
