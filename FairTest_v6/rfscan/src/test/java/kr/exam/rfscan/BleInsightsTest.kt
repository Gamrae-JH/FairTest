package kr.exam.rfscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BleInsightsTest {
    @Test fun `안경 Appearance 광고 수신`() {
        val bytes = byteArrayOf(2, 0x01, 0x06, 3, 0x19, 0xC0.toByte(), 0x01, 0)
        assertEquals(0x01C0, BleAdvertising.appearanceFrom(bytes))
        assertTrue(BleAppearance.describe(0x01C0).contains("안경"))
    }

    @Test fun `잘린 광고를 안전하게 처리`() {
        assertEquals(null, BleAdvertising.appearanceFrom(byteArrayOf(3, 0x19, 0xC0.toByte())))
    }

    @Test fun `카메라 모델명이 있는 ESP32 CAM만 카메라 단서`() {
        assertTrue(BleInsights.identify("ESP32-CAM", listOf(0x02E5), emptyList()).kind.contains("카메라"))
        assertTrue(!BleInsights.identify("ESP32", listOf(0x02E5), emptyList()).kind.contains("카메라"))
    }

    @Test fun `범용 칩 회사 ID는 의심으로 취급하지 않음`() {
        assertEquals(ReviewLevel.NONE, ReviewRules.assessBle("", listOf(0x0059), emptyList()).level)
        assertEquals(ReviewLevel.NONE, ReviewRules.assessBle("", listOf(0x02E5), emptyList()).level)
    }

    @Test fun `안경 Appearance만 있으면 의심이고 확인 패턴이 없어 경고 아님`() {
        assertEquals(ReviewLevel.SUSPECT, ReviewRules.assessBle("", emptyList(), emptyList(), appearance = 0x01C0).level)
    }

    @Test fun `관심 제조사 ID와 UUID가 동시 광고되면 주의`() {
        val goproService = "0000fea5-0000-1000-8000-00805f9b34fb"
        assertEquals(ReviewLevel.CAUTION, ReviewRules.assessBle("", listOf(0x02F2), listOf(goproService)).level)
    }

    @Test fun `범용 배터리 서비스는 제품 미확인으로 기록하지만 의심 아님`() {
        val battery = "0000180f-0000-1000-8000-00805f9b34fb"
        assertTrue(BleInsights.identify("", emptyList(), listOf(battery)).status.contains("제품 미확인"))
        assertEquals(ReviewLevel.NONE, ReviewRules.assessBle("", emptyList(), listOf(battery)).level)
    }

    @Test fun `이름과 제조사 UUID 없이 광고하면 정보 부족`() {
        assertEquals("정보 부족", BleInsights.identify("", emptyList(), emptyList()).status)
    }
}
