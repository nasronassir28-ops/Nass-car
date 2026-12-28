package com.mahmoud.cardoctor.diag

data class Codes(val stored: List<String> = emptyList(), val pending: List<String> = emptyList(), val permanent: List<String> = emptyList()) {
    val all: List<String> get() = (stored + pending + permanent).distinct()
}

/** إحصاء قراءة حية على مدى ثوانٍ */
data class Stat(val avg: Double, val min: Double, val max: Double)

data class Finding(val hyp: Hyp, val percent: Int, val why: List<String>)

object Analyzer {
    val ruleText = mapOf(
        "ltft_pos" to "تعديل الوقود الطويل موجب كثيراً (خليط فقير)",
        "ltft_neg" to "تعديل الوقود الطويل سالب كثيراً (خليط غني)",
        "stft_pos" to "تعديل الوقود القصير موجب كثيراً",
        "stft_neg" to "تعديل الوقود القصير سالب كثيراً",
        "cool_low" to "حرارة المحرك منخفضة (تأكد أنه سخن قبل الحكم)",
        "cool_high" to "حرارة المحرك مرتفعة",
        "volt_low" to "جهد الشحن منخفض",
        "volt_high" to "جهد الشحن مرتفع",
        "idle_unstable" to "دوران الخامل غير مستقر",
        "map_high_idle" to "ضغط الشفط مرتفع عند الخامل",
        "thr_high_idle" to "فتحة الخانق كبيرة عند الخامل",
        "maf_low" to "تدفق الهواء منخفض",
    )

    /** يستخرج العلامات غير الطبيعية من القراءات الحية. المفاتيح هي رموز PID. */
    fun liveFlags(live: Map<String, Stat>, diesel: Boolean): List<String> {
        val f = ArrayList<String>()
        val rpm = live["0C"]
        val speed = live["0D"]
        val running = rpm != null && rpm.avg > 400
        val idle = running && rpm != null && rpm.avg < 1300 && (speed == null || speed.max < 1)
        live["07"]?.let { if (running && it.avg >= 10) f += "ltft_pos"; if (running && it.avg <= -10) f += "ltft_neg" }
        live["06"]?.let { if (running && it.avg >= 12) f += "stft_pos"; if (running && it.avg <= -12) f += "stft_neg" }
        live["05"]?.let { if (running && it.max < 70) f += "cool_low"; if (it.max > 108) f += "cool_high" }
        live["42"]?.let {
            if ((running && it.avg < 13.2) || (!running && it.avg < 12.0)) f += "volt_low"
            if (it.avg > 15.0) f += "volt_high"
        }
        if (idle && rpm != null && rpm.max - rpm.min > 200) f += "idle_unstable"
        if (idle && !diesel) {
            live["0B"]?.let { if (it.avg > 50) f += "map_high_idle" }
            live["11"]?.let { if (it.avg > 25) f += "thr_high_idle" }
            live["10"]?.let { if (it.avg < 1.5) f += "maf_low" }
        }
        return f
    }

    private fun matches(pattern: String, code: String) =
        if (pattern.length >= 5) code == pattern else code.startsWith(pattern)

    fun analyze(kb: Kb, codes: Codes, symptoms: Set<String>, flags: List<String>, vehicle: Vehicle?): List<Finding> {
        val out = ArrayList<Finding>()
        for (h in kb.hyps) {
            var score = 0.0
            val why = ArrayList<String>()
            var codeHit = false
            for (c in codes.all) {
                if (h.codes.none { matches(it, c) }) continue
                codeHit = true
                score += when {
                    c in codes.stored -> 10.0
                    c in codes.permanent -> 8.0
                    else -> 6.0
                }
                why += "الكود $c: " + kb.dtc(c).title
            }
            for ((label, w) in h.symptoms) {
                if (label in symptoms) {
                    score += w * 2.0
                    why += "العرض: $label"
                }
            }
            for (r in h.live) {
                if (r in flags) {
                    score += 4.0
                    why += "من القراءات: " + (ruleText[r] ?: r)
                }
            }
            if (score <= 0) continue
            vehicle?.issues?.firstOrNull { it.hypId == h.id }?.let {
                score += it.boost * 1.5
                why += "عطل معروف في سيارتك" + (if (it.note.isNotEmpty()) ": " + it.note else "")
            }
            // فرضية لا تفسّر أي كود بينما توجد أكواد: تُخفَّض
            if (codes.all.isNotEmpty() && !codeHit) score *= 0.6
            val percent = (score / (score + 9.0) * 100).toInt().coerceIn(5, 95)
            out += Finding(h, percent, why)
        }
        return out.sortedByDescending { it.percent }.take(8)
    }

    /** الأعراض المقترحة على المستخدم: المرتبطة بالأكواد والقراءات أولاً */
    fun suggestedSymptoms(kb: Kb, codes: Codes, flags: List<String>): List<String> {
        val weight = HashMap<String, Int>()
        for (h in kb.hyps) {
            val related = codes.all.any { c -> h.codes.any { matches(it, c) } } || h.live.any { it in flags }
            if (!related) continue
            for ((label, w) in h.symptoms) weight[label] = (weight[label] ?: 0) + w
        }
        return weight.entries.sortedByDescending { it.value }.map { it.key }.take(14)
    }

    fun allSymptoms(kb: Kb): List<String> =
        kb.hyps.flatMap { it.symptoms }.groupBy({ it.first }, { it.second })
            .entries.sortedByDescending { it.value.sum() }.map { it.key }

    /** أسئلة تفرّق بين أرجح الاحتمالات */
    fun followUps(findings: List<Finding>, selected: Set<String>): List<String> =
        findings.take(3)
            .flatMap { f -> f.hyp.symptoms.filter { it.second >= 2 && it.first !in selected }.sortedByDescending { it.second }.take(3) }
            .map { it.first }.distinct().take(6)

    private fun norm(s: String) = s.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0640]"), "")
        .replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')

    /** أعطال تشبه الوصف الذي كتبه المستخدم بكلماته */
    fun byText(kb: Kb, text: String): List<Fault> {
        val t = norm(text)
        if (t.isBlank()) return emptyList()
        return kb.faults.map { f -> f to f.words.filter { t.contains(norm(it.first)) }.sumOf { it.second } }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(3).map { it.first }
    }
}
