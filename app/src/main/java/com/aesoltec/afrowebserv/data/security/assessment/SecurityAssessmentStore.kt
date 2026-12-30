package com.aesoltec.afrowebserv.data.security.assessment

import android.content.Context
import org.json.JSONObject

class SecurityAssessmentStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadScope(): String = prefs.getString(KEY_SCOPE, "").orEmpty()
    fun loadAuditor(): String = prefs.getString(KEY_AUDITOR, "").orEmpty()

    fun saveMetadata(scope: String, auditor: String) {
        prefs.edit()
            .putString(KEY_SCOPE, scope.trim())
            .putString(KEY_AUDITOR, auditor.trim())
            .apply()
    }

    fun loadChecklist(): List<ComplianceCheckItem> {
        val raw = prefs.getString(KEY_CHECKLIST_JSON, null)
        val defaults = ComplianceChecklistEngine.defaultChecklist()
        if (raw.isNullOrBlank()) return defaults
        return runCatching {
            val root = JSONObject(raw)
            defaults.map { item ->
                val obj = root.optJSONObject(item.id)
                if (obj != null) {
                    val statusName = obj.optString("status", CheckStatus.PENDING.name)
                    val status = CheckStatus.entries.firstOrNull { it.name == statusName } ?: CheckStatus.PENDING
                    item.copy(status = status, note = obj.optString("note", ""))
                } else item
            }
        }.getOrDefault(defaults)
    }

    fun saveChecklist(items: List<ComplianceCheckItem>) {
        val root = JSONObject()
        items.forEach { item ->
            root.put(
                item.id,
                JSONObject().apply {
                    put("status", item.status.name)
                    put("note", item.note)
                }
            )
        }
        prefs.edit().putString(KEY_CHECKLIST_JSON, root.toString()).apply()
    }

    fun resetChecklist(): List<ComplianceCheckItem> {
        prefs.edit().remove(KEY_CHECKLIST_JSON).apply()
        return ComplianceChecklistEngine.defaultChecklist()
    }

    companion object {
        private const val PREFS_NAME = "afrowebserv_security_assessment_prefs"
        private const val KEY_SCOPE = "scope_label"
        private const val KEY_AUDITOR = "auditor_name"
        private const val KEY_CHECKLIST_JSON = "checklist_json"
    }
}
