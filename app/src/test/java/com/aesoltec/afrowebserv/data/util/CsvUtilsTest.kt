package com.aesoltec.afrowebserv.data.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvUtilsTest {

    @Test
    fun escape_neutralizesFormulaInjectionPrefixes() {
        assertEquals("'=SUM(A1:A2)", CsvUtils.escape("=SUM(A1:A2)"))
        assertEquals("'+1234", CsvUtils.escape("+1234"))
        assertEquals("'-cmd", CsvUtils.escape("-cmd"))
        assertEquals("'@evil", CsvUtils.escape("@evil"))
        assertEquals("'\ttab", CsvUtils.escape("\ttab"))
        assertEquals("\"'\rcr\"", CsvUtils.escape("\rcr"))
    }

    @Test
    fun escape_handlesRfc4180Quoting() {
        assertEquals("plain", CsvUtils.escape("plain"))
        assertEquals("\"hello, world\"", CsvUtils.escape("hello, world"))
        assertEquals("\"a \"\"quoted\"\" b\"", CsvUtils.escape("a \"quoted\" b"))
        assertEquals("\"line1\nline2\"", CsvUtils.escape("line1\nline2"))
    }

    @Test
    fun quote_alwaysQuotesAndNeutralizesFormulas() {
        assertEquals("\"plain\"", CsvUtils.quote("plain"))
        assertEquals("\"'=1+1\"", CsvUtils.quote("=1+1"))
        assertEquals("\"\"", CsvUtils.quote(null))
    }

    @Test
    fun datedFilename_normalizesSiteAndReportType() {
        val name = CsvUtils.datedFilename("Hôtel Central (Site #1)", "Audit SNMP", "csv")
        assertTrue(name.matches(Regex("""^h_tel_central_site_1_\d{4}-\d{2}-\d{2}_audit_snmp\.csv$""")))
    }
}
