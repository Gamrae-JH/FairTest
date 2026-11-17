package kr.exam.rfscan

/**
 * BLE 광고(수동 수신)에서 얻은 분류 단서. 실제 제품 모델이나 카메라 작동 여부를 확정하지 않습니다.
 * 이름과 서비스 UUID는 광고 패킷에 실려 있을 때에만 이용합니다.
 */
data class BleIdentification(
    val kind: String,
    val status: String,
    val reasons: List<String>,
    val legacyRisk: Int = 1,
)

/** 광고 데이터는 [길이][종류][내용] 구조. 0x19 = Appearance (Little Endian, 2 bytes). */
object BleAdvertising {
    fun appearanceFrom(bytes: ByteArray?): Int? {
        if (bytes == null) return null
        var pos = 0
        while (pos < bytes.size) {
            val length = bytes[pos].toInt() and 0xFF
            if (length == 0) break
            val end = pos + length + 1
            if (end > bytes.size) break // 잘못된/잘린 광고: 범위 밖 읽지 않음
            if ((bytes[pos + 1].toInt() and 0xFF) == 0x19 && length >= 3) {
                val low = bytes[pos + 2].toInt() and 0xFF
                val high = bytes[pos + 3].toInt() and 0xFF
                return low or (high shl 8)
            }
            pos = end
        }
        return null
    }
}

/** Bluetooth SIG Assigned Numbers의 범주를 일부 사람이 읽기 쉽게 표시합니다. */
object BleAppearance {
    fun describe(value: Int): String = when (value and 0xFFC0) {
        0x0000 -> "범주 미지정"
        0x0040 -> "휴대전화"
        0x0080 -> "컴퓨터·태블릿"
        0x00C0 -> if (value == 0x00C2) "스마트워치" else "시계·워치"
        0x0100 -> "시계"
        0x0140 -> "디스플레이"
        0x0180 -> "리모컨"
        0x01C0 -> "안경형 기기(일반 안경 포함)"
        0x0200 -> "태그·비콘 계열"
        0x0240 -> "열쇠고리·태그"
        0x0280 -> "미디어 플레이어"
        0x02C0 -> "바코드 스캐너"
        0x0300 -> "온도계"
        0x0340 -> "심박 센서"
        0x0380 -> "혈압 측정기"
        0x03C0 -> when (value) {
            0x03C1 -> "키보드"
            0x03C2 -> "마우스"
            0x03C3 -> "조이스틱"
            0x03C4 -> "게임패드"
            else -> "입력장치(HID)"
        }
        else -> "기타 Appearance 범주 (종류 미확인)"
    }

    fun isEyewear(value: Int?): Boolean = value != null && (value and 0xFFC0) == 0x01C0
}

/** 제품 분류와 '기술적 검토 단계'는 별도로 계산합니다. */
object BleInsights {
    private val smartGlasses = Regex(
        "smart[ _-]?glass(?:es)?|ar[ _-]?glasses|ray[ _-]?ban|spectacles|vuzix|xreal|rokid|even[ _-]?realities",
        RegexOption.IGNORE_CASE,
    )
    private val cameras = Regex(
        "go[ _-]?pro|insta[ _-]?360|action[ _-]?cam(?:era)?|ip[ _-]?cam(?:era)?|wifi[ _-]?cam(?:era)?|webcam|esp32[ _-]?cam|(?:^|[^a-z])camera(?:[^a-z]|$)|spy[ _-]?cam",
        RegexOption.IGNORE_CASE,
    )
    private val headphones = Regex(
        "airpods|earbuds?|headsets?|earphones?|galaxy[ _-]?buds|bose[ _-]?qc|jabra|soundcore|beats[ _-]?(?:studio|fit|solo)",
        RegexOption.IGNORE_CASE,
    )
    private val watches = Regex("smart[ _-]?watch|galaxy[ _-]?watch|amazfit|garmin[ _-]?(?:watch|venu|forerunner)|fitbit|watch[0-9 _-]", RegexOption.IGNORE_CASE)
    private val phones = Regex("iphone|pixel[ _-]?[0-9]|galaxy[ _-]?[sza][0-9]|android[ _-]?phone", RegexOption.IGNORE_CASE)
    private fun standardUuid(uuid: String): String? {
        val match = Regex("^0000([0-9a-fA-F]{4})-0000-1000-8000-00805[fF]9[bB]34[fF][bB]$").matchEntire(uuid)
        return match?.groupValues?.get(1)?.lowercase()
    }

    fun identify(
        name: String,
        companyIds: Collection<Int>,
        serviceUuids: Collection<String>,
        serviceDataUuids: Collection<String> = emptyList(),
        appearance: Int? = null,
        appleContinuityType: Int? = null,
    ): BleIdentification {
        val services = (serviceUuids + serviceDataUuids).mapNotNull(::standardUuid).toSet()
        val maker = companyIds.firstOrNull()?.let(Classifier::companyName)
        val companyReason = if (maker != null)
            "회사 ID 광고 있음: $maker (완제품 제조사/모델 확정 불가)" else null
        val appearanceReason = appearance?.let { "Appearance 0x%04X: %s (기기 자체 선언)".format(it, BleAppearance.describe(it)) }
        val detectedName = name.trim()

        fun identified(kind: String, status: String, risk: Int, reason: String) = BleIdentification(
            kind, status, listOf(reason) + listOfNotNull(appearanceReason, companyReason), risk,
        )

        // 이름은 제조사가 임의로 넣는 문자열입니다. 카메라 기능이나 실제 모델을 증명하지 않습니다.
        if (smartGlasses.containsMatchIn(detectedName)) return identified(
            "스마트안경 이름 단서", "이름 기반 제품군 추정", 3, "광고 이름에 스마트안경 관련 표현",
        )
        if (cameras.containsMatchIn(detectedName)) return identified(
            "카메라 이름 단서", "이름 기반 제품군 추정", 3, "광고 이름에 카메라 관련 제품명/표현",
        )
        if (headphones.containsMatchIn(detectedName)) return identified(
            "이어폰·헤드셋 이름 단서", "이름 기반 제품군 추정", 2, "광고 이름에 오디오 제품 관련 표현",
        )
        if (watches.containsMatchIn(detectedName)) return identified(
            "워치·밴드 이름 단서", "이름 기반 제품군 추정", 2, "광고 이름에 워치 관련 표현",
        )
        if (phones.containsMatchIn(detectedName)) return identified(
            "휴대전화 이름 단서", "이름 기반 제품군 추정", 2, "광고 이름에 휴대전화 관련 표현",
        )
        if (BleAppearance.isEyewear(appearance)) return identified(
            "안경형 기기 Appearance", "광고 내 기기 범주 확인", 2,
            "Appearance가 안경형으로 선언됨 (일반 안경·스마트안경 구별 불가)",
        )

        if (appearance != null && (appearance and 0xFFC0) != 0x0000) return identified(
            BleAppearance.describe(appearance) + " 단서", "광고 내 기기 범주 확인", 2,
            "Appearance에 선언된 범주를 표시 (카메라 탑재 여부는 알 수 없음)",
        )
        if (companyIds.contains(0x004C) && appleContinuityType != null) {
            val kind = when (appleContinuityType) {
                0x07 -> "Apple 주변 연결·페어링 신호"
                0x12 -> "Apple 나의 찾기 관련 신호"
                0x10 -> "Apple 근처 기기 알림 신호"
                0x02 -> "Apple iBeacon 광고 신호"
                else -> "Apple 기기 관련 광고"
            }
            return identified(kind, "회사별 광고 유형 단서", 1,
                "Apple 회사 데이터 타입 0x%02X (기기 모델 식별 아님)".format(appleContinuityType))
        }

        // SIG가 특정 회사에 배정한 광고 서비스 UUID. 제품 모델/카메라 기능 인증이 아닙니다.
        val vendorService = when {
            services.any { it == "fea5" || it == "fea6" } -> "GoPro 등록 광고 서비스"
            services.any { it == "feb7" || it == "feb8" } -> "Meta 등록 광고 서비스"
            else -> null
        }
        if (vendorService != null) return BleIdentification(
            "$vendorService · 제품 미확인", "등록 광고 서비스 단서",
            listOf("$vendorService (회사 관련 단서이며 제품 종류는 확정 불가)") + listOfNotNull(companyReason), 1,
        )
        val servicesReason = if (services.isEmpty()) "서비스 UUID 미제공 또는 전용 UUID만 확인" else
            "표준 서비스: ${services.take(4).joinToString { "0x${it.uppercase()}" }}${if (services.size > 4) " 외 ${services.size - 4}개" else ""}"
        val category = when {
            "1812" in services -> "입력장치(HID) 서비스 단서"
            services.any { it in setOf("1843", "1844", "1848", "1849", "184d", "184e", "1850", "1851", "1852", "1854", "1855") } -> "오디오·미디어 서비스 단서"
            services.any { it in setOf("180d", "1814", "1816", "1818", "1826") } -> "운동·건강 서비스 단서"
            "181a" in services -> "환경 센서 서비스 단서"
            services.any { it in setOf("1827", "1828", "1859") } -> "메시 네트워크 서비스 단서"
            services.any { it in setOf("180f", "1800", "1801", "180a") } -> "범용 BLE 서비스 확인"
            else -> null
        }
        if (category != null) return BleIdentification(
            category, "서비스 단서만 확인 · 제품 미확인", listOf(servicesReason) + listOfNotNull(companyReason), 1,
        )
        if (companyIds.isNotEmpty()) return BleIdentification(
            "제조사 정보 확인 · 제품 미확인", "회사 ID만 확인", listOfNotNull(companyReason, servicesReason), 1,
        )
        if (serviceUuids.isNotEmpty() || serviceDataUuids.isNotEmpty()) return BleIdentification(
            "전용 서비스 광고 · 제품 미확인", "서비스 UUID만 확인", listOf("광고에 서비스 UUID 있음", "UUID만으로 제품 종류 확인 불가"), 1,
        )
        if (detectedName.isNotBlank()) return BleIdentification(
            "이름 확인 · 제품 미확인", "광고 이름만 확인", listOf("이름에 알려진 제품군 단서 없음"), 1,
        )
        return BleIdentification(
            "광고 식별정보 부족", "정보 부족", listOf("기기 이름·회사 ID·Service UUID·Appearance가 광고에 없거나 인식되지 않음"), 1,
        )
    }
}
