package com.mahmoud.cardoctor.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.sp
import com.mahmoud.cardoctor.AppViewModel
import com.mahmoud.cardoctor.Screen
import com.mahmoud.cardoctor.obd.Pids
import com.mahmoud.cardoctor.util.Updater

@Composable
fun LiveScreen(vm: AppViewModel) {
    LaunchedEffect(vm.connected, vm.busy) { vm.startLive() }
    DisposableEffect(Unit) { onDispose { vm.stopLive() } }
    Page {
        item { Heading("البيانات الحية") }
        vm.error?.let { item { Panel { Note(it, Bad) } } }
        if (vm.connected == null) {
            item {
                Panel {
                    Note("اتصل بالقطعة أولاً.")
                    Button(onClick = { vm.screen = Screen.Connect }) { Text("اتصال") }
                }
            }
        } else {
            val dials = listOf(Pids.RPM, Pids.SPEED, Pids.COOLANT, Pids.VOLT).filter { it.code in vm.liveValues.keys }
            items(dials.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { p ->
                        val v = vm.liveValues[p.code] ?: 0.0
                        val max = when (p.code) { "0C" -> 7000.0; "0D" -> 220.0; "05" -> 130.0; else -> 16.0 }
                        val color = when {
                            p.code == "0C" && v > 5000 -> Bad
                            p.code == "05" && v > 108 -> Bad
                            p.code == "42" && (v < 12.0 || v > 15.0) -> Warn
                            else -> Accent
                        }
                        Gauge(v, max, fmt(v), p.unit, p.name, color, Modifier.weight(1f))
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            items(Pids.all.filter { it.code in vm.liveValues.keys && it !in dials }.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { p ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(CardBg).padding(14.dp)) {
                            Note(p.name)
                            Text("${fmt(vm.liveValues[p.code] ?: 0.0)} ${p.unit}", fontSize = 22.sp, color = Accent)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun LibraryScreen(vm: AppViewModel) {
    var q by remember { mutableStateOf("") }
    var open by remember { mutableStateOf("") }
    val kb = vm.kb
    val text = q.trim()
    val code = text.uppercase()
    val dtcs = if (text.length < 2) emptyList() else kb.dtcs.values.filter { it.code.contains(code) || it.title.contains(text) }.take(20)
    val hyps = kb.hyps.filter { h -> text.isEmpty() || h.title.contains(text) || h.system.contains(text) || h.symptoms.any { it.first.contains(text) } }
    val guides = kb.guides.filter { text.isEmpty() || it.title.contains(text) || it.text.contains(text) || it.category.contains(text) }
    Page {
        item { Heading("المكتبة") }
        item { OutlinedTextField(q, { q = it }, label = { Text("ابحث: كود أو عطل أو عرض") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        if (code.matches(Regex("[PCBU][0-9][0-9A-F]{3}")) && kb.dtcs[code] == null) item {
            Panel { Title(code); Note(kb.dtc(code).title) }
        }
        items(dtcs) { d ->
            Panel { Title(d.code, severityColor(d.severity)); Text(d.title); Note(d.system) }
        }
        if (guides.isNotEmpty()) item { Title("أدلة الفحص", Accent) }
        items(guides) { g ->
            Panel(onClick = { open = if (open == g.id) "" else g.id }) {
                Title(g.title)
                Note("${g.category} · ${g.text}")
                if (open == g.id) Bullets("الخطوات", g.steps)
            }
        }
        if (hyps.isNotEmpty()) item { Title("الأعطال", Accent) }
        items(hyps) { h ->
            Panel(onClick = { open = if (open == h.id) "" else h.id }) {
                Title(h.title, severityColor(h.severity))
                Note(h.system)
                if (open == h.id) {
                    Bullets("الأعراض", h.symptoms.map { it.first })
                    Bullets("الفحوص", h.tests)
                    Bullets("الإصلاح", h.fixes)
                    if (h.note.isNotEmpty()) Note(h.note)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var key by remember { mutableStateOf(vm.aiKey) }
    Page {
        item { Heading("سيارتي") }
        item {
            Panel {
                Title("نوع الوقود")
                Row {
                    FilterChip(selected = !vm.diesel, onClick = { vm.chooseFuel(false) }, label = { Text("بنزين / GPL") })
                    Text("  ")
                    FilterChip(selected = vm.diesel, onClick = { vm.chooseFuel(true) }, label = { Text("ديزل") })
                }
            }
        }
        item {
            Panel {
                Title("الصوت")
                Row {
                    FilterChip(selected = vm.autoSpeak, onClick = { vm.chooseSpeak(true) }, label = { Text("ينطق النتائج وحده") })
                    Text("  ")
                    FilterChip(selected = !vm.autoSpeak, onClick = { vm.chooseSpeak(false) }, label = { Text("صامت") })
                }
            }
        }
        item {
            val context = LocalContext.current
            Panel {
                Title("التحديث")
                Note("النسخة الحالية: " + Updater.installedVersion(context))
                val r = vm.update
                if (r != null) Button(onClick = { vm.installUpdate() }, enabled = !vm.updating) { Text("حدّث إلى ${r.version}") }
                else TextButton(onClick = { vm.checkUpdate(true) }) { Text("ابحث عن تحديث") }
                vm.updateNote?.let { Note(it) }
            }
        }
        item { Title("العلامة والطراز", Accent) }
        items(vm.kb.vehicles) { v ->
            val sel = v.id == vm.vehicleId
            Panel(onClick = { vm.chooseVehicle(if (sel) "" else v.id) }) {
                Title(if (sel) "✓ ${v.brand}" else v.brand, if (sel) Good else Accent)
                Note(v.models)
                if (sel) {
                    Note("المحركات: ${v.engines}")
                    Bullets("أعطال شائعة", v.issues.map { it.title + if (it.note.isNotEmpty()) " — " + it.note else "" })
                    Bullets("نصائح الصيانة", v.tips)
                }
            }
        }
        item {
            Panel {
                Title("مفتاح Gemini (اختياري)")
                Note("يُحفظ في هاتفك فقط. تحصل عليه مجاناً من Google AI Studio.")
                OutlinedTextField(key, { key = it }, label = { Text("المفتاح") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Row {
                    Button(onClick = { vm.saveAiKey(key) }) { Text("حفظ") }
                    TextButton(onClick = { key = ""; vm.saveAiKey("") }) { Text("حذف") }
                }
                if (vm.aiKey.isNotEmpty()) Note("المفتاح محفوظ.", Good)
            }
        }
    }
}
