package com.aldanmaz.gaztakip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Test

class LogicTest {
    private val invoice = """
        Fatura Oluşturma
        Tarih/Saati: 03-12-2026/13:47:36
        Sayaçtan Okunan Hacim(m3) :57
        Faturalandırılan Hacim :57
        İlk Okuma Tarihi : 04.11.2026 , Son Okuma Tarihi : 03.12.2026
        İlk Endeks :2 ,Son Endeks :59
        Yuvarlama 0,95 TL
        Ödenecek Tutar 1.770,00 TL
    """.trimIndent()

    @Test fun invoiceParsed() {
        val i = Parsers.parseInvoice(invoice)!!
        assertEquals(LocalDateTime.of(2026, 12, 3, 13, 47), i.readAt)
        assertEquals(59.0, i.lastIndex, 0.0)
        assertEquals(57.0, i.billedM3!!, 0.0)
        assertEquals(1770.0, i.payable!!, 0.0)
        assertEquals(31.05, i.pricePerM3!!, 0.01)
    }

    @Test fun meterParsed() {
        assertEquals(90.24, Parsers.parseMeter("ELSEL\n0 0 0 9 0 , 2 4 7\nm3", 59.0)!!, 0.001)
        assertEquals(90.24, Parsers.parseMeter("07187211\n00090,24", 59.0)!!, 0.001)
        assertNotNull(Parsers.parseNumber("1.770,00"))
    }

    @Test fun estimate() {
        val e = Calc.estimate(
            LocalDateTime.of(2026, 12, 3, 13, 47), 59.0, 90.24,
            LocalDateTime.of(2026, 12, 9, 13, 57),
            LocalDate.of(2027, 1, 3), 157.94, 5.09, 31.05,
        )
        assertEquals(31.24, e.consumedM3, 0.001)
        assertEquals(970.0, e.tlToDate, 1.0)
        assertEquals(6.0, e.elapsedDays, 0.02)
    }

    @Test fun rowLookup() {
        assertEquals("Aralık", Defaults.rowFor(LocalDate.of(2026, 12, 3))!!.ay)
        assertEquals("Kasım", Defaults.rowFor(LocalDate.of(2026, 11, 4))!!.ay)
    }
}
