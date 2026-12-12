package com.arrullo.app.export

import android.content.Context
import android.net.Uri
import com.arrullo.app.container
import com.arrullo.app.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Copia de seguridad completa en un archivo .json que el usuario guarda donde quiera. */
object Backup {

    suspend fun export(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val all = context.container.repo.exportAll()
        val root = JSONObject()
            .put("app", "arrullo")
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
        var count = 0
        all.forEach { (collection, items) ->
            val arr = JSONArray()
            items.forEach { m ->
                val o = JSONObject()
                m.forEach { (k, v) -> o.put(k, v ?: JSONObject.NULL) }
                arr.put(o)
                count++
            }
            root.put(collection, arr)
        }
        context.contentResolver.openOutputStream(uri)?.use { it.write(root.toString().toByteArray()) }
            ?: error("No se pudo escribir el archivo")
        count
    }

    suspend fun import(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: error("No se pudo leer el archivo")
        val root = JSONObject(text)
        require(root.optString("app") == "arrullo") { "Este archivo no es una copia de Arrullo" }
        val repo = context.container.repo
        var count = 0
        for (collection in Repository.COLLECTIONS) {
            val arr = root.optJSONArray(collection) ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val m = mutableMapOf<String, Any?>()
                o.keys().forEach { k -> m[k] = o.opt(k).takeUnless { it == JSONObject.NULL } }
                if (repo.importMap(collection, m)) count++
            }
        }
        repo.finishImport()
        count
    }
}
