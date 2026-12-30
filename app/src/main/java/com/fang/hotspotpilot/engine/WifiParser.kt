package com.fang.hotspotpilot.engine

data class WifiStatus(
    val wifiEnabled: Boolean,
    val connectedSsid: String?,
    val rssi: Int?
)

data class ScanEntry(
    val ssid: String,
    val bssid: String,
    val freqMhz: Int,
    val rssi: Int,
    val ageSec: Double
)

object WifiParser {
    private val connectedRe = Regex("(?i)wifi is connected to \"(.+?)\"")
    private val ssidFieldRe = Regex("(?i)SSID:\\s*\"([^\"]*)\"")
    private val rssiRe = Regex("(?i)RSSI:\\s*(-?\\d+)")
    private val disabledRe = Regex("(?i)(wifi|wi-fi) is disabled")
    private val enabledRe = Regex("(?i)(wifi|wi-fi) is enabled|(wifi|wi-fi) is connected|wifi scanning is enabled")

    private val scanRowRe = Regex(
        "^\\s*([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})\\s+(\\d+)\\s+(-?\\d+)\\s+([\\d.]+)\\s+(.*)$"
    )
    private val scanRowNoAgeRe = Regex(
        "^\\s*([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})\\s+(\\d+)\\s+(-?\\d+)\\s+(.*)$"
    )

    fun parseWifiStatus(output: String): WifiStatus {
        val text = output.trim()
        if (text.isEmpty() || text.startsWith("ERROR")) {
            return WifiStatus(false, null, null)
        }
        val disabled = disabledRe.containsMatchIn(text)
        val enabled = !disabled && enabledRe.containsMatchIn(text)
        var ssid: String? = connectedRe.find(text)?.groupValues?.get(1)
        if (ssid.isNullOrBlank()) {
            ssid = ssidFieldRe.findAll(text)
                .map { it.groupValues[1].trim() }
                .firstOrNull { it.isNotEmpty() && !it.equals("<unknown ssid>", true) }
        }
        if (ssid != null && (ssid.equals("<unknown ssid>", true) || ssid.isBlank())) ssid = null
        val rssi = rssiRe.find(text)?.groupValues?.get(1)?.toIntOrNull()
        return WifiStatus(enabled, ssid, rssi)
    }

    fun parseScanResults(output: String): List<ScanEntry> {
        val bySsid = LinkedHashMap<String, ScanEntry>()
        for (line in output.lineSequence()) {
            val m = scanRowRe.find(line)
            val entry: ScanEntry? = if (m != null) {
                val ssid = m.groupValues[5].trim()
                ScanEntry(
                    ssid = ssid,
                    bssid = m.groupValues[1],
                    freqMhz = m.groupValues[2].toIntOrNull() ?: 0,
                    rssi = m.groupValues[3].toIntOrNull() ?: -100,
                    ageSec = m.groupValues[4].toDoubleOrNull() ?: 0.0
                )
            } else {
                val m2 = scanRowNoAgeRe.find(line)
                if (m2 != null) {
                    ScanEntry(
                        ssid = m2.groupValues[4].trim(),
                        bssid = m2.groupValues[1],
                        freqMhz = m2.groupValues[2].toIntOrNull() ?: 0,
                        rssi = m2.groupValues[3].toIntOrNull() ?: -100,
                        ageSec = 0.0
                    )
                } else null
            }
            if (entry == null) continue
            if (entry.ssid.isEmpty() || entry.ssid.equals("<unknown ssid>", true) || entry.ssid == "[hidden]") continue
            val existing = bySsid[entry.ssid]
            if (existing == null || entry.rssi > existing.rssi) bySsid[entry.ssid] = entry
        }
        return bySsid.values.sortedByDescending { it.rssi }
    }
}
