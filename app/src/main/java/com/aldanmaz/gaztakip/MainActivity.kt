package com.aldanmaz.gaztakip

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F5BD8), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E5FF), onPrimaryContainer = Color(0xFF001B3F),
    secondary = Color(0xFFF59E0B), tertiary = Color(0xFF00897B),
    background = Color(0xFFF5F7FB), surface = Color(0xFFF5F7FB),
    surfaceVariant = Color.White, onSurface = Color(0xFF14181F),
    error = Color(0xFFD32F2F),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4FF), onPrimary = Color(0xFF00255C),
    primaryContainer = Color(0xFF0E3C8F), onPrimaryContainer = Color(0xFFD9E5FF),
    secondary = Color(0xFFFFC857), tertiary = Color(0xFF4DD0C4),
    background = Color(0xFF0E1218), surface = Color(0xFF0E1218),
    surfaceVariant = Color(0xFF1A2029), onSurface = Color(0xFFE6E9EF),
    error = Color(0xFFFF8A80),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) { GazApp() } }
    }
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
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
        shape = RoundedCornerShape(14.dp),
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
    var tab by remember { mutableIntStateOf(0) }
    var factor by remember { mutableFloatStateOf(1f) }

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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) }, label = { Text("Hesap") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) }, label = { Text("Limitler") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Refresh, contentDescription = null) }, label = { Text("12 Ay") })
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Header(
                when (tab) {
                    0 -> "Bugüne kadarki tüketim"
                    1 -> "Aylık limitler ve geçen yıl"
                    else -> "Önümüzdeki 12 ay simülasyonu"
                },
            )
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    0 -> {
                        ResultCard(est, dailyLimit)
                        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
                        SectionCard("Son fatura (PDF)") {
                            Button(onClick = { pdfLauncher.launch(arrayOf("application/pdf")) }, enabled = !busy) {
                                Text("PDF fatura yükle")
                            }
                            Field("Son okuma (gg.aa.yyyy ss:dd)", readAtS) { readAtS = it; save() }
                            Field("Son endeks (m³)", lastIdxS, true) { lastIdxS = it; save() }
                            Field("Birim fiyat (TL/m³, ödenen ÷ m³)", priceS, true) { priceS = it; save() }
                        }
                        SectionCard("Sayaç fotoğrafı") {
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
                        SectionCard("Dönem limitleri") {
                            Field("Dönem bitişi (gg.aa.yyyy)", periodEndS) { periodEndS = it; save() }
                            Field("Aylık limit (Sm³)", monthLimitS, true) { monthLimitS = it; save() }
                            Field("Günlük limit (Sm³)", dailyLimitS, true) { dailyLimitS = it; save() }
                        }
                    }
                    1 -> LimitsPage()
                    else -> SimPage(
                        row = Defaults.rowFor(readAt?.toLocalDate() ?: LocalDate.now()) ?: Defaults.table.last(),
                        price = price ?: 0.0,
                        factor = factor,
                        onFactor = { factor = it },
                    )
                }
            }
        }
    }
}

@Composable
fun Header(subtitle: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(listOf(Color(0xFF0F3D8C), Color(0xFF1E88E5))),
                RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
            )
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Column {
            Text("Gaz Takip", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
        }
    }
}

@Composable
fun ResultCard(est: Estimate?, dailyLimit: Double) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val fg = MaterialTheme.colorScheme.onPrimary
            if (est == null) {
                Text("Fatura, sayaç değeri ve dönem bilgisini tamamlayın.", color = fg)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Tüketim", color = fg.copy(alpha = 0.8f), fontSize = 13.sp)
                    Text("${Fmt.n(est.consumedM3)} m³", color = fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Tahmini tutar", color = fg.copy(alpha = 0.8f), fontSize = 13.sp)
                    Text("${Fmt.n(est.tlToDate)} TL", color = fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text("Geçen süre: ${Fmt.n(est.elapsedDays)} gün (dönem ${Fmt.n(est.periodDays, 0)} gün)", color = fg)
            est.dailyAvg?.let { Text("Günlük ortalama: ${Fmt.n(it)} m³ (limit ${Fmt.n(dailyLimit)})", color = fg) }
            val diff = est.overLimitToDate
            Text(
                if (diff > 0) "⚠ Bugüne kadarki limitin ${Fmt.n(diff)} m³ üstündesiniz (limit ${Fmt.n(est.limitToDate)} m³)"
                else "✓ Bugüne kadarki limitin ${Fmt.n(-diff)} m³ altındasınız (limit ${Fmt.n(est.limitToDate)} m³)",
                color = if (diff > 0) Color(0xFFFFD180) else Color(0xFFB9F6CA),
                fontWeight = FontWeight.SemiBold,
            )
            Text("Aylık limitin %${Fmt.n(est.monthLimitUsedPct, 0)}'i kullanıldı", color = fg)
            if (est.projectedM3 != null && est.projectedTl != null)
                Text("Bu hızla dönem sonu: ${Fmt.n(est.projectedM3)} m³ ≈ ${Fmt.n(est.projectedTl)} TL", color = fg)
            Text(
                "Tutar, son faturadaki ödenen TL/m³ ile hesaplanan tahmindir; gerçek fatura kademe ve devlet desteğine göre değişebilir.",
                color = fg.copy(alpha = 0.75f), fontSize = 11.sp,
            )
        }
    }
}

@Composable
fun LimitsPage() {
    SectionCard("2026 limitleri (2027'de de geçerli) ve geçen yıl tüketimi") {
        Defaults.table.forEach { r ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${r.ay}  ·  ${r.start.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM"))}",
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(if (r.m3 != null) "${r.m3} m³ · ${r.tl} TL" else "devam ediyor", fontSize = 13.sp)
                }
                Text(
                    "Aylık limit ${Fmt.n(r.monthLimit)} Sm³  ·  günlük ${Fmt.n(r.dailyLimit)} Sm³",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
                if (r.m3 != null) {
                    val ratio = (r.m3 / r.monthLimit).toFloat()
                    LinearProgressIndicator(
                        progress = { ratio.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (ratio > 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "Limitin %${Fmt.n(ratio * 100.0, 0)}'i" + if (ratio > 1f) " (limit aşıldı)" else "",
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun SimPage(row: MonthRow, price: Double, factor: Float, onFactor: (Float) -> Unit) {
    val rows = Sim.simulate(row, price, factor.toDouble())
    SectionCard("Varsayım") {
        Text("Birim fiyat: ${Fmt.n(price)} TL/m³ (son fatura)")
        Text("Tüketim: geçen yılın aynı ayı × %${Fmt.n(factor * 100.0, 0)}")
        Slider(value = factor, onValueChange = onFactor, valueRange = 0.5f..1.5f)
        Text(
            "Aralık için gerçek veri olmadığından ${Fmt.n(Sim.DEC_ASSUMED_M3, 0)} m³ varsayıldı. " +
                "Kış aylarında gerçek fatura (destek/kademe nedeniyle) bu fiyattan düşük çıkabilir.",
            fontSize = 12.sp,
        )
    }
    SectionCard("12 aylık tahmin") {
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(r.label, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (r.over > 0) "limit ${Fmt.n(r.limit)} · ${Fmt.n(r.over)} m³ aşım"
                        else "limit ${Fmt.n(r.limit)} · içinde",
                        fontSize = 11.sp,
                        color = if (r.over > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${Fmt.n(r.tl, 0)} TL", fontWeight = FontWeight.Bold)
                    Text("${Fmt.n(r.m3, 0)} m³", fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Toplam", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(
                "${Fmt.n(rows.sumOf { it.tl }, 0)} TL · ${Fmt.n(rows.sumOf { it.m3 }, 0)} m³",
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
