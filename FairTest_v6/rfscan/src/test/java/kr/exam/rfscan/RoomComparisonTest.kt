package kr.exam.rfscan

import org.junit.Assert.assertEquals
import org.junit.Test

class RoomComparisonTest {
    private fun ble(id: String, rssi: Int, packets: Int = 1) = RfDevice(
        id = id, type = SignalType.BLE, kind = "미확인", risk = 1, rssi = rssi, packets = packets,
    )
    private fun wifi(id: String) = RfDevice(
        id = id, type = SignalType.WIFI, kind = "AP", risk = 1, rssi = -30,
    )

    @Test fun `기준에 있던 장비와 와이파이는 제외`() {
        val out = RoomComparison.compare(setOf("same", "old"), listOf(
            ble("same", -50), wifi("ap"), ble("new1", -80), ble("new2", -42),
        ))
        assertEquals(3, out.totalObservedBle)
        assertEquals(1, out.alreadyInBaseline)
        assertEquals(listOf("new2", "new1"), out.newlyObserved.map { it.id })
    }

    @Test fun `기준에 없는 BLE가 없으면 신규 관측 없음`() {
        val out = RoomComparison.compare(setOf("same"), listOf(ble("same", -90), wifi("ap")))
        assertEquals(0, out.newlyObserved.size)
    }

    @Test fun `기준이 비어 있으면 이번 BLE가 모두 신규 관측`() {
        val out = RoomComparison.compare(emptySet(), listOf(ble("first", -65)))
        assertEquals(1, out.newlyObserved.size)
    }
}
