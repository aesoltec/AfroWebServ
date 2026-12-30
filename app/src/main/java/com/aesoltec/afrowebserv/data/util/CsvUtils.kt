package com.aesoltec.afrowebserv.data.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared RFC 4180 CSV helper neutralizing spreadsheet formula injection
 * (OWASP CWE-1236: leading '=', '+', '-', '@', tab, or carriage return).
 */
object CsvUtils {

    private val FORMULA_PREFIX_CHARS = setOf('=', '+', '-', '@', '\t', '\r')

    fun escape(value: String?): String {
        val raw = value.orEmpty()
        val safe = if (raw.isNotEmpty() && raw[0] in FORMULA_PREFIX_CHARS) {
            "'$raw"
        } else {
            raw
        }
        val needsQuotes = safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r')
        return if (needsQuotes) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    fun quote(value: String?): String {
        val raw = value.orEmpty()
        val safe = if (raw.isNotEmpty() && raw[0] in FORMULA_PREFIX_CHARS) {
            "'$raw"
        } else {
            raw
        }
        return "\"${safe.replace("\"", "\"\"")}\""
    }

    fun datedFilename(siteName: String?, reportType: String, ext: String = "csv"): String {
        val cleanSite = siteName.orEmpty()
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "site" }
        val cleanType = reportType.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "rapport" }
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        return "${cleanSite}_${dateStr}_${cleanType}.${ext.trimStart('.')}"
    }
}
