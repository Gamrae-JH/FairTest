package kr.exam.bledetector

import android.content.Context
import android.util.Base64
import java.security.SecureRandom

/** 원본 MAC/BSSID나 광고 내용을 보관하지 않는 1개 강의실의 임시 BLE 기준 목록. */
internal data class RoomBaseline(
    val createdAt: Long,
    val salt: ByteArray,
    val bleIds: Set<String>,
)

internal class RoomBaselineStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("fairtest_room_baseline_v1", Context.MODE_PRIVATE)

    companion object {
        const val EXPIRY_MS = 6L * 60 * 60 * 1000
        fun freshSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
    }

    fun load(): RoomBaseline? {
        val stamp = prefs.getLong("created_at", 0L)
        val now = System.currentTimeMillis()
        if (stamp <= 0 || stamp > now || now - stamp >= EXPIRY_MS) {
            if (stamp != 0L) clear()
            return null
        }
        return try {
            val salt = Base64.decode(prefs.getString("salt", "") ?: "", Base64.NO_WRAP)
            if (salt.size != 16) {
                clear()
                return null
            }
            RoomBaseline(stamp, salt, prefs.getStringSet("ble_ids", emptySet())?.toSet() ?: emptySet())
        } catch (_: IllegalArgumentException) {
            clear()
            null
        }
    }

    /** 해시된 신호원 주소와 임시 salt만 저장. 시험·강의실·학생 식별 정보는 저장하지 않음. */
    fun save(salt: ByteArray, bleIds: Set<String>): RoomBaseline? {
        require(salt.size == 16)
        val now = System.currentTimeMillis()
        val ok = prefs.edit().clear()
            .putLong("created_at", now)
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putStringSet("ble_ids", bleIds.toSet())
            .commit() // 앱 종료 직전에 저장해도 누락되지 않도록 동기 저장
        return if (ok) load() else null
    }

    fun clear() { prefs.edit().clear().commit() }
}
