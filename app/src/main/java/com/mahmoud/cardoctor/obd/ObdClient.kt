package com.mahmoud.cardoctor.obd

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** قيمة حية واحدة من السيارة */
data class Pid(val code: String, val name: String, val unit: String, val bytes: Int, val calc: (IntArray) -> Double)

object Pids {
    val RPM = Pid("0C", "الدوران", "rpm", 2) { (it[0] * 256 + it[1]) / 4.0 }
    val SPEED = Pid("0D", "السرعة", "كم/س", 1) { it[0].toDouble() }
    val COOLANT = Pid("05", "حرارة المحرك", "°م", 1) { it[0] - 40.0 }
    val INTAKE = Pid("0F", "حرارة هواء الشفط", "°م", 1) { it[0] - 40.0 }
    val LOAD = Pid("04", "حمل المحرك", "%", 1) { it[0] * 100 / 255.0 }
    val THROTTLE = Pid("11", "فتحة الخانق", "%", 1) { it[0] * 100 / 255.0 }
    val MAP = Pid("0B", "ضغط الشفط", "kPa", 1) { it[0].toDouble() }
    val MAF = Pid("10", "تدفق الهواء", "g/s", 2) { (it[0] * 256 + it[1]) / 100.0 }
    val VOLT = Pid("42", "جهد البطارية", "V", 2) { (it[0] * 256 + it[1]) / 1000.0 }
    val STFT = Pid("06", "تعديل الوقود القصير", "%", 1) { it[0] * 100 / 128.0 - 100 }
    val LTFT = Pid("07", "تعديل الوقود الطويل", "%", 1) { it[0] * 100 / 128.0 - 100 }
    val FUEL = Pid("2F", "مستوى الوقود", "%", 1) { it[0] * 100 / 255.0 }
    val TIMING = Pid("0E", "توقيت الإشعال", "°", 1) { it[0] / 2.0 - 64 }
    val O2_1 = Pid("14", "حساس الأكسجين الأمامي", "V", 2) { it[0] / 200.0 }
    val O2_2 = Pid("15", "حساس الأكسجين الخلفي", "V", 2) { it[0] / 200.0 }
    val all = listOf(TIMING, O2_1, O2_2, RPM, SPEED, COOLANT, LOAD, THROTTLE, INTAKE, MAP, MAF, VOLT, STFT, LTFT, FUEL)
}

/** حالة لمبة المحرك واختبارات الجاهزية (01 01) */
data class Readiness(val milOn: Boolean, val count: Int, val incomplete: List<String>)

class ObdException(msg: String) : Exception(msg)

/** يتحدث مع ELM327 بأوامر AT وOBD2 القياسية. */
class ObdClient(private val t: Transport) {
    private val lock = Mutex()
    private var can = true

    private suspend fun cmd(c: String): String = lock.withLock { t.send(c) }.trim()

    /** تهيئة القطعة والتحقق من اتصالها بالسيارة؛ يعيد وصف البروتوكول */
    suspend fun init(): String {
        t.open()
        cmd("ATZ"); delay(300)
        cmd("ATE0"); cmd("ATL0"); cmd("ATS0"); cmd("ATH0"); cmd("ATSP0")
        val r = clean(cmd("0100"))
        if (!r.contains("4100")) {
            throw ObdException(
                when {
                    r.contains("UNABLETOCONNECT") -> "القطعة متصلة لكن لا ردّ من السيارة. شغّل السيارة (أو ضع المفتاح على وضع التشغيل) ثم أعد المحاولة."
                    r.contains("BUSINIT") || r.contains("ERROR") -> "تعذّر الاتصال بحاسوب السيارة. تأكد أن المفتاح على وضع التشغيل وأن القطعة مثبّتة جيداً."
                    r.contains("NODATA") -> "السيارة لم تردّ. جرّب بتشغيل المحرك."
                    else -> "ردّ غير متوقع من القطعة: " + r.take(40)
                }
            )
        }
        val p = clean(cmd("ATDPN")).removePrefix("A")
        can = (p.toIntOrNull() ?: 6) >= 6
        return if (can) "CAN" else "K-Line (بروتوكول $p)"
    }

    /** إزالة المسافات والأسطر وعلامات البحث */
    private fun clean(s: String) = s.replace("SEARCHING...", "").replace(Regex("[\\s\\r\\n]"), "").uppercase()

    /** قراءة قيمة حية؛ null إن لم تدعمها السيارة */
    suspend fun read(p: Pid): Double? {
        val r = clean(cmd("01" + p.code))
        val head = "41" + p.code
        val i = r.indexOf(head)
        if (i < 0) return null
        val hex = r.substring(i + head.length)
        if (hex.length < p.bytes * 2) return null
        val b = IntArray(p.bytes)
        for (k in 0 until p.bytes) b[k] = hex.substring(k * 2, k * 2 + 2).toIntOrNull(16) ?: return null
        return p.calc(b)
    }

    /** أكواد مخزّنة (03) أو معلّقة (07) */
    suspend fun dtcs(pending: Boolean): List<String> {
        val mode = if (pending) "07" else "03"
        val resp = if (pending) "47" else "43"
        val raw = lock.withLock { t.send(mode) }
        if (clean(raw).contains("NODATA")) return emptyList()
        // نقسم الردّ إلى مقاطع: الردود الطويلة تأتي بأسطر «0:» «1:» بعد سطر الطول (3 خانات)
        val segs = ArrayList<StringBuilder>()
        for (l0 in raw.split('\r', '\n')) {
            val l = l0.replace(" ", "").uppercase()
            if (l.isEmpty() || l == "SEARCHING...") continue
            when {
                Regex("^[0-9A-F]{3}$").matches(l) -> segs.add(StringBuilder())
                Regex("^[0-9A-F]:.*").matches(l) -> {
                    if (segs.isEmpty()) segs.add(StringBuilder())
                    segs.last().append(l.substring(2))
                }
                else -> segs.add(StringBuilder(l))
            }
        }
        val out = LinkedHashSet<String>()
        for (sg in segs) {
            val h = sg.toString()
            if (!h.startsWith(resp)) continue
            var body = h.substring(2)
            if (can && body.length >= 2) body = body.substring(2) // بايت العدد في CAN
            var k = 0
            while (k + 4 <= body.length) {
                val a = body.substring(k, k + 2).toIntOrNull(16)
                val b = body.substring(k + 2, k + 4).toIntOrNull(16)
                if (a != null && b != null && (a != 0 || b != 0)) out += Dtc.decode(a, b)
                k += 4
            }
        }
        return out.toList()
    }

    /** أسطر الردّ مجمّعةً في مقاطع (الردود الطويلة تأتي بأسطر «0:» «1:») */
    private fun segments(raw: String): List<String> {
        val segs = ArrayList<StringBuilder>()
        for (l0 in raw.split('\r', '\n')) {
            val l = l0.replace(" ", "").uppercase()
            if (l.isEmpty() || l == "SEARCHING...") continue
            when {
                Regex("^[0-9A-F]{3}$").matches(l) -> segs.add(StringBuilder())
                Regex("^[0-9A-F]:.*").matches(l) -> {
                    if (segs.isEmpty()) segs.add(StringBuilder())
                    segs.last().append(l.substring(2))
                }
                else -> segs.add(StringBuilder(l))
            }
        }
        return segs.map { it.toString() }
    }

    /** الأكواد الدائمة (0A): لا تُمسح إلا بعد أن تتأكد السيارة من الإصلاح */
    suspend fun permanentDtcs(): List<String> {
        val out = LinkedHashSet<String>()
        for (h in segments(lock.withLock { t.send("0A") })) {
            if (!h.startsWith("4A")) continue
            var body = h.substring(2)
            if (can && body.length >= 2) body = body.substring(2)
            var k = 0
            while (k + 4 <= body.length) {
                val a = body.substring(k, k + 2).toIntOrNull(16)
                val b = body.substring(k + 2, k + 4).toIntOrNull(16)
                if (a != null && b != null && (a != 0 || b != 0)) out += Dtc.decode(a, b)
                k += 4
            }
        }
        return out.toList()
    }

    suspend fun readiness(): Readiness? {
        val r = clean(cmd("0101"))
        val i = r.indexOf("4101")
        if (i < 0 || r.length < i + 12) return null
        val v = IntArray(4)
        for (k in 0 until 4) v[k] = r.substring(i + 4 + k * 2, i + 6 + k * 2).toIntOrNull(16) ?: return null
        val (a, b, c, d) = v.toList()
        val bad = ArrayList<String>()
        listOf("فشل الإشعال", "نظام الوقود", "المكوّنات").forEachIndexed { n, name ->
            if (b and (1 shl n) != 0 && b and (1 shl (n + 4)) != 0) bad += name
        }
        val diesel = b and 8 != 0
        val names = if (diesel) listOf("محفز NMHC", "معالجة NOx", "", "ضغط الشاحن", "", "حساس العادم", "فلتر الجسيمات", "EGR")
        else listOf("المحوّل الحفّاز", "تسخين المحوّل", "تبخّر الوقود", "الهواء الثانوي", "المكيّف", "حساس الأكسجين", "سخّان الأكسجين", "EGR")
        names.forEachIndexed { n, name ->
            if (name.isNotEmpty() && c and (1 shl n) != 0 && d and (1 shl n) != 0) bad += name
        }
        return Readiness(a and 0x80 != 0, a and 0x7F, bad)
    }

    /** هل السيارة ديزل؟ من نوع الوقود (01 51)؛ null إن لم تُصرّح به */
    suspend fun isDiesel(): Boolean? {
        val r = clean(cmd("0151"))
        val i = r.indexOf("4151")
        if (i < 0 || r.length < i + 6) return null
        return when (r.substring(i + 4, i + 6).toIntOrNull(16)) { 4 -> true; 1, 5, 6 -> false; else -> null }
    }

    /** رقم الهيكل VIN (09 02) */
    suspend fun vin(): String? {
        val hex = segments(lock.withLock { t.send("0902") })
            .filter { it.startsWith("4902") && it.length > 6 }
            .joinToString("") { it.substring(6) }
        val sb = StringBuilder()
        var k = 0
        while (k + 2 <= hex.length) {
            val n = hex.substring(k, k + 2).toIntOrNull(16) ?: 0
            if (n in 0x30..0x5A) sb.append(n.toChar())
            k += 2
        }
        return sb.toString().takeLast(17).takeIf { it.length == 17 }
    }

    /** الصورة المجمّدة لحظة تسجيل العطل (الوضع 02) */
    suspend fun freezeFrame(): List<Pair<String, String>> {
        val d = clean(cmd("020200"))
        val i = d.indexOf("420200")
        if (i < 0 || d.length < i + 10) return emptyList()
        val a = d.substring(i + 6, i + 8).toIntOrNull(16) ?: return emptyList()
        val b = d.substring(i + 8, i + 10).toIntOrNull(16) ?: return emptyList()
        if (a == 0 && b == 0) return emptyList()
        val out = arrayListOf("الكود المسبّب" to Dtc.decode(a, b))
        for (p in listOf(Pids.RPM, Pids.SPEED, Pids.COOLANT, Pids.LOAD, Pids.STFT, Pids.LTFT)) {
            val r = clean(cmd("02" + p.code + "00"))
            val head = "42" + p.code + "00"
            val j = r.indexOf(head)
            if (j < 0) continue
            val h = r.substring(j + head.length)
            if (h.length < p.bytes * 2) continue
            val bytes = IntArray(p.bytes)
            for (k in 0 until p.bytes) bytes[k] = h.substring(k * 2, k * 2 + 2).toIntOrNull(16) ?: 0
            out += p.name to (Math.round(p.calc(bytes) * 10) / 10.0).toString() + " " + p.unit
        }
        return out
    }

    /** مسح الأكواد وإطفاء لمبة المحرك */
    suspend fun clearDtcs(): Boolean = clean(cmd("04")).contains("44")

    fun close() = t.close()
}

object Dtc {
    fun decode(a: Int, b: Int): String {
        val letter = "PCBU"[(a shr 6) and 3]
        val d1 = (a shr 4) and 3
        val d2 = a and 15
        return "%c%d%X%02X".format(letter, d1, d2, b)
    }
}
