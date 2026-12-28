package com.mahmoud.cardoctor

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mahmoud.cardoctor.ai.Gemini
import com.mahmoud.cardoctor.diag.Analyzer
import com.mahmoud.cardoctor.diag.CarInfo
import com.mahmoud.cardoctor.diag.Vin
import com.mahmoud.cardoctor.diag.Codes
import com.mahmoud.cardoctor.diag.Finding
import com.mahmoud.cardoctor.diag.Kb
import com.mahmoud.cardoctor.diag.Stat
import com.mahmoud.cardoctor.diag.Vehicle
import com.mahmoud.cardoctor.obd.BluetoothTransport
import com.mahmoud.cardoctor.obd.ObdClient
import com.mahmoud.cardoctor.obd.Pid
import com.mahmoud.cardoctor.obd.Pids
import com.mahmoud.cardoctor.obd.Readiness
import com.mahmoud.cardoctor.obd.SimTransport
import com.mahmoud.cardoctor.obd.Transport
import com.mahmoud.cardoctor.obd.WifiTransport
import com.mahmoud.cardoctor.util.Release
import com.mahmoud.cardoctor.util.Speaker
import com.mahmoud.cardoctor.util.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Screen { Home, Connect, Scan, Symptoms, Result, Live, Library, Settings }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val kb = Kb(app)
    private val prefs = app.getSharedPreferences("car", Context.MODE_PRIVATE)

    var screen by mutableStateOf(Screen.Home)

    // الاتصال
    private var client: ObdClient? = null
    var connected by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)

    // نتائج الفحص
    var codes by mutableStateOf(Codes())
        private set
    var readiness by mutableStateOf<Readiness?>(null)
        private set
    var vin by mutableStateOf<String?>(null)
        private set
    var car by mutableStateOf<CarInfo?>(null)
        private set
    var freeze by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    var stats by mutableStateOf<Map<String, Stat>>(emptyMap())
        private set
    var flags by mutableStateOf<List<String>>(emptyList())
        private set
    var scanned by mutableStateOf(false)
        private set

    // الأعراض والنتيجة
    var symptoms by mutableStateOf<Set<String>>(emptySet())
        private set
    var description by mutableStateOf("")
    var manualCodes by mutableStateOf("")
    var findings by mutableStateOf<List<Finding>>(emptyList())
        private set
    var aiText by mutableStateOf<String?>(null)
        private set
    var aiBusy by mutableStateOf(false)
        private set

    // القيم الحية
    val liveValues = mutableStateMapOf<String, Double>()
    private var liveJob: Job? = null

    // الإعدادات
    var vehicleId by mutableStateOf(prefs.getString("vehicle", "") ?: "")
        private set
    var diesel by mutableStateOf(prefs.getBoolean("diesel", false))
        private set
    var aiKey by mutableStateOf(prefs.getString("aiKey", "") ?: "")
        private set
    var wifiAddress by mutableStateOf(prefs.getString("wifi", "192.168.0.10:35000") ?: "192.168.0.10:35000")

    // النطق
    private val speaker = Speaker(app)
    var autoSpeak by mutableStateOf(prefs.getBoolean("speak", true))
        private set

    fun chooseSpeak(on: Boolean) {
        autoSpeak = on
        prefs.edit().putBoolean("speak", on).apply()
        if (!on) speaker.stop()
    }

    private fun say(text: String) {
        if (!speaker.speak(text)) error = "الصوت العربي غير مثبّت. أضفه من إعدادات الهاتف: تحويل النص إلى كلام."
    }

    fun stopSpeaking() = speaker.stop()

    fun speakScan() {
        val cs = codes.all
        val sb = StringBuilder("انتهى الفحص. ")
        if (cs.isEmpty()) sb.append("لا توجد أعطال مسجلة في حاسوب المحرك. ")
        else {
            sb.append("عدد الأعطال المسجلة: ${cs.size}. ")
            cs.take(4).forEach { sb.append(kb.dtc(it).title + ". ") }
        }
        flags.take(3).forEach { sb.append("تنبيه: " + (Analyzer.ruleText[it] ?: it) + ". ") }
        sb.append("اختر الأعراض التي تلاحظها.")
        say(sb.toString())
    }

    fun speakResult() {
        val f = findings.firstOrNull()
        if (f == null) {
            say("المعطيات لا تكفي لترجيح سبب. علّم أعراضاً أكثر.")
            return
        }
        val h = f.hyp
        val drive = when (h.drive) { "نعم" -> "يمكنك القيادة."; "لا" -> "لا تقد السيارة قبل الإصلاح."; else -> "قد بحذر." }
        val test = h.tests.firstOrNull()?.let { " أول فحص: $it." } ?: ""
        say("أرجح سبب: ${h.title}. درجة الترجيح ${f.percent} بالمئة. $drive$test")
    }

    // التحديث
    var update by mutableStateOf<Release?>(null)
        private set
    var updateNote by mutableStateOf<String?>(null)
        private set
    var updating by mutableStateOf(false)
        private set

    fun checkUpdate(manual: Boolean) {
        viewModelScope.launch {
            if (manual) updateNote = "جارٍ البحث عن تحديث..."
            try {
                update = Updater.check(getApplication<Application>())
                updateNote = if (manual && update == null) "لديك آخر نسخة." else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (manual) updateNote = "تعذّر البحث عن تحديث. تحقق من الإنترنت."
            }
        }
    }

    fun installUpdate() {
        val r = update ?: return
        if (updating) return
        updating = true
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                val apk = Updater.download(ctx, r) { updateNote = "جارٍ التنزيل... $it%" }
                updateNote = "اكتمل التنزيل. اضغط «تثبيت» في النافذة."
                Updater.install(ctx, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateNote = "تعذّر التحديث: " + (e.message ?: "")
            }
            updating = false
        }
    }

    init {
        checkUpdate(false)
    }

    val vehicle: Vehicle? get() = kb.vehicles.firstOrNull { it.id == vehicleId }

    fun chooseVehicle(id: String) { vehicleId = id; prefs.edit().putString("vehicle", id).apply() }
    fun chooseFuel(d: Boolean) { diesel = d; prefs.edit().putBoolean("diesel", d).apply() }
    fun saveAiKey(k: String) { aiKey = k.trim(); prefs.edit().putString("aiKey", aiKey).apply() }

    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<BluetoothDevice> = try {
        val m = getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        m.adapter?.bondedDevices?.toList() ?: emptyList()
    } catch (e: SecurityException) {
        emptyList()
    }

    fun connectBluetooth(d: BluetoothDevice) = connect("بلوتوث", BluetoothTransport(d))

    fun connectWifi() {
        val host = wifiAddress.substringBefore(':').trim()
        val port = wifiAddress.substringAfter(':', "35000").trim().toIntOrNull() ?: 35000
        prefs.edit().putString("wifi", wifiAddress).apply()
        connect("واي فاي", WifiTransport(getApplication<Application>(), host, port))
    }

    fun connectDemo() = connect("تجريبي", SimTransport())

    private fun connect(label: String, t: Transport) {
        if (busy != null) return
        disconnect()
        error = null
        busy = "جارٍ الاتصال بالقطعة..."
        viewModelScope.launch {
            val c = ObdClient(t)
            try {
                val proto = c.init()
                client = c
                connected = "$label · $proto"
                busy = null
                scan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                c.close()
                busy = null
                error = "فشل الاتصال: " + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun disconnect() {
        stopLive()
        client?.close()
        client = null
        connected = null
    }

    private fun resetResults() {
        codes = Codes(); readiness = null; vin = null; car = null; freeze = emptyList()
        stats = emptyMap(); flags = emptyList(); findings = emptyList(); aiText = null
    }

    /** فحص كامل: الأكواد ثم الصورة المجمّدة ثم قراءة حية لمدة ثوانٍ */
    fun scan() {
        val c = client ?: run { screen = Screen.Connect; return }
        if (busy != null) return
        stopLive()
        resetResults()
        symptoms = emptySet()
        scanned = false
        error = null
        screen = Screen.Scan
        viewModelScope.launch {
            try {
                busy = "قراءة الأعطال من ذاكرة السيارة..."
                val stored = c.dtcs(false)
                val pending = c.dtcs(true)
                val permanent = quiet { c.permanentDtcs() } ?: emptyList()
                codes = Codes(stored, pending, permanent)
                busy = "قراءة حالة الفحوص ورقم الهيكل..."
                readiness = quiet { c.readiness() }
                vin = quiet { c.vin() }
                quiet { c.isDiesel() }?.let { chooseFuel(it) }
                identify()
                freeze = quiet { c.freezeFrame() } ?: emptyList()

                val samples = HashMap<String, MutableList<Double>>()
                val wanted = listOf(Pids.RPM, Pids.SPEED, Pids.COOLANT, Pids.VOLT, Pids.STFT, Pids.LTFT, Pids.MAP, Pids.MAF, Pids.THROTTLE)
                var usable: List<Pid> = wanted
                val start = System.currentTimeMillis()
                var round = 0
                while (System.currentTimeMillis() - start < 10000 && usable.isNotEmpty()) {
                    val left = 10 - (System.currentTimeMillis() - start) / 1000
                    busy = "مراقبة المحرك... اتركه يعمل على الخامل ($left ث)"
                    for (p in usable) {
                        val v = c.read(p) ?: continue
                        samples.getOrPut(p.code) { ArrayList() }.add(v)
                    }
                    if (round == 0) usable = usable.filter { it.code in samples.keys }
                    round++
                    delay(200)
                }
                stats = samples.mapValues { (_, l) -> Stat(l.average(), l.minOf { it }, l.maxOf { it }) }
                flags = Analyzer.liveFlags(stats, diesel)
                scanned = true
                if (autoSpeak) speakScan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "انقطع الفحص: " + (e.message ?: e.javaClass.simpleName)
                disconnect()
            }
            busy = null
        }
    }

    /** التعرف على السيارة من رقم الهيكل واختيار ملفها تلقائياً */
    private fun identify() {
        val info = vin?.let { Vin.decode(it, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)) }
        car = info
        if (info == null || connected?.startsWith("تجريبي") == true) return
        // لا نغيّر اختيارك إن كان من نفس الشركة
        if (vehicleId != info.familyPetrol && vehicleId != info.familyDiesel) {
            chooseVehicle(if (diesel) info.familyDiesel else info.familyPetrol)
        }
    }

    /** قراءة اختيارية: لا يُفشل غيابها الفحص كله */
    private suspend fun <T> quiet(f: suspend () -> T): T? = try {
        f()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** تشخيص بلا قطعة: أعراض وأكواد تُكتب يدوياً */
    fun startManual() {
        resetResults()
        symptoms = emptySet()
        scanned = false
        screen = Screen.Symptoms
    }

    fun toggleSymptom(s: String) {
        symptoms = if (s in symptoms) symptoms - s else symptoms + s
    }

    private fun allCodes(): Codes {
        val typed = Regex("[PCBU][0-9][0-9A-F]{3}").findAll(manualCodes.uppercase()).map { it.value }.toList()
        return codes.copy(stored = (codes.stored + typed).distinct())
    }

    fun codesForSuggestions(): Codes = allCodes()

    fun diagnose() {
        findings = Analyzer.analyze(kb, allCodes(), symptoms, flags, vehicle)
        aiText = null
        screen = Screen.Result
        if (autoSpeak) speakResult()
    }

    fun answerFollowUp(s: String) {
        symptoms = symptoms + s
        findings = Analyzer.analyze(kb, allCodes(), symptoms, flags, vehicle)
        aiText = null
    }

    fun clearCodes() {
        val c = client ?: return
        viewModelScope.launch {
            busy = "مسح الأعطال..."
            val ok = quiet { c.clearDtcs() } ?: false
            busy = null
            if (ok) scan() else error = "لم تقبل السيارة المسح. أطفئ المحرك واترك المفتاح على التشغيل ثم أعد المحاولة."
        }
    }

    fun report(): String {
        val sb = StringBuilder("تقرير NassCar\n")
        vehicle?.let { sb.append("السيارة: ${it.brand}\n") }
        sb.append("الوقود: ${if (diesel) "ديزل" else "بنزين"}\n")
        vin?.let { sb.append("VIN: $it\n") }
        val cs = allCodes()
        if (cs.all.isNotEmpty()) {
            sb.append("\nالأكواد:\n")
            cs.all.forEach { sb.append("- $it: ${kb.dtc(it).title}${if (it in cs.pending && it !in cs.stored) " (معلّق)" else ""}\n") }
        }
        if (freeze.isNotEmpty()) sb.append("\nلحظة العطل: " + freeze.joinToString("، ") { "${it.first} ${it.second}" } + "\n")
        if (flags.isNotEmpty()) sb.append("\nملاحظات القراءات: " + flags.joinToString("، ") { Analyzer.ruleText[it] ?: it } + "\n")
        if (symptoms.isNotEmpty()) sb.append("\nالأعراض: " + symptoms.joinToString("، ") + "\n")
        if (description.isNotBlank()) sb.append("وصف السائق: $description\n")
        if (findings.isNotEmpty()) {
            sb.append("\nأرجح الأسباب:\n")
            findings.take(5).forEachIndexed { i, f -> sb.append("${i + 1}. ${f.hyp.title} (${f.percent}%)\n") }
        }
        return sb.toString()
    }

    fun askAi() {
        if (aiKey.isEmpty() || aiBusy) return
        aiBusy = true
        aiText = null
        val live = stats.entries.joinToString("، ") { (code, s) ->
            val p = Pids.all.firstOrNull { it.code == code }
            "${p?.name ?: code}: ${Math.round(s.avg * 10) / 10.0} ${p?.unit ?: ""}"
        }
        val prompt = "أنت خبير ميكانيك وكهرباء سيارات. حلّل هذا الفحص وأعط السبب الأرجح، وكيف يتأكد منه الميكانيكي خطوة بخطوة، " +
            "والأخطاء الشائعة التي تجعل الناس يبدّلون قطعاً سليمة. أجب بالعربية باختصار ووضوح، وقل إن كانت المعطيات غير كافية.\n\n" +
            report() + "\nمتوسط القراءات الحية: " + live
        viewModelScope.launch {
            aiText = try {
                Gemini.ask(aiKey, prompt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "تعذّر الحصول على رأي الذكاء الاصطناعي: " + (e.message ?: "")
            }
            aiBusy = false
        }
    }

    fun startLive() {
        val c = client ?: return
        if (liveJob?.isActive == true || busy != null) return
        liveJob = viewModelScope.launch {
            try {
                var usable: List<Pid> = Pids.all
                var first = true
                while (isActive) {
                    for (p in usable) {
                        val v = c.read(p)
                        if (v != null) liveValues[p.code] = v
                    }
                    if (first) {
                        usable = usable.filter { it.code in liveValues.keys }
                        first = false
                    }
                    if (usable.isEmpty()) break
                    delay(150)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "انقطع الاتصال: " + (e.message ?: "")
                client?.close()
                client = null
                connected = null
            }
        }
    }

    fun stopLive() {
        liveJob?.cancel()
        liveJob = null
        liveValues.clear()
    }

    override fun onCleared() {
        speaker.shutdown()
        client?.close()
    }
}
