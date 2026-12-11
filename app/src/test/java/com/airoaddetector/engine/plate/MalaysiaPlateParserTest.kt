package com.airoaddetector.engine.plate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for Malaysian JPJ license plate parsing, state prefix mapping,
 * stacked 2-line motorcycle plates, and OCR character normalization.
 */
class MalaysiaPlateParserTest {

    @Test
    fun parseCandidate_standardPeninsularPlates_identifyRegionCorrectly() {
        val kl = MalaysiaPlateParser.parseCandidate("VAA 1234")
        assertNotNull(kl)
        assertEquals("VAA 1234", kl!!.plateNumber)
        assertEquals("Kuala Lumpur", kl.region)

        val klSuffix = MalaysiaPlateParser.parseCandidate("WA 8899 B")
        assertNotNull(klSuffix)
        assertEquals("WA 8899 B", klSuffix!!.plateNumber)
        assertEquals("Kuala Lumpur", klSuffix.region)

        val selangor = MalaysiaPlateParser.parseCandidate("BQA5678")
        assertNotNull(selangor)
        assertEquals("BQA 5678", selangor!!.plateNumber)
        assertEquals("Selangor", selangor.region)

        val johor = MalaysiaPlateParser.parseCandidate("JDT 7")
        assertNotNull(johor)
        assertEquals("JDT 7", johor!!.plateNumber)
        assertEquals("Johor", johor.region)

        val penang = MalaysiaPlateParser.parseCandidate("PNG 9999")
        assertNotNull(penang)
        assertEquals("PNG 9999", penang!!.plateNumber)
        assertEquals("Penang", penang.region)
    }

    @Test
    fun parseCandidate_eastMalaysiaAndSpecialSeries_supported() {
        val sabah = MalaysiaPlateParser.parseCandidate("SAA 1234 A")
        assertEquals("SAA 1234 A", sabah?.plateNumber)
        assertEquals("Sabah", sabah?.region)

        val sarawak = MalaysiaPlateParser.parseCandidate("QAA 5678 B")
        assertEquals("QAA 5678 B", sarawak?.plateNumber)
        assertEquals("Sarawak", sarawak?.region)

        val langkawi = MalaysiaPlateParser.parseCandidate("KV 1234 A")
        assertEquals("KV 1234 A", langkawi?.plateNumber)
        assertEquals("Langkawi", langkawi?.region)

        val putrajaya = MalaysiaPlateParser.parseCandidate("PUTRAJAYA 2026")
        assertEquals("PUTRAJAYA 2026", putrajaya?.plateNumber)
        assertEquals("Putrajaya", putrajaya?.region)

        val taxi = MalaysiaPlateParser.parseCandidate("HWA 4321")
        assertEquals("HWA 4321", taxi?.plateNumber)
        assertEquals("Taxi", taxi?.region)
    }

    @Test
    fun extractFromOcrText_stackedTwoLinePlateAndOcrFix_succeeds() {
        val raw = "PROTON\nWXY\n123O\nMALAYSIA"
        val res = MalaysiaPlateParser.extractFromOcrText(raw)
        assertNotNull(res)
        assertEquals("WXY 1230", res!!.plateNumber)
        assertEquals("Kuala Lumpur", res.region)
    }

    @Test
    fun parseCandidate_invalidRoadSignText_returnsNull() {
        assertNull(MalaysiaPlateParser.parseCandidate("BERHENTI"))
        assertNull(MalaysiaPlateParser.parseCandidate("AWAS 60KM"))
        assertNull(MalaysiaPlateParser.parseCandidate("123456"))
    }
}
