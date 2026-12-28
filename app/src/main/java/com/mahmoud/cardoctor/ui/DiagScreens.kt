package com.mahmoud.cardoctor.ui

import android.Manifest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mahmoud.cardoctor.AppViewModel
import com.mahmoud.cardoctor.Screen
import com.mahmoud.cardoctor.diag.Analyzer
import com.mahmoud.cardoctor.obd.Pids

@Composable
fun HomeScreen(vm: AppViewModel) {
    val connected = vm.connected != null
    Page {
        item {
            Column {
                Text("NassCar", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Accent)
                Note("طبيب سيارتك")
            }
        }
        vm.update?.let { r ->
            item {
                Panel {
                    Title("تحديث جديد ${r.version}", Accent)
                    Button(onClick = { vm.installUpdate() }, enabled = !vm.updating, modifier = Modifier.fillMaxWidth()) { Text("حدّث الآن") }
                    vm.updateNote?.let { Note(it) }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(210.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Accent.copy(alpha = 0.35f), CardBg)))
                        .border(3.dp, if (connected) Good else Accent, CircleShape)
                        .clickable { if (vm.connected != null) vm.scan() else vm.screen = Screen.Connect },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = Accent, modifier = Modifier.size(46.dp))
                        Text(if (connected) "افحص الآن" else "اتصل وافحص", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    vm.connected?.let { "● متصل: $it" } ?: "○ غير متصل بالسيارة",
                    color = if (connected) Good else Muted, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        item {
            Panel(onClick = { vm.screen = Screen.Settings }) {
                Title(vm.car?.brand ?: vm.vehicle?.brand ?: "سيارتك غير محددة", Accent)
                vm.car?.year?.let { Note("سنة الموديل (تقديرية): $it") }
                vm.vin?.let { Note("رقم الهيكل: $it") }
                Note((if (vm.diesel) "ديزل" else "بنزين / GPL") + " · اضغط للتغيير")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(Icons.Filled.Warning, "الأعطال", "نتيجة آخر فحص", Warn, Modifier.weight(1f)) {
                    vm.screen = if (vm.scanned) Screen.Scan else Screen.Connect
                }
                Tile(Icons.Filled.Speed, "العدّادات", "قراءات المحرك حيّة", Accent, Modifier.weight(1f)) { vm.screen = Screen.Live }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(Icons.Filled.Build, "بالأعراض", "تشخيص بلا قطعة", Bad, Modifier.weight(1f)) { vm.startManual() }
                Tile(Icons.Filled.Info, "المكتبة", "أكواد وأدلة فحص", Good, Modifier.weight(1f)) { vm.screen = Screen.Library }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun ConnectScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 31 ||
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var refresh by remember { mutableStateOf(0) }
    val devices = remember(granted, refresh) { if (granted) vm.pairedDevices() else emptyList() }

    Page {
        item { Heading("الاتصال بقطعة OBD2") }
        vm.busy?.let { item { Panel { Title(it, Accent); LinearProgressIndicator(Modifier.fillMaxWidth()) } } }
        vm.error?.let { item { Panel { Note(it, Bad) } } }
        item {
            Panel {
                Title("بلوتوث")
                Note("اقترن بالقطعة أولاً من إعدادات الهاتف (الرمز غالباً 1234 أو 0000)، ثم اخترها من هنا.")
                if (!granted) {
                    Button(onClick = { ask.launch(Manifest.permission.BLUETOOTH_CONNECT) }) { Text("السماح باستعمال البلوتوث") }
                } else {
                    Row {
                        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { Text("إعدادات البلوتوث") }
                        TextButton(onClick = { refresh++ }) { Text("تحديث القائمة") }
                    }
                    if (devices.isEmpty()) Note("لا توجد أجهزة مقترنة، أو البلوتوث مطفأ.")
                }
            }
        }
        items(devices) { d ->
            Panel(onClick = { vm.connectBluetooth(d) }) {
                Title(d.name ?: "جهاز بلا اسم")
                Note(d.address)
            }
        }
        item {
            Panel {
                Title("واي فاي")
                Note("اتصل بشبكة القطعة من إعدادات الواي فاي أولاً.")
                OutlinedTextField(vm.wifiAddress, { vm.wifiAddress = it }, label = { Text("العنوان والمنفذ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { vm.connectWifi() }) { Text("اتصال") }
            }
        }
        item {
            Panel(onClick = { vm.connectDemo() }) {
                Title("وضع تجريبي", Warn)
                Note("سيارة وهمية لتجربة التطبيق. أرقامها ليست من سيارتك.")
            }
        }
    }
}

@Composable
fun ScanScreen(vm: AppViewModel) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("مسح الأعطال؟") },
            text = { Text("يُطفئ لمبة المحرك ويمحو الأكواد والصورة المجمّدة، ولا يصلح العطل. شارك التقرير قبل المسح.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.clearCodes() }) { Text("امسح") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } },
        )
    }
    Page {
        item { Heading("نتيجة الفحص") }
        if (vm.connected?.startsWith("تجريبي") == true) item { Panel { Note("وضع تجريبي: هذه ليست بيانات سيارتك.", Warn) } }
        vm.busy?.let { item { Panel { Title(it, Accent); LinearProgressIndicator(Modifier.fillMaxWidth()) } } }
        vm.error?.let {
            item {
                Panel {
                    Note(it, Bad)
                    TextButton(onClick = { vm.screen = Screen.Connect }) { Text("إعادة الاتصال") }
                }
            }
        }
        if (vm.scanned) {
            val codes = vm.codes
            item {
                Row {
                    TextButton(onClick = { vm.speakScan() }) { Text("اسمع النتيجة") }
                    TextButton(onClick = { vm.stopSpeaking() }) { Text("إيقاف الصوت") }
                }
            }
            item {
                Panel {
                    val r = vm.readiness
                    val n = codes.all.size
                    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                        Gauge(
                            if (n == 0) 1.0 else n.toDouble(), if (n == 0) 1.0 else 6.0, n.toString(), "أعطال",
                            if (n == 0) "السليم أخضر" else "ما سجّله الحاسوب",
                            if (n == 0) Good else if (n > 2) Bad else Warn, Modifier.size(190.dp, 230.dp),
                        )
                    }
                    vm.car?.let { Note("السيارة: " + it.brand, Accent) }
                    if (r != null) Title(if (r.milOn) "لمبة المحرك مضاءة" else "لمبة المحرك مطفأة", if (r.milOn) Warn else Good)
                    Note(if (codes.all.isEmpty()) "لا توجد أكواد أعطال في حاسوب المحرك." else "عدد الأكواد: ${codes.all.size}")
                    if (r != null && r.incomplete.isNotEmpty()) Note("فحوص لم تكتمل بعد (طبيعي بعد المسح أو فصل البطارية): " + r.incomplete.joinToString("، "))
                    vm.vin?.let { Note("رقم الهيكل: $it") }
                }
            }
            items(codes.all) { code ->
                val info = vm.kb.dtc(code)
                val kind = if (code in codes.stored) "مخزّن" else if (code in codes.pending) "معلّق" else "دائم"
                Panel {
                    Title("$code  ($kind)", severityColor(info.severity))
                    Text(info.title)
                    Note(info.system)
                }
            }
            if (vm.freeze.isNotEmpty()) item {
                Panel {
                    Title("لحظة تسجيل العطل")
                    vm.freeze.forEach { Note("${it.first}: ${it.second}") }
                }
            }
            if (vm.stats.isNotEmpty()) item {
                Panel {
                    Title("قراءات المحرك")
                    vm.stats.forEach { (code, s) ->
                        val p = Pids.all.firstOrNull { it.code == code }
                        if (p != null) Note("${p.name}: ${fmt(s.avg)} ${p.unit}")
                    }
                    vm.flags.forEach { Note("تنبيه: " + (Analyzer.ruleText[it] ?: it), Warn) }
                }
            }
            item {
                Button(onClick = { vm.screen = Screen.Symptoms }, modifier = Modifier.fillMaxWidth()) {
                    Text("التالي: حدّد الأعراض للتشخيص الدقيق")
                }
            }
            item {
                Row {
                    TextButton(onClick = { vm.scan() }) { Text("إعادة الفحص") }
                    TextButton(onClick = { confirm = true }) { Text("مسح الأعطال", color = Bad) }
                }
            }
        }
    }
}

fun fmt(v: Double): String = if (v >= 100 || v <= -100) Math.round(v).toString() else (Math.round(v * 10) / 10.0).toString()

@Composable
private fun CheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Text(label)
    }
}

@Composable
fun SymptomsScreen(vm: AppViewModel) {
    var showAll by remember { mutableStateOf(false) }
    val codes = vm.codesForSuggestions()
    val suggested = Analyzer.suggestedSymptoms(vm.kb, codes, vm.flags)
    val others = Analyzer.allSymptoms(vm.kb).filter { it !in suggested }
    Page {
        item { Heading("ماذا تلاحظ على السيارة؟") }
        item { Note("علّم فقط ما تلاحظه فعلاً.") }
        if (!vm.scanned) item {
            OutlinedTextField(vm.manualCodes, { vm.manualCodes = it }, label = { Text("أكواد الأعطال إن وُجدت، مثل P0300") }, modifier = Modifier.fillMaxWidth())
        }
        if (suggested.isNotEmpty()) {
            item { Title("أعراض مرتبطة بما وجدناه", Accent) }
            items(suggested) { s -> CheckRow(s, s in vm.symptoms) { vm.toggleSymptom(s) } }
            item { TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "إخفاء بقية الأعراض" else "عرض كل الأعراض") } }
        }
        if (showAll || suggested.isEmpty()) items(others) { s -> CheckRow(s, s in vm.symptoms) { vm.toggleSymptom(s) } }
        item {
            OutlinedTextField(vm.description, { vm.description = it }, label = { Text("صف المشكلة بكلماتك (اختياري)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        }
        item { Button(onClick = { vm.diagnose() }, modifier = Modifier.fillMaxWidth()) { Text("شخّص الآن") } }
    }
}

@Composable
fun ResultScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val findings = vm.findings
    val follow = Analyzer.followUps(findings, vm.symptoms)
    val similar = Analyzer.byText(vm.kb, vm.description)
    Page {
        item { Heading("التشخيص") }
        item {
            Row {
                TextButton(onClick = { vm.speakResult() }) { Text("اسمع التشخيص") }
                TextButton(onClick = { vm.stopSpeaking() }) { Text("إيقاف الصوت") }
            }
        }
        vm.error?.let { item { Panel { Note(it, Bad) } } }
        if (findings.isEmpty()) item {
            Panel { Note("لا تكفي المعطيات لترجيح سبب. علّم أعراضاً أكثر أو افحص السيارة بالقطعة.") }
        }
        items(findings) { f ->
            var open by remember(f.hyp.id) { mutableStateOf(f.hyp.id == vm.findings.firstOrNull()?.hyp?.id) }
            val h = f.hyp
            Panel(onClick = { open = !open }) {
                Title(h.title, severityColor(h.severity))
                LinearProgressIndicator(progress = { f.percent / 100f }, modifier = Modifier.fillMaxWidth(), color = severityColor(h.severity))
                Note("درجة الترجيح ${f.percent}% · ${h.system}")
                val drive = when (h.drive) { "نعم" -> "يمكنك القيادة"; "لا" -> "لا تقد السيارة قبل الإصلاح"; else -> "القيادة بحذر" }
                Text(drive, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (h.drive == "لا") Bad else if (h.drive == "نعم") Good else Warn)
                if (open) {
                    Bullets("لماذا هذا الاحتمال", f.why)
                    Bullets("تأكد قبل شراء أي قطعة", h.tests)
                    Bullets("الإصلاح", h.fixes)
                    if (h.note.isNotEmpty()) Note(h.note)
                } else Note("اضغط للتفاصيل")
            }
        }
        if (follow.isNotEmpty()) item {
            Panel {
                Title("لتمييز السبب: هل تلاحظ أيضاً؟", Accent)
                follow.forEach { s -> CheckRow(s, false) { vm.answerFollowUp(s) } }
            }
        }
        if (similar.isNotEmpty()) item { Title("أعطال تشبه وصفك") }
        items(similar) { f ->
            Panel {
                Title(f.title)
                Bullets("الفحوص", f.tests)
                Bullets("الإصلاح", f.fixes)
            }
        }
        item {
            Panel {
                Title("رأي الذكاء الاصطناعي")
                if (vm.aiKey.isEmpty()) {
                    Note("اختياري: أضف مفتاح Gemini الخاص بك في «سيارتي».")
                    TextButton(onClick = { vm.screen = Screen.Settings }) { Text("فتح الإعدادات") }
                } else {
                    Note("يُرسل التقرير (الأكواد والأعراض ورقم الهيكل) إلى خدمة Google.")
                    Button(onClick = { vm.askAi() }, enabled = !vm.aiBusy) { Text(if (vm.aiBusy) "جارٍ التحليل..." else "حلّل") }
                    vm.aiText?.let { Text(it, lineHeight = 22.sp) }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vm.report())
                    context.startActivity(Intent.createChooser(i, "مشاركة التقرير"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("مشاركة التقرير مع الميكانيكي") }
        }
        item { Note("التشخيص ترجيح مبني على المعطيات، وليس بديلاً عن فحص ميكانيكي. في الفرامل والتوجيه والحرارة الزائدة لا تغامر.") }
    }
}
