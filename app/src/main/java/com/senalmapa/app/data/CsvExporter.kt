package com.senalmapa.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {
    fun shareCsv(context: Context, points: List<SignalPointEntity>) {
        val file = createFile(context, "senalmapa.csv")
        file.bufferedWriter().use { out ->
            out.appendLine("id,latitude,longitude,accuracy_m,timestamp_iso,dbm,rsrp_dbm,rsrq_db,sinr_db,network,operator,status")
            points.sortedBy { it.timestamp }.forEach { p ->
                val date = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US)
                    .format(Date(p.timestamp))
                val fields = listOf(
                    p.id.toString(), p.latitude.toString(), p.longitude.toString(),
                    p.accuracyMeters.toString(), date, p.signalDbm?.toString().orEmpty(),
                    p.rsrpDbm?.toString().orEmpty(), p.rsrqDb?.toString().orEmpty(),
                    p.sinrDb?.toString().orEmpty(), p.networkType, p.operatorName, p.status
                )
                out.appendLine(fields.joinToString(",") { csvEscape(it) })
            }
        }
        share(context, file, "text/csv")
    }

    fun shareJson(context: Context, points: List<SignalPointEntity>) {
        val array = JSONArray()
        points.sortedBy { it.timestamp }.forEach { p ->
            array.put(JSONObject().apply {
                put("id", p.id)
                put("latitude", p.latitude)
                put("longitude", p.longitude)
                put("accuracyMeters", p.accuracyMeters.toDouble())
                put("timestamp", p.timestamp)
                put("signalDbm", p.signalDbm ?: JSONObject.NULL)
                put("rsrpDbm", p.rsrpDbm ?: JSONObject.NULL)
                put("rsrqDb", p.rsrqDb ?: JSONObject.NULL)
                put("sinrDb", p.sinrDb ?: JSONObject.NULL)
                put("networkType", p.networkType)
                put("operatorName", p.operatorName)
                put("status", p.status)
            })
        }
        val file = createFile(context, "senalmapa.json")
        file.writeText(array.toString(2))
        share(context, file, "application/json")
    }

    private fun createFile(context: Context, name: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, name)
    }

    private fun share(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Exportar registros de SeñalMapa"))
    }

    private fun csvEscape(value: String): String =
        "\"" + value.replace("\"", "\"\"") + "\""
}
