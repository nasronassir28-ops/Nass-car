package com.mahmoud.cardoctor.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Release(val build: Long, val version: String, val url: String)

/** التحديث من صفحة Releases في GitHub */
object Updater {
    private const val API = "https://api.github.com/repos/nasronassir28-ops/Nass-car/releases/latest"

    @Suppress("DEPRECATION")
    fun installedVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"

    private fun buildOf(version: String): Long = version.substringAfterLast('.').toLongOrNull() ?: 0L

    /** يعيد النسخة الأحدث إن وُجدت، وإلا null */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) throw java.io.IOException("خطأ ${c.responseCode}")
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val version = Regex("""\d+\.\d+\.\d+""").find(o.optString("name"))?.value ?: return@withContext null
            val assets = o.getJSONArray("assets")
            var url = ""
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) url = a.getString("browser_download_url")
            }
            val build = buildOf(version)
            if (url.isEmpty() || build <= buildOf(installedVersion(context))) null else Release(build, version, url)
        } finally {
            c.disconnect()
        }
    }

    /** ينزّل الملف بمدير التنزيلات ويعيد عنوانه للتثبيت */
    suspend fun download(context: Context, r: Release, progress: (Int) -> Unit): Uri {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val name = "NassCar-${r.version}-${System.currentTimeMillis()}.apk"
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(r.url))
                .setTitle("NassCar ${r.version}")
                .setMimeType("application/vnd.android.package-archive")
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name),
        )
        while (true) {
            dm.query(DownloadManager.Query().setFilterById(id)).use { q ->
                if (!q.moveToFirst()) throw java.io.IOException("أُلغي التنزيل")
                val status = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    return dm.getUriForDownloadedFile(id) ?: throw java.io.IOException("تعذّر فتح الملف")
                }
                if (status == DownloadManager.STATUS_FAILED) throw java.io.IOException("فشل التنزيل")
                val done = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                if (total > 0) progress((done * 100 / total).toInt())
            }
            delay(500)
        }
    }

    fun install(context: Context, apk: Uri) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(apk, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
