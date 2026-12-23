package com.aldanmaz.gaztakip

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

/** 2026 tablosundaki bir satır. [start] = o dönemin başladığı fatura okuma tarihi. */
data class MonthRow(
    val ay: String,
    val start: LocalDate,
    val monthLimit: Double,
    val dailyLimit: Double,
    val m3: Int?,
    val tl: Int?,
)

object Defaults {
    private fun d(day: Int, month: Int) = LocalDate.of(2026, month, day)

    val table = listOf(
        MonthRow("Ocak", d(9, 1), 221.24, 7.14, 158, 2580),
        MonthRow("Şubat", d(10, 2), 230.02, 8.22, 166, 2700),
        MonthRow("Mart", d(8, 3), 220.43, 7.11, 104, 1730),
        MonthRow("Nisan", d(5, 4), 124.95, 4.17, 59, 1000),
        MonthRow("Mayıs", d(5, 5), 55.37, 1.79, 29, 590),
        MonthRow("Haziran", d(4, 6), 21.61, 0.72, 13, 290),
        MonthRow("Temmuz", d(4, 7), 16.33, 0.53, 13, 280),
        MonthRow("Ağustos", d(4, 8), 14.09, 0.45, 12, 280),
        MonthRow("Eylül", d(2, 9), 14.93, 0.50, 12, 250),
        MonthRow("Ekim", d(4, 10), 16.94, 0.55, 14, 350),
        MonthRow("Kasım", d(4, 11), 41.86, 1.40, 57, 1770),
        MonthRow("Aralık", d(3, 12), 157.94, 5.09, null, null),
    )

    /** 2027 ve sonrası: 2026 limitleri aynen geçerli (okuma günleri 2026'dakiyle aynı varsayılır). */
    private fun shifted(years: Long) = table.map { it.copy(start = it.start.plusYears(years), m3 = null, tl = null) }
    val all: List<MonthRow> = table + shifted(1) + shifted(2)

    /** Takip döngüsünün ilk dönemi (Aralık 2026). "Bu yıl" değerleri bu dönemden itibaren tutulur. */
    val cycleStart: MonthRow get() = table.last()

    /** [date] tarihli faturanın kapattığı dönem (bir önceki satır). */
    fun endedRow(date: LocalDate): MonthRow? {
        val cur = rowFor(date) ?: return null
        return all.getOrNull(all.indexOf(cur) - 1)
    }

    /** Verilen okuma tarihini kapsayan satır (başlangıcı o tarihten önce veya o tarih olan son satır). */
    fun rowFor(date: LocalDate): MonthRow? = all.lastOrNull { !it.start.isAfter(date) }

    /** Dönemin bitişi: sonraki satırın başlangıcı, yoksa +31 gün (kullanıcı değiştirebilir). */
    fun periodEndFor(row: MonthRow): LocalDate {
        val i = all.indexOf(row)
        return all.getOrNull(i + 1)?.start ?: row.start.plusDays(31)
    }
}

const val KDV = 1.20

/**
 * 1. kademe (limit içi) ve 2. kademe (limit üstü) fiyatı, TL/Sm³ KDV dahil; [f] = m³→Sm³ katsayısı.
 * Kural: tüketim aylık limiti AŞMAZSA tamamı 1. kademe; aşarsa (örn. limit 100, tüketim 101) TÜM tüketim 2. kademe.
 */
data class Tier(val p1: Double, val p2: Double, val f: Double) {
    fun exceeds(m3: Double, limitSm: Double) = m3 * f > limitSm
    fun at1(m3: Double) = m3 * f * p1
    fun at2(m3: Double) = m3 * f * p2
    fun cost(m3: Double, limitSm: Double): Double = m3 * f * (if (exceeds(m3, limitSm)) p2 else p1)
}

data class InvoiceInfo(
    val readAt: LocalDateTime,
    val lastIndex: Double,
    val billedM3: Double?,
    val payable: Double?,
    val t1Sm: Double? = null,
    val t1Tl: Double? = null,
    val t2Sm: Double? = null,
    val t2Tl: Double? = null,
) {
    /** Faturadaki kademe fiyatları (KDV dahil, TL/Sm³) ve m³→Sm³ katsayısı. */
    val tier: Tier? get() {
        val a = t1Sm; val b = t1Tl; val c = t2Sm; val d = t2Tl; val m = billedM3
        if (a == null || b == null || c == null || d == null || m == null || a <= 0 || c <= 0 || m <= 0) return null
        return Tier(b * KDV / a, d * KDV / c, (a + c) / m)
    }

    /** Faturada ödenen TL / faturalanan m³ */
    val pricePerM3: Double? get() = if (billedM3 != null && payable != null && billedM3 > 0) payable / billedM3 else null
}

object Fmt {
    val tr: Locale = Locale("tr", "TR")
    val date: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    val dateTime: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    fun n(v: Double, digits: Int = 2): String = String.format(tr, "%,.${digits}f", v)
}

object Parsers {
    fun parseNumber(raw: String): Double? {
        var s = raw.trim().trimEnd('.', ',')
        if (s.isEmpty()) return null
        s = when {
            s.contains(',') && s.contains('.') -> s.replace(".", "").replace(',', '.')
            s.contains(',') -> s.replace(',', '.')
            Regex("""\d{1,3}(\.\d{3})+""").matches(s) -> s.replace(".", "")
            else -> s
        }
        return s.toDoubleOrNull()
    }

    fun parseDateTime(s: String): LocalDateTime? = try {
        val t = s.trim()
        if (t.contains(' ')) LocalDateTime.parse(t, Fmt.dateTime)
        else LocalDate.parse(t, Fmt.date).atStartOfDay()
    } catch (e: Exception) {
        null
    }

    fun parseDate(s: String): LocalDate? = try {
        LocalDate.parse(s.trim(), Fmt.date)
    } catch (e: Exception) {
        null
    }

    fun parseInvoice(text: String): InvoiceInfo? {
        val readDate = Regex("""Son\s+Okuma\s+Tarihi\s*:\s*(\d{2})\.(\d{2})\.(\d{4})""").find(text)?.let {
            LocalDate.of(it.groupValues[3].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toInt())
        } ?: return null
        val index = Regex("""Son\s+Endeks\s*:\s*([\d.,]+)""").find(text)?.groupValues?.get(1)
            ?.let { parseNumber(it) } ?: return null

        // Saat: fatura oluşturma saati (okuma günüyle aynı günse onu kullan)
        val created = Regex("""(\d{2})-(\d{2})-(\d{4})/(\d{2}):(\d{2}):(\d{2})""").find(text)?.let {
            val g = it.groupValues
            LocalDateTime.of(g[3].toInt(), g[2].toInt(), g[1].toInt(), g[4].toInt(), g[5].toInt(), g[6].toInt())
        }
        val readAt = if (created != null && created.toLocalDate() == readDate) created.withSecond(0).withNano(0)
        else readDate.atStartOfDay()

        val billed = Regex("""Faturaland\S*\s+Hacim\s*(?:\(m3\))?\s*:\s*([\d.,]+)""").find(text)
            ?.groupValues?.get(1)?.let { parseNumber(it) }
        val payable = Regex("""denecek\s+Tutar\s*([\d.,]+)""").find(text)?.groupValues?.get(1)?.let { parseNumber(it) }
            ?: Regex("""gereken\s+fatura\s+tutar\S*\s*([\d.,]+)""").find(text)?.groupValues?.get(1)?.let { parseNumber(it) }
        fun kademe(n: Int): Pair<Double, Double>? =
            Regex("""Kademe\s*$n\s*t\S+\s*([\d.,]+)\s*sm3\s*([\d.,]+)\s*TL""").find(text)?.let {
                val a = parseNumber(it.groupValues[1]); val b = parseNumber(it.groupValues[2])
                if (a != null && b != null) a to b else null
            }
        val k1 = kademe(1); val k2 = kademe(2)
        return InvoiceInfo(readAt, index, billed, payable, k1?.first, k1?.second, k2?.first, k2?.second)
    }

    /**
     * Sayaç OCR metninden "00090,24" biçimindeki okumayı bulur. Son (dönen) hane güvenilmez olduğundan
     * ondalığın ilk 2 hanesi alınır. [lastIndex] makul aralık filtresi için kullanılır.
     */
    fun parseMeter(text: String, lastIndex: Double): Double? {
        // OCR'ın sık karıştırdığı harfleri rakama çevir (yalnızca virgüllü sayaç kalıbı aranacağı için güvenli)
        fun fix(t: String) = t.replace(Regex("""\s+"""), "")
            .replace('O', '0').replace('o', '0').replace('D', '0').replace('Q', '0')
            .replace('l', '1').replace('I', '1').replace('|', '1').replace('i', '1')
            .replace('S', '5').replace('B', '8')
        val rx = Regex("""(\d{4,7})[,.:;](\d{1,3})""")
        val candidates = mutableListOf<Double>()
        fun scan(src: String) {
            for (m in rx.findAll(src)) {
                val dec = m.groupValues[2].take(2).padEnd(2, '0')
                val whole = m.groupValues[1]
                (whole + "." + dec).toDoubleOrNull()?.let { candidates += it }
                // Sayaç 5 haneli: birleşen metindeki fazladan öndeki rakamları ("m3" gibi) at
                if (whole.length > 5) (whole.takeLast(5) + "." + dec).toDoubleOrNull()?.let { candidates += it }
            }
        }
        for (line in text.lines()) scan(fix(line))
        // Tamsayı ve ondalık kısım ayrı satır/blok olarak okunmuşsa: tüm metni birleştirip ara
        scan(fix(text.replace('\n', ' ')))
        return candidates.firstOrNull { it >= lastIndex - 0.5 && it < lastIndex + 5000 }
    }
}

data class Estimate(
    val consumedM3: Double,
    val elapsedDays: Double,
    val periodDays: Double,
    val dailyAvg: Double?,
    val limitToDate: Double,
    val overLimitToDate: Double,
    val tlToDate: Double,
    val projectedM3: Double?,
    val projectedTl: Double?,
    val monthLimitUsedPct: Double,
    /** Kademe karşılaştırması (kademe bilgisi varsa): bugüne kadar ve dönem sonu için 1./2. kademe tutarı ve hangisinin uygulandığı. */
    val toDateT1: Double? = null,
    val toDateT2: Double? = null,
    val toDateOver: Boolean = false,
    val projT1: Double? = null,
    val projT2: Double? = null,
    val projOver: Boolean = false,
)

object Calc {
    fun estimate(
        readAt: LocalDateTime,
        lastIndex: Double,
        currentIndex: Double,
        now: LocalDateTime,
        periodEnd: LocalDate,
        monthLimit: Double,
        dailyLimit: Double,
        pricePerM3: Double,
        tier: Tier? = null,
    ): Estimate {
        fun cost(m3: Double) = tier?.cost(m3, monthLimit) ?: (m3 * pricePerM3)
        val consumed = max(0.0, currentIndex - lastIndex)
        val elapsed = max(0.0, Duration.between(readAt, now).toMinutes() / 1440.0)
        val periodDays = max(1.0, Duration.between(readAt, periodEnd.atStartOfDay()).toMinutes() / 1440.0)
        val avg = if (elapsed >= 0.25) consumed / elapsed else null
        val limitToDate = dailyLimit * elapsed
        return Estimate(
            consumedM3 = consumed,
            elapsedDays = elapsed,
            periodDays = periodDays,
            dailyAvg = avg,
            limitToDate = limitToDate,
            overLimitToDate = consumed - limitToDate,
            tlToDate = tier?.cost(consumed, limitToDate) ?: (consumed * pricePerM3), // bugüne kadar: günlük limit × geçen gün
            projectedM3 = avg?.let { it * periodDays },
            projectedTl = avg?.let { cost(it * periodDays) },
            monthLimitUsedPct = if (monthLimit > 0) consumed / monthLimit * 100 else 0.0,
            toDateT1 = tier?.at1(consumed),
            toDateT2 = tier?.at2(consumed),
            toDateOver = tier?.exceeds(consumed, limitToDate) ?: false,
            projT1 = if (avg != null) tier?.at1(avg * periodDays) else null,
            projT2 = if (avg != null) tier?.at2(avg * periodDays) else null,
            projOver = if (avg != null) tier?.exceeds(avg * periodDays, monthLimit) ?: false else false,
        )
    }
}

data class SimRow(
    val ay: String,
    val label: String,
    val cutDate: LocalDate,
    val actualM3: Int?,
    val actualTl: Int?,
    val baseM3: Double,
    val m3: Double,
    val tl: Double,
    val limit: Double,
    val over: Double,
)

object Sim {
    private val ayKisa = listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")

    /** Aralık 2026 için gerçek tüketim henüz yok; tablodaki 150 m³ hedefi kullanılır. */
    const val DEC_ASSUMED_M3 = 150.0

    /** [from] döneminden başlayarak 12 ay; geçen yılın aynı ay tüketimi × [factor] × [price]. */
    fun simulate(from: MonthRow, price: Double, factor: Double, tier: Tier? = null): List<SimRow> {
        val start = Defaults.all.indexOf(from).coerceAtLeast(0)
        return (0 until 12).mapNotNull { k ->
            val row = Defaults.all.getOrNull(start + k) ?: return@mapNotNull null
            val actual = Defaults.table.first { it.ay == row.ay }
            val base = actual.m3?.toDouble() ?: DEC_ASSUMED_M3
            val m3 = base * factor
            SimRow(
                ay = row.ay,
                label = "${ayKisa[row.start.monthValue - 1]} ${row.start.year}",
                cutDate = row.start,
                actualM3 = actual.m3,
                actualTl = actual.tl,
                baseM3 = base,
                m3 = m3,
                tl = tier?.cost(m3, row.monthLimit) ?: (m3 * price),
                limit = row.monthLimit,
                over = m3 - row.monthLimit,
            )
        }
    }
}

/** Gün doğumu / batımı (NOAA tabanlı yaklaşık hesap, ±birkaç dakika). */
object Sun {
    /** Antalya (fatura adresi) — konum izni verilmezse kullanılır. */
    const val DEF_LAT = 36.90
    const val DEF_LON = 30.70

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun mod(a: Double, m: Double) = ((a % m) + m) % m

    /** Yerel saat cinsinden (0-24) doğum ve batım; kutup gecesi/gündüzünde null. */
    fun riseSet(date: LocalDate, lat: Double, lon: Double, zone: ZoneId): Pair<Double, Double>? {
        val n = date.dayOfYear
        val lngHour = lon / 15.0
        val offset = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0

        fun calc(rising: Boolean): Double? {
            val t = n + ((if (rising) 6.0 else 18.0) - lngHour) / 24.0
            val m = 0.9856 * t - 3.289
            val l = mod(m + 1.916 * Math.sin(rad(m)) + 0.020 * Math.sin(rad(2 * m)) + 282.634, 360.0)
            var ra = mod(deg(Math.atan(0.91764 * Math.tan(rad(l)))), 360.0)
            ra += (Math.floor(l / 90.0) * 90.0) - (Math.floor(ra / 90.0) * 90.0)
            ra /= 15.0
            val sinDec = 0.39782 * Math.sin(rad(l))
            val cosDec = Math.cos(Math.asin(sinDec))
            val cosH = (Math.cos(rad(90.833)) - sinDec * Math.sin(rad(lat))) / (cosDec * Math.cos(rad(lat)))
            if (cosH > 1 || cosH < -1) return null
            val h = (if (rising) 360.0 - deg(Math.acos(cosH)) else deg(Math.acos(cosH))) / 15.0
            val tt = h + ra - 0.06571 * t - 6.622
            val ut = mod(tt - lngHour, 24.0)
            return mod(ut + offset, 24.0)
        }

        val r = calc(true) ?: return null
        val st = calc(false) ?: return null
        return r to st
    }

    /** Gün doğumundan önce veya gün batımından sonra ise true (gece modu). */
    fun isNight(now: ZonedDateTime, lat: Double, lon: Double): Boolean {
        val (rise, set) = riseSet(now.toLocalDate(), lat, lon, now.zone) ?: return false
        val h = now.hour + now.minute / 60.0
        return h < rise || h >= set
    }
}

/** "Bu yıl" (By) gerçekleşen değerleri: ay adı -> (m³, TL). Kalıcı saklama için metne çevrilir. */
object ByStore {
    fun parse(s: String): Map<String, Pair<Double, Double>> =
        s.split(";").mapNotNull { e ->
            val (k, v) = e.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
            val (m, t) = v.split("|").takeIf { it.size == 2 } ?: return@mapNotNull null
            k to ((m.toDoubleOrNull() ?: return@mapNotNull null) to (t.toDoubleOrNull() ?: return@mapNotNull null))
        }.toMap()

    fun encode(m: Map<String, Pair<Double, Double>>): String =
        m.entries.joinToString(";") { "${it.key}=${it.value.first}|${it.value.second}" }

    /** Fatura, döngü içindeki bir dönemi kapatıyorsa o ayın By değerini kaydeder. */
    fun withInvoice(cur: String, info: InvoiceInfo): String {
        val m3 = info.billedM3 ?: return cur
        val tl = info.payable ?: return cur
        val ended = Defaults.endedRow(info.readAt.toLocalDate()) ?: return cur
        if (ended.start.isBefore(Defaults.cycleStart.start)) return cur
        return encode(parse(cur) + (ended.ay to (m3 to tl)))
    }
}

/** Sayaç kaydı: [baseline] = son faturadaki okuma (silinemez başlangıç noktası). */
data class Reading(val at: LocalDateTime, val m3: Double, val baseline: Boolean = false)

data class Interval(val from: Reading, val to: Reading) {
    val dm3: Double get() = to.m3 - from.m3
    val days: Double get() = Duration.between(from.at, to.at).toMinutes() / 1440.0
    val perDay: Double? get() = if (days >= 0.04) dm3 / days else null
}

object ReadingLog {
    fun parse(s: String): List<Reading> = s.split(";").mapNotNull { e ->
        val p = e.split("|")
        if (p.size != 2) return@mapNotNull null
        try { Reading(LocalDateTime.parse(p[0]), p[1].toDouble()) } catch (ex: Exception) { null }
    }.sortedBy { it.at }

    fun encode(l: List<Reading>): String = l.filter { !it.baseline }.joinToString(";") { "${it.at}|${it.m3}" }

    fun add(l: List<Reading>, r: Reading): List<Reading> =
        (l.filterNot { it.at == r.at && it.m3 == r.m3 } + r).sortedBy { it.at }

    fun remove(l: List<Reading>, r: Reading): List<Reading> = l.filterNot { it.at == r.at && it.m3 == r.m3 }

    /** Fatura başlangıç noktası + kayıtlar, zaman sırasıyla. */
    fun combined(log: List<Reading>, base: Reading?): List<Reading> =
        (log + listOfNotNull(base)).sortedBy { it.at }
}
