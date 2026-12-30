package com.aesoltec.afrowebserv.data.network

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagnosticCsvExporter {

    /**
     * Generates a single formatted multi-section CSV report combining:
     * 1. Device & network environment metadata
     * 2. Ping Heatmap summary (latency, jitter, packet loss per node)
     * 3. Latest TCP Subnet Port Scan results
     * 4. Network Speed Test & Jitter history logs
     * 5. Antenna Alignment diagnostic logs
     */
    fun buildUnifiedReportCsv(
        context: Context,
        heatmapNodes: List<HeatmapNodeState>,
        deviceIpInfo: DeviceIpInfo?
    ): String {
        val sb = StringBuilder()
        fun esc(s: String) = com.aesoltec.afrowebserv.data.util.CsvUtils.quote(s)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        val lastScan = PortScanSnapshotStore.loadLastSnapshot(context)
        val speedLogs = SpeedTestLogStore.loadRecords(context)
        val antennaLogs = AlignmentLogStore.load(context)

        sb.append("# =============================================================\n")
        sb.append("# RAPPORT DIAGNOSTIC RESEAU COMPLET - AfroWebServ,$now\n")
        if (deviceIpInfo != null) {
            sb.append("# Appareil_IP,${esc(deviceIpInfo.ip)},Connexion,${esc("${deviceIpInfo.connectionType} (${deviceIpInfo.interfaceName})")},Passerelle,${esc(deviceIpInfo.gatewayIp ?: "")}\n")
        }
        sb.append("# Heatmap_Noeuds,${heatmapNodes.size},Tests_Debit,${speedLogs.size},Hotes_PortScan,${lastScan?.third?.size ?: 0},Logs_Antenne,${antennaLogs.size}\n")
        sb.append("# =============================================================\n\n")

        // SECTION 1: PING HEATMAP SUMMARY
        sb.append("# SECTION 1 : HEATMAP LATENCE PING\n")
        sb.append(PingHeatmapEngine.exportSummaryCsv(heatmapNodes, deviceIpInfo))
        sb.append('\n')

        // SECTION 2: PORT SCAN RESULTS
        sb.append("# SECTION 2 : DERNIER SCAN PORTS TCP & SERVICES\n")
        if (lastScan != null && lastScan.third.isNotEmpty()) {
            val scanTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(lastScan.second))
            sb.append("# Horodatage_Scan,$scanTime\n")
            sb.append(SubnetPortScannerEngine.exportCsv(lastScan.third, lastScan.first))
        } else {
            sb.append("IP,Nom_Hote,MAC,Port,Service,Categorie,Latence_ms,Banniere\n")
            sb.append("# Aucun scan de ports enregistre\n")
        }
        sb.append('\n')

        // SECTION 3: SPEED TEST & JITTER LOGS
        sb.append("# SECTION 3 : HISTORIQUE TESTS DE DEBIT & JITTER\n")
        if (speedLogs.isNotEmpty()) {
            sb.append(SpeedTestLogStore.exportCsv(speedLogs))
        } else {
            sb.append("ID,Horodatage,Cible,Hote_Ping,Connexion,IP_Appareil,Ping_Moy_ms,Ping_Min_ms,Ping_Max_ms,Jitter_ms,Pertes_pct,Download_Mbps,Upload_Mbps,Pic_Download_Mbps,Pic_Upload_Mbps,Donnees_Mo,Duree_ms,Note\n")
            sb.append("# Aucun test de debit enregistre\n")
        }
        sb.append('\n')

        // SECTION 4: ANTENNA ALIGNMENT LOGS
        if (antennaLogs.isNotEmpty()) {
            sb.append("# SECTION 4 : JOURNAL ALIGNEMENT ANTENNES\n")
            sb.append(AlignmentLogStore.exportCsv(antennaLogs))
        }

        return sb.toString()
    }
}
