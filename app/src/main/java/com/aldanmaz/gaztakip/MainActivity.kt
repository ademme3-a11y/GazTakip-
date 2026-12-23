package com.aldanmaz.gaztakip

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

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
    private fun lastKnown(): Pair<Double, Double>? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }
                .maxByOrNull { it.time }?.let { it.latitude to it.longitude }
        } catch (e: Exception) {
            null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var loc by remember { mutableStateOf(lastKnown() ?: (Sun.DEF_LAT to Sun.DEF_LON)) }
            var night by remember { mutableStateOf(Sun.isNight(ZonedDateTime.now(), loc.first, loc.second)) }
            val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) lastKnown()?.let { loc = it }
            }
            LaunchedEffect(Unit) {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED
                ) permLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            // Gün doğumu/batımına göre otomatik gece-gündüz modu (dakikada bir kontrol)
            LaunchedEffect(loc) {
                while (true) {
                    night = Sun.isNight(ZonedDateTime.now(), loc.first, loc.second)
                    delay(60_000)
                }
            }
            MaterialTheme(colorScheme = if (night) DarkColors else LightColors) { GazApp() }
        }
    }
}

@Composable
fun SectionCard(title: String, center: Boolean = false, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            Modifier.padding(16.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            ProvideTextStyle(LocalTextStyle.current.copy(textAlign = if (center) TextAlign.Center else TextAlign.Start)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                content()
            }
        }
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    decimal: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold),
        trailingIcon = trailing,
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
    var p1S by remember { mutableStateOf(prefs.get("p1", "21,66")) }
    var p2S by remember { mutableStateOf(prefs.get("p2", "30,31")) }
    var fS by remember { mutableStateOf(prefs.get("f", "1,0446")) }
    var periodEndS by remember { mutableStateOf(prefs.get("periodEnd", Fmt.date.format(Defaults.periodEndFor(defRow)))) }
    var monthLimitS by remember { mutableStateOf(prefs.get("monthLimit", "157,94")) }
    var dailyLimitS by remember { mutableStateOf(prefs.get("dailyLimit", "5,09")) }
    var meterS by remember { mutableStateOf(prefs.get("meter", "")) }
    var meterAtS by remember { mutableStateOf(prefs.get("meterAt", "")) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var logS by remember { mutableStateOf(prefs.get("log", "")) }
    var byS by remember { mutableStateOf(prefs.get("by", "")) }
    var tab by remember { mutableIntStateOf(0) }
    var factor by remember { mutableFloatStateOf(1f) }

    fun save() = prefs.put(
        "readAt" to readAtS, "lastIdx" to lastIdxS, "price" to priceS, "periodEnd" to periodEndS,
        "monthLimit" to monthLimitS, "p1" to p1S, "p2" to p2S, "f" to fS, "dailyLimit" to dailyLimitS, "meter" to meterS, "meterAt" to meterAtS,
    )

    fun addReading(at: LocalDateTime, m3: Double) {
        logS = ReadingLog.encode(ReadingLog.add(ReadingLog.parse(logS), Reading(at.withSecond(0).withNano(0), m3)))
        prefs.put("log" to logS)
    }

    fun readMeterFrom(uri: Uri) {
        scope.launch {
            busy = true
            status = "Sayaç fotoğrafı okunuyor…"
            try {
                val last = Parsers.parseNumber(lastIdxS) ?: 0.0
                val v = Io.readMeter(ctx, uri, last)
                meterAtS = Fmt.dateTime.format(LocalDateTime.now())
                status = if (v != null) {
                    meterS = Fmt.n(v).replace(".", "")
                    addReading(LocalDateTime.now(), v)
                    "Sayaç okundu: ${Fmt.n(v)} m³ ve Kayıtlar'a eklendi. Yanlışsa düzeltip tekrar kaydedin."
                } else {
                    "Değer okunamadı. Sayaç rakamlarını yakından, düz ve gölgesiz çekin ya da değeri elle yazın."
                }
            } catch (e: Throwable) {
                status = "Fotoğraf okunamadı (${e.javaClass.simpleName}). Değeri elle yazabilirsiniz."
            }
            save()
            busy = false
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = photoUri
        if (ok && u != null) readMeterFrom(u) else status = "Fotoğraf alınamadı."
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
                    byS = ByStore.withInvoice(byS, info)
                    prefs.put("by" to byS)
                    info.tier?.let {
                        p1S = Fmt.n(it.p1).replace(".", ""); p2S = Fmt.n(it.p2).replace(".", "")
                        fS = Fmt.n(it.f, 4).replace(".", "")
                    }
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
    val p1 = Parsers.parseNumber(p1S); val p2 = Parsers.parseNumber(p2S); val fac = Parsers.parseNumber(fS)
    val tier = if (p1 != null && p2 != null && fac != null) Tier(p1, p2, fac) else null
    val est = if (readAt != null && lastIdx != null && meter != null && price != null && periodEnd != null)
        Calc.estimate(readAt, lastIdx, meter, measuredAt, periodEnd, monthLimit, dailyLimit, price, tier)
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
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3 },
                    icon = { Icon(Icons.Filled.Menu, contentDescription = null) }, label = { Text("Kayıtlar") })
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Header(
                when (tab) {
                    0 -> "Bugüne kadarki tüketim"
                    1 -> "Aylık limitler ve geçen yıl"
                    3 -> "Sayaç kayıtları ve aralık tüketimi"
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
                        ResultCard(
                            est, dailyLimit, readAt, measuredAt,
                            if (est != null && tier != null) {
                                val sm = est.consumedM3 * tier.f
                                if (tier.exceeds(est.consumedM3, est.limitToDate))
                                    "Günlük limit aşıldı (${Fmt.n(sm)} > ${Fmt.n(est.limitToDate)} Sm³): tamamı 2. kademe ${Fmt.n(tier.p2)} TL/Sm³"
                                else
                                    "Günlük limit içinde (${Fmt.n(sm)} ≤ ${Fmt.n(est.limitToDate)} Sm³): tamamı 1. kademe ${Fmt.n(tier.p1)} TL/Sm³"
                            } else "Kademe fiyatı yok: ortalama fiyat kullanıldı",
                        )
                        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        SectionCard("Son fatura (PDF)", center = true) {
                            Button(onClick = { pdfLauncher.launch(arrayOf("application/pdf")) }, enabled = !busy) {
                                Text("PDF fatura yükle")
                            }
                            Field("Son okuma (gg.aa.yyyy ss:dd)", readAtS) { readAtS = it; save() }
                            Field("Son endeks (m³)", lastIdxS, true) { lastIdxS = it; save() }
                            Field("Ortalama fiyat (TL/m³, yalnız kademe yoksa)", priceS, true) { priceS = it; save() }
                            Field("1. kademe fiyatı (TL/Sm³, KDV dahil)", p1S, true) { p1S = it; save() }
                            Field("2. kademe fiyatı (TL/Sm³, KDV dahil)", p2S, true) { p2S = it; save() }
                            Field("m³ → Sm³ katsayısı", fS, true) { fS = it; save() }
                        }
                        SectionCard("Sayaç fotoğrafı", center = true) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                                Button(onClick = {
                                    val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
                                    val f = File(dir, "sayac_${System.currentTimeMillis()}.jpg")
                                    val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                                    photoUri = u
                                    cameraLauncher.launch(u)
                                }, enabled = !busy) { Text("Fotoğraf çek") }
                                OutlinedButton(onClick = { galleryLauncher.launch("image/*") }, enabled = !busy) {
                                    Text("Galeriden")
                                }
                            }
                            Field("Sayaç değeri (m³)", meterS, true) { meterS = it; save() }
                            Field(
                                "Sayaç okuma zamanı (🔄 = şimdi)", meterAtS,
                                trailing = {
                                    IconButton(onClick = {
                                        meterAtS = Fmt.dateTime.format(LocalDateTime.now()); save()
                                    }) { Icon(Icons.Filled.Refresh, contentDescription = "Şimdiki zamanla güncelle") }
                                },
                            ) { meterAtS = it; save() }
                            OutlinedButton(onClick = {
                                val v = Parsers.parseNumber(meterS)
                                val t = Parsers.parseDateTime(meterAtS)
                                if (v != null && t != null) {
                                    addReading(t, v)
                                    status = "Kayıt eklendi: ${Fmt.dateTime.format(t)} · ${Fmt.n(v)} m³"
                                } else status = "Kayıt için geçerli bir sayaç değeri ve zaman girin."
                            }) { Text("Kaydı ekle (Kayıtlar sayfası)") }
                        }
                        SectionCard("Dönem limitleri", center = true) {
                            Field("Dönem bitişi (gg.aa.yyyy)", periodEndS) { periodEndS = it; save() }
                            Field("Aylık limit (Sm³)", monthLimitS, true) { monthLimitS = it; save() }
                            Field("Günlük limit (Sm³)", dailyLimitS, true) { dailyLimitS = it; save() }
                        }
                    }
                    1 -> LimitsPage(
                        price = price ?: 0.0,
                        tier = tier,
                        factor = factor,
                        by = ByStore.parse(byS),
                        liveAy = Defaults.rowFor(readAt?.toLocalDate() ?: LocalDate.now())?.ay,
                        liveM3 = est?.consumedM3,
                        liveTl = est?.tlToDate,
                    )
                    3 -> LogPage(
                        entries = ReadingLog.combined(
                            ReadingLog.parse(logS),
                            if (readAt != null && lastIdx != null) Reading(readAt, lastIdx, true) else null,
                        ),
                        onDelete = { r ->
                            logS = ReadingLog.encode(ReadingLog.remove(ReadingLog.parse(logS), r))
                            prefs.put("log" to logS)
                        },
                    )
                    else -> SimPage(
                        row = Defaults.rowFor(readAt?.toLocalDate() ?: LocalDate.now()) ?: Defaults.table.last(),
                        price = price ?: 0.0,
                        tier = tier,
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
fun Stat(label: String, value: String, size: Int = 22) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, modifier = Modifier.alpha(0.8f), fontSize = 12.sp)
        Text(value, fontSize = size.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** İki kademe sonucunu yan yana gösterir; uygulanan kademe ✓ ve kalın. */
@Composable
fun TierLine(title: String, t1: Double, t2: Double, over: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, modifier = Modifier.alpha(0.8f), fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                (if (!over) "✓ " else "") + "1. kademe: ${Fmt.n(t1, 0)} TL",
                fontSize = if (!over) 17.sp else 14.sp,
                fontWeight = if (!over) FontWeight.ExtraBold else FontWeight.Normal,
                modifier = Modifier.alpha(if (!over) 1f else 0.7f),
            )
            Text(
                (if (over) "✓ " else "") + "2. kademe: ${Fmt.n(t2, 0)} TL",
                fontSize = if (over) 17.sp else 14.sp,
                fontWeight = if (over) FontWeight.ExtraBold else FontWeight.Normal,
                modifier = Modifier.alpha(if (over) 1f else 0.7f),
            )
        }
    }
}

@Composable
fun ResultCard(est: Estimate?, dailyLimit: Double, readAt: LocalDateTime?, measuredAt: LocalDateTime, tierNote: String) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
        val fg = MaterialTheme.colorScheme.onPrimary
        Column(
            Modifier.padding(20.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProvideTextStyle(LocalTextStyle.current.copy(textAlign = TextAlign.Center, color = fg)) {
                if (est == null) {
                    Text("Fatura, sayaç değeri ve dönem bilgisini tamamlayın.")
                    return@ProvideTextStyle
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("Tüketim", "${Fmt.n(est.consumedM3)} m³", 30)
                    Stat("Tahmini tutar", "${Fmt.n(est.tlToDate)} TL", 30)
                }
                if (est.toDateT1 != null && est.toDateT2 != null)
                    TierLine("Bugüne kadar", est.toDateT1, est.toDateT2, est.toDateOver)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("Geçen süre", "${Fmt.n(est.elapsedDays)} gün")
                    Stat("Günlük ortalama", est.dailyAvg?.let { "${Fmt.n(it)} m³" } ?: "-")
                }
                val diff = est.overLimitToDate
                // Limit üstü: beyaz kutu içinde kırmızı yazı; altında: yeşil
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (diff > 0) "⚠ Bugüne kadarki limitin ${Fmt.n(diff)} m³ ÜSTÜNDESİNİZ\n(limit ${Fmt.n(est.limitToDate)} m³, günlük ${Fmt.n(dailyLimit)})"
                        else "✓ Bugüne kadarki limitin ${Fmt.n(-diff)} m³ altındasınız\n(limit ${Fmt.n(est.limitToDate)} m³, günlük ${Fmt.n(dailyLimit)})",
                        color = if (diff > 0) Color(0xFFD50000) else Color(0xFF1B7F3B),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("Aylık limit kullanımı", "%${Fmt.n(est.monthLimitUsedPct, 0)}")
                    Stat(
                        "Bu hızla dönem sonu",
                        if (est.projectedM3 != null && est.projectedTl != null)
                            "${Fmt.n(est.projectedM3, 0)} m³ · ${Fmt.n(est.projectedTl, 0)} TL" else "-",
                        18,
                    )
                }
                if (est.projT1 != null && est.projT2 != null)
                    TierLine("Dönem sonu (bu hızla)", est.projT1, est.projT2, est.projOver)
                Text(
                    "Son okuma: ${readAt?.let { Fmt.dateTime.format(it) } ?: "?"}  →  Sayaç: ${Fmt.dateTime.format(measuredAt)}",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                )
                Text(tierNote, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Tutar, son faturadaki kademe fiyatlarıyla hesaplanan tahmindir; gerçek fatura kademe ve devlet desteğine göre değişebilir.",
                    color = fg.copy(alpha = 0.75f), fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
fun RowScope.GridCell(
    text: String, weight: Float, bg: Color, fg: Color, line: Color,
    bold: Boolean = false, height: Dp = 36.dp, onClick: (() -> Unit)? = null,
) {
    Box(
        Modifier.weight(weight).height(height).background(bg).border(0.5.dp, line)
            .let { if (onClick != null) it.clickable { onClick() } else it },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, fontSize = 11.sp, lineHeight = 12.sp, color = fg, maxLines = 2, textAlign = TextAlign.Center,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** Excel benzeri ızgara: çizgili hücreler, başlık satırı, şeritli satırlar, toplam satırı. */
@Composable
fun LimitsPage(
    price: Double,
    tier: Tier?,
    factor: Float,
    by: Map<String, Pair<Double, Double>>,
    liveAy: String?,
    liveM3: Double?,
    liveTl: Double?,
) {
    val rows = Sim.simulate(Defaults.cycleStart, price, factor.toDouble(), tier)
    val cs = MaterialTheme.colorScheme
    val line = cs.onSurface.copy(alpha = 0.35f)
    val weights = listOf(1.2f, 1f, 1.1f, 1f, 1f, 1f, 1.1f, 1.1f, 1.15f)
    val heads = listOf("Ay", "Limit", "TahTL", "TahM3", "GyM3", "ByM3", "GyTL", "ByTL", "Gy/By %")

    Column(Modifier.fillMaxWidth().border(1.dp, line)) {
        Row {
            heads.forEachIndexed { i, h -> GridCell(h, weights[i], cs.primary, cs.onPrimary, line, true, 40.dp) }
        }
        var tTl = 0.0; var tM3 = 0.0; var gM3 = 0.0; var gTl = 0.0; var bM3 = 0.0; var bTl = 0.0
        rows.forEachIndexed { n, r ->
            val live = r.ay == liveAy
            val b: Pair<Double, Double>? = by[r.ay] ?: if (live && liveM3 != null && liveTl != null) liveM3 to liveTl else null
            val star = if (by[r.ay] == null) "*" else ""
            val gyM3 = r.actualM3?.toDouble()
            val gyTl = r.actualTl?.toDouble()
            val pct = if (b != null && gyM3 != null && gyM3 > 0) (b.first - gyM3) / gyM3 * 100 else null
            tTl += r.tl; tM3 += r.m3
            if (gyM3 != null) gM3 += gyM3
            if (gyTl != null) gTl += gyTl
            if (b != null) { bM3 += b.first; bTl += b.second }
            val bg = if (n % 2 == 0) cs.surfaceVariant else cs.primaryContainer.copy(alpha = 0.35f)
            val fg = cs.onSurface
            val over = b != null && b.first > r.limit
            Row {
                GridCell(r.label.replace(" 20", " "), weights[0], bg, fg, line, true)
                GridCell(Fmt.n(r.limit, 0), weights[1], bg, fg, line)
                GridCell(Fmt.n(r.tl, 0), weights[2], bg, fg, line)
                GridCell(Fmt.n(r.m3, 0), weights[3], bg, fg, line)
                GridCell(gyM3?.let { Fmt.n(it, 0) } ?: "-", weights[4], bg, fg, line)
                GridCell(b?.let { Fmt.n(it.first, 0) + star } ?: "-", weights[5], bg, if (over) cs.error else fg, line, true)
                GridCell(gyTl?.let { Fmt.n(it, 0) } ?: "-", weights[6], bg, fg, line)
                GridCell(b?.let { Fmt.n(it.second, 0) + star } ?: "-", weights[7], bg, fg, line, true)
                GridCell(
                    pct?.let { (if (it > 0) "+" else "") + Fmt.n(it, 0) + "%" } ?: "-", weights[8], bg,
                    if (pct == null) fg else if (pct > 0) cs.error else cs.tertiary, line, true,
                )
            }
        }
        val tb = cs.primaryContainer
        val tf = cs.onPrimaryContainer
        Row {
            GridCell("Toplam", weights[0], tb, tf, line, true)
            GridCell("", weights[1], tb, tf, line)
            GridCell(Fmt.n(tTl, 0), weights[2], tb, tf, line, true)
            GridCell(Fmt.n(tM3, 0), weights[3], tb, tf, line, true)
            GridCell(Fmt.n(gM3, 0), weights[4], tb, tf, line, true)
            GridCell(Fmt.n(bM3, 0), weights[5], tb, tf, line, true)
            GridCell(Fmt.n(gTl, 0), weights[6], tb, tf, line, true)
            GridCell(Fmt.n(bTl, 0), weights[7], tb, tf, line, true)
            GridCell("", weights[8], tb, tf, line)
        }
    }
    Text(
        "Tah = son fatura fiyatı ve geçen yıl tüketimiyle tahmin · Gy = geçen yıl (2026 tablosu) · By = bu yıl gerçekleşen " +
            "(fatura PDF'i yüklendikçe dolar) · * = fatura henüz yok, bugüne kadarki tüketim ve tahmini tutar · " +
            "Gy/By % = bu yılın geçen yıla göre değişimi.",
        fontSize = 11.sp, color = cs.onSurface.copy(alpha = 0.7f),
    )
}

@Composable
fun SimPage(row: MonthRow, price: Double, tier: Tier?, factor: Float, onFactor: (Float) -> Unit) {
    val rows = Sim.simulate(row, price, factor.toDouble(), tier)
    SectionCard("Varsayım") {
        Text(if (tier != null) "Fiyat: limit içi tamamı ${Fmt.n(tier.p1)}, limit aşılırsa tamamı ${Fmt.n(tier.p2)} TL/Sm³" else "Birim fiyat: ${Fmt.n(price)} TL/m³ (son fatura)")
        Text("Tüketim: geçen yılın aynı ayı × %${Fmt.n(factor * 100.0, 0)}")
        Slider(value = factor, onValueChange = onFactor, valueRange = 0.5f..1.5f)
        Text(
            "Aralık için gerçek veri olmadığından ${Fmt.n(Sim.DEC_ASSUMED_M3, 0)} m³ varsayıldı. " +
                "Aylık limit aşılmazsa tüm tüketim 1. kademe, aşılırsa tüm tüketim 2. kademe fiyatıyla hesaplanır.",
            fontSize = 12.sp,
        )
    }
    SectionCard("12 aylık tahmin") {
        rows.forEach { r ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(r.label, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Fatura kesim: ${Fmt.date.format(r.cutDate)}", fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${Fmt.n(r.tl, 0)} TL", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("${Fmt.n(r.m3, 0)} m³ (tahmin)", fontSize = 12.sp)
                    }
                }
                Text(
                    "Gerçekleşen: " + (if (r.actualM3 != null) "${r.actualM3} m³ · ${r.actualTl} TL ödendi" else "henüz yok"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (r.over > 0) "Limit ${Fmt.n(r.limit)} Sm³ · ${Fmt.n(r.over)} m³ aşım"
                    else "Limit ${Fmt.n(r.limit)} Sm³ · limit içinde",
                    fontSize = 11.sp,
                    color = if (r.over > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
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

private fun rd(r: Reading) = Fmt.dateTime.format(r.at) + " · " + Fmt.n(r.m3) + " m³" + if (r.baseline) " (fatura)" else ""

@Composable
fun EntryPicker(label: String, items: List<Reading>, selected: Int, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text("$label: ${rd(items[selected])}", fontSize = 13.sp) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEachIndexed { i, r ->
                DropdownMenuItem(text = { Text(rd(r)) }, onClick = { onSelect(i); open = false })
            }
        }
    }
}

@Composable
fun IntervalStats(iv: Interval) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        Stat("Tüketim", "${Fmt.n(iv.dm3)} m³", 26)
        Stat("Süre", "${Fmt.n(iv.days)} gün", 26)
        Stat("Günlük", iv.perDay?.let { "${Fmt.n(it)} m³" } ?: "-", 26)
    }
}

@Composable
fun LogPage(entries: List<Reading>, onDelete: (Reading) -> Unit) {
    val cs = MaterialTheme.colorScheme
    if (entries.size < 2) {
        SectionCard("Sayaç kayıtları", center = true) {
            Text("Henüz yeterli kayıt yok. Hesap sayfasında sayaç fotoğrafı okutun veya \"Kaydı ekle\" ile değer kaydedin; en az bir kayıt faturadaki son okumayla karşılaştırılır.")
            entries.forEach { Text(rd(it)) }
        }
        return
    }
    var si by remember { mutableStateOf(-1) }
    var ei by remember { mutableStateOf(-1) }
    val s = (if (si < 0) entries.size - 2 else si).coerceIn(0, entries.size - 1)
    val e = (if (ei < 0) entries.size - 1 else ei).coerceIn(0, entries.size - 1)
    val a = minOf(s, e); val b = maxOf(s, e)

    SectionCard("Son iki kayıt arası", center = true) {
        val last = Interval(entries[entries.size - 2], entries[entries.size - 1])
        Text("${Fmt.dateTime.format(last.from.at)}  →  ${Fmt.dateTime.format(last.to.at)}", fontSize = 13.sp)
        IntervalStats(last)
    }
    SectionCard("İki tarih arası tüketim", center = true) {
        EntryPicker("Başlangıç", entries, s) { si = it }
        EntryPicker("Bitiş", entries, e) { ei = it }
        if (a != b) {
            IntervalStats(Interval(entries[a], entries[b]))
        } else Text("Farklı iki kayıt seçin.")
    }
    SectionCard("Tüm kayıtlar") {
        val line = cs.onSurface.copy(alpha = 0.35f)
        val w = listOf(2.2f, 1.2f, 1.2f, 1.1f, 1.1f, 0.7f)
        Column(Modifier.fillMaxWidth().border(1.dp, line)) {
            Row {
                listOf("Tarih saat", "Sayaç m³", "Fark m³", "Süre gün", "Günlük m³", "").forEachIndexed { i, h ->
                    GridCell(h, w[i], cs.primary, cs.onPrimary, line, true, 40.dp)
                }
            }
            entries.indices.reversed().forEachIndexed { n, i ->
                val r = entries[i]
                val iv = if (i > 0) Interval(entries[i - 1], r) else null
                val bg = if (n % 2 == 0) cs.surfaceVariant else cs.primaryContainer.copy(alpha = 0.35f)
                val fg = cs.onSurface
                Row {
                    GridCell(Fmt.dateTime.format(r.at) + if (r.baseline) "\nfatura" else "", w[0], bg, fg, line, r.baseline)
                    GridCell(Fmt.n(r.m3), w[1], bg, fg, line, true)
                    GridCell(iv?.let { "+" + Fmt.n(it.dm3) } ?: "-", w[2], bg, fg, line, true)
                    GridCell(iv?.let { Fmt.n(it.days) } ?: "-", w[3], bg, fg, line)
                    GridCell(iv?.perDay?.let { Fmt.n(it) } ?: "-", w[4], bg, fg, line)
                    GridCell(if (r.baseline) "" else "✕", w[5], bg, cs.error, line, true, onClick = if (r.baseline) null else ({ onDelete(r) }))
                }
            }
        }
        Text("Fark = bir önceki kayda göre. ✕ = kaydı sil. İlk satır faturadaki son okumadır (silinemez).", fontSize = 11.sp)
    }
}
