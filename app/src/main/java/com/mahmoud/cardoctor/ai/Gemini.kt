package com.mahmoud.cardoctor.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** رأي اختياري من Gemini بمفتاح المستخدم نفسه (محفوظ في هاتفه فقط) */
object Gemini {
    private val models = listOf("gemini-flash-latest", "gemini-2.5-flash")

    suspend fun ask(key: String, prompt: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))),
        ).toString()
        var last = "تعذّر الاتصال"
        for (m in models) {
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
                .openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("x-goog-api-key", key)
                c.outputStream.use { it.write(body.toByteArray()) }
                val code = c.responseCode
                if (code != 200) {
                    last = if (code == 400 || code == 403) "المفتاح غير صالح أو غير مسموح ($code)"
                    else if (code == 429) "تجاوزت حد الاستعمال المجاني، أعد المحاولة بعد قليل"
                    else "خطأ من الخدمة ($code)"
                    continue
                }
                val parts = JSONObject(c.inputStream.bufferedReader().readText())
                    .getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                return@withContext sb.toString().replace("**", "").trim()
            } finally {
                c.disconnect()
            }
        }
        throw java.io.IOException(last)
    }
}
