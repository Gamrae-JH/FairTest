package kr.exam.rfscan

/**
 * 부정행위의 확률이나 증거가 아닌, 광고 신호의 '기술적 검토 우선순위'.
 * NONE: 정보 부족, SUSPECT: 약한 단서 1종, CAUTION: 서로 다른 단서 2종 이상,
 * WARNING: 사용자가 실제 기기를 시험하여 등록한 제품 광고 패턴과 일치.
 */
enum class ReviewLevel(val label: String) {
    NONE("미분류"),
    SUSPECT("의심"),
    CAUTION("주의"),
    WARNING("경고"),
}

data class ReviewResult(val level: ReviewLevel, val reasons: List<String>)

/** 식별정보를 서버에 보내지 않고 단말에서 수행하는 약한 휴리스틱 분석. */
object ReviewRules {
    // Bluetooth SIG에 등록된 회사 식별자. 관심 회사라는 사실만으로 제품 종류를 확정하지 않음.
    private val interestCompanyIds = setOf(0x01AB, 0x058E, 0x060C, 0x02F2, 0x08AA, 0x03F7)

    // 일반 단어(cam, esp, meta 등)는 오탐이 많아서 제외.
    private val productNamePatterns = listOf(
        Regex("smart[ _-]?glass(es)?|ar[ _-]?glasses|ray[ _-]?ban|spectacles|vuzix|xreal|rokid", RegexOption.IGNORE_CASE),
        Regex("go[ _-]?pro|insta[ _-]?360|action[ _-]?cam|spy[ _-]?cam|camera|webcam|esp32[ _-]?cam|wifi[ _-]?cam", RegexOption.IGNORE_CASE),
    )

    /**
     * Bluetooth SIG Assigned Numbers에 특정 회사로 등록된 광고 서비스 UUID.
     * "등록 회사와 관련된 신호"의 단서일 뿐 특정 제품이나 사용자를 식별하지 않음.
     * 같은 회사의 여러 UUID가 보여도 근거 1종으로만 셉니다.
     */
    private val interestServiceUuids = mapOf(
        "0000fea5-0000-1000-8000-00805f9b34fb" to "GoPro 등록 광고 서비스",
        "0000fea6-0000-1000-8000-00805f9b34fb" to "GoPro 등록 광고 서비스",
        "0000feb7-0000-1000-8000-00805f9b34fb" to "Meta Platforms 등록 광고 서비스",
        "0000feb8-0000-1000-8000-00805f9b34fb" to "Meta Platforms 등록 광고 서비스",
    )

    /**
     * 제품 광고를 직접 측정·검증한 뒤에만 등록하세요. 초기 목록은 비어 있습니다.
     * 예: VerifiedSignature("검증한 모델명", 0x060C, listOf(0x12, 0x34), "검증한 서비스 UUID")
     * 제조사 ID만 일치하는 규칙을 '경고'로 등록하지 마세요.
     */
    private data class VerifiedSignature(
        val label: String,
        val companyId: Int,
        val manufacturerPrefix: List<Int>,
        val requiredServiceUuid: String? = null,
    )
    private val verifiedSignatures: List<VerifiedSignature> = emptyList()

    /** 원본 제조사 바이트를 저장하지 않고 그 순간에만 확인합니다. */
    fun matchVerifiedSignature(
        manufacturerData: Map<Int, ByteArray>,
        serviceUuids: Set<String>,
    ): String? = verifiedSignatures.firstOrNull { rule ->
        val bytes = manufacturerData[rule.companyId] ?: return@firstOrNull false
        rule.manufacturerPrefix.isNotEmpty() &&
            bytes.size >= rule.manufacturerPrefix.size &&
            rule.manufacturerPrefix.indices.all { (bytes[it].toInt() and 0xFF) == rule.manufacturerPrefix[it] } &&
            (rule.requiredServiceUuid == null || rule.requiredServiceUuid.lowercase() in serviceUuids.map { it.lowercase() })
    }?.label

    fun assessBle(
        name: String,
        companyIds: Collection<Int>,
        serviceUuids: Collection<String>,
        serviceDataUuids: Collection<String> = emptyList(),
        verifiedMatch: String? = null,
        appearance: Int? = null,
    ): ReviewResult {
        val reasons = mutableListOf<String>()
        if (companyIds.any { it in interestCompanyIds }) {
            reasons += "관심 회사 ID 일치 (제품 종류는 불명)"
        }
        if (productNamePatterns.any { it.containsMatchIn(name) }) {
            reasons += "기기 광고 이름에 스마트안경·카메라 관련 패턴 (기기 이름은 자체 설정 가능)"
        }
        if (BleAppearance.isEyewear(appearance)) {
            reasons += "Appearance가 안경형 기기 범주로 선언됨 (카메라 탑재 여부 불명)"
        }
        val advertised = (serviceUuids + serviceDataUuids).map { it.lowercase() }.toSet()
        val matchedServiceCompanies = advertised.mapNotNull { interestServiceUuids[it] }.toSet()
        if (matchedServiceCompanies.isNotEmpty()) {
            reasons += "SIG 등록 회사 광고 서비스 UUID 단서 (${matchedServiceCompanies.joinToString()}; 제품 미확정)"
        }
        if (verifiedMatch != null) {
            return ReviewResult(ReviewLevel.WARNING, listOf("검증된 제품 광고 패턴 일치: $verifiedMatch") + reasons)
        }
        return ReviewResult(when {
            reasons.size >= 2 -> ReviewLevel.CAUTION
            reasons.size == 1 -> ReviewLevel.SUSPECT
            else -> ReviewLevel.NONE
        }, reasons.ifEmpty { listOf("제품 식별 단서 부족") })
    }

    /**
     * 표준적인 GATT 서비스는 너무 흔하므로 의심 점수에 포함하지 않습니다.
     * 128비트 UUID 역시 고유하다는 이유만으로 주의 대상으로 분류하지 않습니다.
     */
    fun describeServiceUuid(uuid: String): String {
        val lower = uuid.lowercase()
        if (!lower.matches(Regex("0000[0-9a-f]{4}-0000-1000-8000-00805f9b34fb"))) {
            return "전용/기타 서비스 (종류 미확인)"
        }
        val code = lower.substring(4, 8)
        interestServiceUuids[lower]?.let { return "$it (제품 확인 불가)" }
        return when (code) {
            "1800" -> "Generic Access (범용)"
            "1801" -> "Generic Attribute (범용)"
            "1805" -> "Current Time (시간)"
            "180a" -> "Device Information (기기 정보)"
            "180d" -> "Heart Rate (심박)"
            "180f" -> "Battery Service (배터리)"
            "1812" -> "Human Interface Device (입력 장치)"
            "1813" -> "Scan Parameters (검색 설정)"
            "1814" -> "Running Speed & Cadence (운동 센서)"
            "1816" -> "Cycling Speed & Cadence (자전거 센서)"
            "1818" -> "Cycling Power (자전거 파워)"
            "181a" -> "Environmental Sensing (환경 센서)"
            "1826" -> "Fitness Machine (운동 기기)"
            "1827" -> "Mesh Provisioning (메시 네트워크)"
            "1828" -> "Mesh Proxy (메시 네트워크)"
            "1843" -> "Audio Input Control (오디오 입력 제어)"
            "1844" -> "Volume Control (볼륨 제어)"
            "1848" -> "Media Control (미디어 제어)"
            "1849" -> "Generic Media Control (미디어 제어)"
            "184d" -> "Microphone Control (마이크 제어)"
            "184e" -> "Audio Stream Control (오디오 스트림)"
            "1850" -> "Published Audio Capabilities (오디오 기능)"
            "1851" -> "Basic Audio Announcement (오디오 방송)"
            "1852" -> "Broadcast Audio Announcement (오디오 방송)"
            "1854" -> "Hearing Access (보청기 관련)"
            "1855" -> "Telephony and Media Audio (통화·미디어)"
            else -> "표준/기타 16비트 서비스 (종류 별도 확인)"
        }
    }

    /** Wi-Fi는 AP 이름/주소 특성 추정만 가능하므로 검증 규칙 없이 경고 등급을 주지 않습니다. */
    fun assessWifi(kind: String, legacyRisk: Int): ReviewResult =
        if (legacyRisk >= 2) ReviewResult(
            ReviewLevel.SUSPECT,
            listOf("Wi-Fi 이름·주소 특성 기반 추정: $kind (단독으로 제품 종류 확정 불가)"),
        ) else ReviewResult(ReviewLevel.NONE, listOf("일반 AP 또는 식별 단서 부족"))
}
