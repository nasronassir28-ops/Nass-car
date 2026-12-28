package com.mahmoud.cardoctor.diag

import android.content.Context

data class Hyp(
    val id: String, val severity: Int, val title: String, val system: String,
    val codes: List<String>, val symptoms: List<Pair<String, Int>>, val live: List<String>,
    val tests: List<String>, val fixes: List<String>, val note: String, val drive: String,
)

data class DtcInfo(val code: String, val severity: Int, val system: String, val title: String)

data class Issue(val title: String, val hypId: String, val boost: Int, val note: String)

data class Vehicle(val id: String, val brand: String, val models: String, val engines: String, val issues: List<Issue>, val tips: List<String>)

data class Guide(val id: String, val category: String, val title: String, val text: String, val steps: List<String>)

data class Fault(val title: String, val words: List<Pair<String, Int>>, val tests: List<String>, val fixes: List<String>, val note: String)

/** قاعدة المعرفة المدمجة في التطبيق (تعمل بلا إنترنت) */
class Kb(context: Context) {
    private fun rows(c: Context, name: String, cols: Int): List<List<String>> =
        c.assets.open(name).bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split("\t") }
            .map { r -> if (r.size >= cols) r else r + List(cols - r.size) { "" } }

    private fun list(s: String, sep: Char = '|') = s.split(sep).map { it.trim() }.filter { it.isNotEmpty() }

    val hyps: List<Hyp> = rows(context, "hyp.tsv", 11).map { r ->
        Hyp(
            r[0], r[1].toIntOrNull() ?: 1, r[2], r[3], list(r[4], ','),
            list(r[5]).map { it.substringBefore('~') to (it.substringAfter('~', "1").toIntOrNull() ?: 1) },
            list(r[6], ','), list(r[7]), list(r[8]), r[9], r[10].trim(),
        )
    }

    val dtcs: Map<String, DtcInfo> = rows(context, "dtc.tsv", 4)
        .associate { r -> r[0] to DtcInfo(r[0], r[1].toIntOrNull() ?: 1, r[2], r[3]) }

    val vehicles: List<Vehicle> = rows(context, "vehicles.tsv", 6).map { r ->
        Vehicle(
            r[0], r[1], r[2], r[3],
            list(r[4]).map {
                val p = it.split("~")
                Issue(p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" }.toIntOrNull() ?: 1, p.getOrElse(3) { "" })
            },
            list(r[5]),
        )
    }

    val guides: List<Guide> = rows(context, "guides.tsv", 5).map { r -> Guide(r[0], r[1], r[2], r[3], list(r[4])) }

    val faults: List<Fault> = rows(context, "faults.tsv", 8).map { r ->
        Fault(
            r[2],
            list(r[3], ',').map { it.substringBefore(':') to (it.substringAfter(':', "1").toIntOrNull() ?: 1) },
            list(r[5]), list(r[6]), r[7],
        )
    }

    /** اسم الكود، أو وصف عام من حروفه إن لم يكن في القاموس */
    fun dtc(code: String): DtcInfo = dtcs[code] ?: DtcInfo(code, 1, system(code), generic(code))

    private fun system(code: String) = when (code.firstOrNull()) {
        'P' -> "المحرك وناقل الحركة"
        'C' -> "الهيكل (فرامل وتعليق)"
        'B' -> "جسم السيارة"
        else -> "شبكة الاتصال بين الحواسيب"
    }

    private fun generic(code: String): String {
        val maker = code.length > 1 && code[1] == '1'
        return if (maker) "كود خاص بالشركة الصانعة في " + system(code) + " (راجع دليل سيارتك)"
        else "كود في " + system(code) + " غير موجود في القاموس المدمج"
    }
}
