package kr.exam.rfscan

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewRulesTest {
    @Test fun `관심 회사 ID만 있으면 의심`() {
        assertEquals(ReviewLevel.SUSPECT, ReviewRules.assessBle("", listOf(0x060C), emptyList()).level)
    }

    @Test fun `회사 ID와 제품 관련 이름 두 단서면 주의`() {
        assertEquals(ReviewLevel.CAUTION, ReviewRules.assessBle("Vuzix Smart Glasses", listOf(0x060C), emptyList()).level)
    }

    @Test fun `일반 배터리 서비스만으로 의심 등급을 올리지 않음`() {
        val result = ReviewRules.assessBle("", emptyList(), listOf("0000180f-0000-1000-8000-00805f9b34fb"))
        assertEquals(ReviewLevel.NONE, result.level)
        assertEquals("Battery Service (배터리)", ReviewRules.describeServiceUuid("0000180f-0000-1000-8000-00805f9b34fb"))
    }

    @Test fun `검증된 제품 패턴이 없으면 경고를 만들지 않음`() {
        val result = ReviewRules.assessBle("Smart Glasses", listOf(0x058E), emptyList())
        assertEquals(ReviewLevel.CAUTION, result.level)
        assertEquals(null, ReviewRules.matchVerifiedSignature(mapOf(0x058E to byteArrayOf(1,2)), emptySet()))
    }

    @Test fun `관심 회사의 등록 서비스 UUID만 있으면 의심`() {
        val result = ReviewRules.assessBle("", emptyList(), listOf("0000fea5-0000-1000-8000-00805f9b34fb"))
        assertEquals(ReviewLevel.SUSPECT, result.level)
        assertEquals("GoPro 등록 광고 서비스 (제품 확인 불가)", ReviewRules.describeServiceUuid("0000fea5-0000-1000-8000-00805f9b34fb"))
    }

    @Test fun `회사 ID와 등록 광고 서비스 UUID는 두 유형의 단서`() {
        val result = ReviewRules.assessBle("", listOf(0x02F2), listOf("0000fea5-0000-1000-8000-00805f9b34fb"))
        assertEquals(ReviewLevel.CAUTION, result.level)
    }

    @Test fun `등록된 같은 회사 서비스 UUID 여러 개여도 한 종류의 단서`() {
        val result = ReviewRules.assessBle("", emptyList(), listOf(
            "0000fea5-0000-1000-8000-00805f9b34fb",
            "0000fea6-0000-1000-8000-00805f9b34fb"))
        assertEquals(ReviewLevel.SUSPECT, result.level)
    }

    @Test fun `단순 WiFi 이름 패턴은 최대 의심`() {
        assertEquals(ReviewLevel.SUSPECT, ReviewRules.assessWifi("Wi-Fi Direct", 3).level)
    }
}
