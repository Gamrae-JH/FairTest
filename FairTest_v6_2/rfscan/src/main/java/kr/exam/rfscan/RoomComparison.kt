package kr.exam.rfscan

/**
 * 기준 스캔에 없던 BLE 관측값만 추립니다. Wi-Fi는 제외합니다.
 * id는 두 스캔에서 같은 16바이트 salt로 만든 해시여야 합니다.
 * '새 관측'은 '방에 새로 들어온 기기' 또는 '부정행위'를 뜻하지 않습니다.
 */
data class RoomComparisonResult(
    val totalObservedBle: Int,
    val alreadyInBaseline: Int,
    val newlyObserved: List<RfDevice>,
)

object RoomComparison {
    fun compare(baselineIds: Set<String>, current: List<RfDevice>): RoomComparisonResult {
        val ble = current.filter { it.type == SignalType.BLE }
        val fresh = ble.filter { it.id !in baselineIds }.sortedByDescending { it.rssi }
        return RoomComparisonResult(
            totalObservedBle = ble.size,
            alreadyInBaseline = ble.size - fresh.size,
            newlyObserved = fresh,
        )
    }
}
