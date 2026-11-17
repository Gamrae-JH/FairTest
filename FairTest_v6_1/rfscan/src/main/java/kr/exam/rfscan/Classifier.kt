package kr.exam.rfscan

/** 방송되는 신호의 범주를 추정합니다. 제품 모델이나 사용 목적은 확정하지 않습니다. */
object Classifier {
    // Bluetooth SIG Assigned Numbers에서 확인한 대표적인 Company Identifier만 내장.
    // 등록 목록 전체가 아니므로 미등록은 "회사명 미탑재"로 표시합니다.
    private val COMPANY = mapOf(
        0x004C to "Apple", 0x0075 to "Samsung Electronics", 0x00E0 to "Google",
        0x0006 to "Microsoft", 0x0157 to "Huami/Amazfit", 0x038F to "Xiaomi",
        0x027D to "Huawei", 0x0087 to "Garmin", 0x00D2 to "Bose", 0x012D to "Sony",
        0x01AB to "Meta Platforms, Inc.", 0x058E to "Meta Platforms Technologies, LLC",
        0x060C to "Vuzix Corporation", 0x02F2 to "GoPro, Inc.",
        0x08AA to "SZ DJI Technology", 0x03F7 to "Owl Labs",
        0x02B2 to "Oura Health", 0x0059 to "Nordic Semiconductor",
        0x02E5 to "Espressif Systems", 0x0131 to "Cypress Semiconductor",
        0x000D to "Texas Instruments", 0x02FF to "Silicon Laboratories",
    )

    fun companyName(id: Int): String = COMPANY[id] ?: "회사명 미탑재"

    /** 이전 SDK 메서드를 사용하는 코드와의 호환성 유지. */
    fun classifyBle(name: String, mfr: Map<Int, ByteArray>): Pair<String, Int> {
        val appleType = mfr[0x004C]?.firstOrNull()?.toInt()?.and(0xFF)
        val profile = BleInsights.identify(name, mfr.keys, emptyList(), emptyList(), null, appleType)
        return profile.kind to profile.legacyRisk
    }

    private fun rx(pattern: String): Regex = Regex(pattern, RegexOption.IGNORE_CASE)

    // ---------------- Wi-Fi ----------------

    private val CAMERA_SSID = rx("cam|ipc|hdwifi|wificam|lookcam|v380|yoosee|camhi|mini[_-]?dv|spy|^yi[-_]|^xm[-_]")
    private val HOTSPOT_SSID = rx("iphone|ipad|galaxy|android|androidap|sm-|pixel|redmi|xiaomi|poco|oneplus|huawei|핫스팟|hotspot|의 |'s ")

    fun classifyWifi(ssid: String, bssid: String, capabilities: String): Pair<String, Int> = when {
        CAMERA_SSID.containsMatchIn(ssid) -> "무선 카메라 추정" to 3
        ssid.startsWith("DIRECT-") -> "Wi-Fi Direct(카메라·기기 직접 연결)" to 3
        HOTSPOT_SSID.containsMatchIn(ssid) -> "휴대폰 핫스팟 추정" to 3
        ssid.isBlank() -> "숨김 네트워크(핫스팟 가능)" to 2
        isLocallyAdministered(bssid) -> "임의 MAC 네트워크(핫스팟 가능)" to 2
        else -> "일반 공유기·AP" to 1
    }

    /** MAC 첫 바이트의 두 번째 비트 = 로컬 관리 주소. 폰 핫스팟·Wi-Fi Direct 는 대부분 임의 MAC 을 씀 */
    fun isLocallyAdministered(mac: String): Boolean =
        mac.take(2).toIntOrNull(16)?.let { it and 0x02 != 0 } ?: false

    fun wifiBand(freqMHz: Int): String = when (freqMHz) {
        in 2400..2500 -> "2.4GHz"
        in 4900..5900 -> "5GHz"
        in 5925..7125 -> "6GHz"
        else -> "${freqMHz}MHz"
    }
}
