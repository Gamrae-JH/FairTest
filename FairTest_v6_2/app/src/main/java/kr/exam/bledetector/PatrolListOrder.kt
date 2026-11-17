package kr.exam.bledetector

/**
 * 순찰 모드의 목록 *표시 위치*를 관리합니다. 스캔이나 최신 RSSI 측정에는 영향을 주지 않습니다.
 *
 * [present]의 입력은 현재 살아 있는 신호를 RSSI 강한 순서로 나열한 키입니다.
 * 고정 시에는 살아 있는 기존 키의 상대 순서를 유지하고 새 관측 키는 끝에 추가합니다.
 * 사라진 기기는 화면에서 제외하며, 재등장 시 신규 항목으로 끝에 붙습니다.
 */
internal class PatrolListOrder {
    private val positions = mutableListOf<String>()

    fun present(rankedNow: List<String>, locked: Boolean): List<String> {
        val uniqueRanked = rankedNow.distinct()
        if (!locked) {
            rerank(uniqueRanked)
            return uniqueRanked
        }
        val current = uniqueRanked.toHashSet()
        positions.retainAll(current)
        val known = positions.toHashSet()
        for (key in uniqueRanked) {
            if (known.add(key)) positions.add(key)
        }
        return positions.toList()
    }

    /** 현재 수신 강도 순서로 한 번 재배열. 고정 모드는 해제하지 않습니다. */
    fun rerank(rankedNow: List<String>) {
        positions.clear()
        positions.addAll(rankedNow.distinct())
    }

    fun clear() = positions.clear()
}
