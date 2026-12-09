package com.aldanmaz.gaztakip

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { GazApp() } }
    }
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
fun Field(label: String, value: String, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = if (decimal) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
    )
}

@Composable
fun GazApp() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Prefs(ctx) }

    // Varsayılanlar: 03.12.2026 13:47 faturası, Aralık dönemi
    val defRow = Defaults.table.last()
    var readAtS by remember { mutableStateOf(prefs.get("readAt", "03.12.2026 13:47")) }
    var lastIdxS by remember { mutableStateOf(prefs.get("lastIdx", "59")) }
    var priceS by remember { mutableStateOf(prefs.get("price", "31,05")) }
    var periodEndS by remember { mutableStateOf(prefs.get("periodEnd", Fmt.date.format(Defaults.periodEndFor(defRow)))) }
    var monthLimitS by remember { mutableStateOf(prefs.get("monthLimit", "157,94")) }
    var dailyLimitS by remember { mutableStateOf(prefs.get("dailyLimit", "5,09")) }
    var meterS by remember { mutableStateOf(prefs.get("meter", "")) }
    var meterAtS by remember { mutableStateOf(prefs.get("meterAt", "")) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    fun save() = prefs.put(
        "readAt" to readAtS, "lastIdx" to lastIdxS, "price" to priceS, "periodEnd" to periodEndS,
        "monthLimit" to monthLimitS, "dailyLimit" to dailyLimitS, "meter" to meterS, "meterAt" to meterAtS,
    )

    fun readMeterFrom(uri: Uri) {
        scope.launch {
            busy = true
            status = "Sayaç fotoğrafı okunuyor…"
            try {
                val text = Io.imageText(ctx, uri)
                val last = Parsers.parseNumber(lastIdxS) ?: 0.0
                val v = Parsers.parseMeter(text, last)
                if (v != null) {
                    meterS = Fmt.n(v).replace(".", "")
                    meterAtS = Fmt.dateTime.format(LocalDateTime.now())
                    status = "Sayaç okundu: ${Fmt.n(v)} m³. Yanlışsa aşağıdan düzeltin."
                } else {
                    status = "Fotoğraftan değer okunamadı. Değeri elle yazın (son hane dönen tekerlek, 2 ondalık yeterli)."
                    meterAtS = Fmt.dateTime.format(LocalDateTime.now())
                }
            } catch (e: Exception) {
                status = "Fotoğraf okunamadı: ${e.message}"
            }
            save()
            busy = false
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = photoUri
        if (ok && u != null) readMeterFrom(u)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) readMeterFrom(uri)
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            status = "Fatura okunuyor…"
            try {
                val info = Parsers.parseInvoice(Io.pdfText(ctx, uri))
                if (info == null) {
                    status = "Faturada son okuma tarihi/endeks bulunamadı. Enerya e-Arşiv PDF'i mi?"
                } else {
                    readAtS = Fmt.dateTime.format(info.readAt)
                    lastIdxS = Fmt.n(info.lastIndex).replace(".", "")
                    info.pricePerM3?.let { priceS = Fmt.n(it).replace(".", "") }
                    // Dönem ayarlarını 2026 tablosundan al (varsa)
                    Defaults.rowFor(info.readAt.toLocalDate())?.let {
                        monthLimitS = Fmt.n(it.monthLimit).replace(".", "")
                        dailyLimitS = Fmt.n(it.dailyLimit).replace(".", "")
                        periodEndS = Fmt.date.format(Defaults.periodEndFor(it))
                    }
                    status = "Fatura okundu: son okuma ${readAtS}, endeks ${Fmt.n(info.lastIndex)}" +
                        (info.pricePerM3?.let { ", ${Fmt.n(it)} TL/m³" } ?: "")
                }
            } catch (e: Exception) {
                status = "PDF okunamadı: ${e.message}"
            }
            save()
            busy = false
        }
    }

    // Hesap
    val readAt = Parsers.parseDateTime(readAtS)
    val lastIdx = Parsers.parseNumber(lastIdxS)
    val meter = Parsers.parseNumber(meterS)
    val price = Parsers.parseNumber(priceS)
    val periodEnd = Parsers.parseDate(periodEndS)
    val monthLimit = Parsers.parseNumber(monthLimitS) ?: 0.0
    val dailyLimit = Parsers.parseNumber(dailyLimitS) ?: 0.0
    val measuredAt = Parsers.parseDateTime(meterAtS) ?: LocalDateTime.now()
    val est = if (readAt != null && lastIdx != null && meter != null && price != null && periodEnd != null)
        Calc.estimate(readAt, lastIdx, meter, measuredAt, periodEnd, monthLimit, dailyLimit, price)
    else null

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Gaz Takip", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        SectionCard("1) Son fatura (PDF)") {
            Button(onClick = { pdfLauncher.launch(arrayOf("application/pdf")) }, enabled = !busy) {
                Text("PDF fatura yükle")
            }
            Field("Son okuma (gg.aa.yyyy ss:dd)", readAtS) { readAtS = it; save() }
            Field("Son endeks (m³)", lastIdxS, true) { lastIdxS = it; save() }
            Field("Birim fiyat (TL/m³, ödenen ÷ m³)", priceS, true) { priceS = it; save() }
        }

        SectionCard("2) Sayaç fotoğrafı") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
                    val f = File(dir, "sayac_${System.currentTimeMillis()}.jpg")
                    val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                    photoUri = u
                    cameraLauncher.launch(u)
                }, enabled = !busy) { Text("Fotoğraf çek") }
                OutlinedButton(onClick = { galleryLauncher.launch("image/*") }, enabled = !busy) {
                    Text("Galeriden seç")
                }
            }
            Field("Sayaç değeri (m³)", meterS, true) { meterS = it; save() }
            Field("Okuma zamanı", meterAtS) { meterAtS = it; save() }
        }

        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)

        SectionCard("3) Dönem limitleri") {
            Field("Dönem bitişi (gg.aa.yyyy)", periodEndS) { periodEndS = it; save() }
            Field("Aylık limit (Sm³)", monthLimitS, true) { monthLimitS = it; save() }
            Field("Günlük limit (Sm³)", dailyLimitS, true) { dailyLimitS = it; save() }
        }

        SectionCard("Sonuç") {
            if (est == null) {
                Text("Fatura, sayaç değeri ve dönem bilgisini tamamlayın.")
            } else {
                Text("Tüketim: ${Fmt.n(est.consumedM3)} m³", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Tahmini tutar (bugüne kadar): ${Fmt.n(est.tlToDate)} TL", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Geçen süre: ${Fmt.n(est.elapsedDays)} gün (dönem ${Fmt.n(est.periodDays, 0)} gün)")
                est.dailyAvg?.let { Text("Günlük ortalama: ${Fmt.n(it)} m³ (limit ${Fmt.n(dailyLimit)})") }
                val diff = est.overLimitToDate
                Text(
                    if (diff > 0) "Bugüne kadarki limitin ${Fmt.n(diff)} m³ ÜSTÜNDESİNİZ (limit ${Fmt.n(est.limitToDate)} m³)"
                    else "Bugüne kadarki limitin ${Fmt.n(-diff)} m³ altındasınız (limit ${Fmt.n(est.limitToDate)} m³)",
                    color = if (diff > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Text("Aylık limitin %${Fmt.n(est.monthLimitUsedPct, 0)}'i kullanıldı")
                if (est.projectedM3 != null && est.projectedTl != null)
                    Text("Bu hızla dönem sonu: ${Fmt.n(est.projectedM3)} m³ ≈ ${Fmt.n(est.projectedTl)} TL")
                Text(
                    "Tutar, son faturadaki ödenen TL/m³ ile hesaplanan tahmindir; gerçek fatura kademe ve devlet desteğine göre farklı çıkabilir.",
                    fontSize = 12.sp,
                )
            }
        }

        SectionCard("2026 tablosu") {
            Row(Modifier.fillMaxWidth()) {
                listOf("Ay", "Okuma", "Aylık", "Günlük", "m³", "TL").forEach {
                    Text(it, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Defaults.table.forEach { r ->
                Row(Modifier.fillMaxWidth()) {
                    Text(r.ay, Modifier.weight(1f), fontSize = 12.sp)
                    Text(r.start.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM")), Modifier.weight(1f), fontSize = 12.sp)
                    Text(Fmt.n(r.monthLimit), Modifier.weight(1f), fontSize = 12.sp)
                    Text(Fmt.n(r.dailyLimit), Modifier.weight(1f), fontSize = 12.sp)
                    Text(r.m3?.toString() ?: "-", Modifier.weight(1f), fontSize = 12.sp)
                    Text(r.tl?.toString() ?: "-", Modifier.weight(1f), fontSize = 12.sp)
                }
            }
        }
    }
}
