package kr.exam.bledetector

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kr.exam.rfscan.PatrolConfig
import kr.exam.rfscan.RfDevice
import kr.exam.rfscan.ReviewLevel
import kr.exam.rfscan.ReviewRules
import kr.exam.rfscan.Classifier
import kr.exam.rfscan.RfPatrol
import kr.exam.rfscan.RfScanConfig
import kr.exam.rfscan.RfScanReport
import kr.exam.rfscan.RoomComparison
import kr.exam.rfscan.RfScanner
import kr.exam.rfscan.SignalType

private val Bg = Color(0xFF0F1216)
private val Panel = Color(0xFF181D24)
private val Muted = Color(0xFF8B95A3)
private val Ok = Color(0xFF3FB68B)
private val Warn = Color(0xFFE0A83A)
private val Caution = Color(0xFFFF8A3D)
private val Bad = Color(0xFFE5484D)
private val Accent = Color(0xFF4C8DFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Panel)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { Root() }
            }
        }
    }
}

@Composable
private fun Root() {
    val context = LocalContext.current
    // 기존 v4 설치자에게도 업데이트 후 첫 실행 때 한 번 안내합니다.
    val guidancePrefs = remember(context) {
        context.getSharedPreferences("fairtest_first_use_guidance", Context.MODE_PRIVATE)
    }
    var showFirstUseNotice by remember {
        mutableStateOf(!guidancePrefs.getBoolean("notice_acknowledged_v1", false))
    }
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("FairTest", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("시험장 무선 신호 확인 · BLE / Wi-Fi", color = Muted, fontSize = 12.sp)
        }
        TabRow(selectedTabIndex = tab, containerColor = Bg, contentColor = Color.White) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("순찰 모드", fontSize = 12.sp, maxLines = 1) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("10초 스캔", fontSize = 12.sp, maxLines = 1) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("입실 비교", fontSize = 12.sp, maxLines = 1) })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("이용 안내", fontSize = 12.sp, maxLines = 1) })
        }
        when (tab) {
            0 -> PatrolScreen()
            1 -> ScanScreen()
            2 -> ArrivalComparisonScreen()
            else -> GuidanceScreen()
        }
    }
    if (showFirstUseNotice) {
        FirstUseNoticeDialog(onAcknowledge = {
            guidancePrefs.edit().putBoolean("notice_acknowledged_v1", true).apply()
            showFirstUseNotice = false
        })
    }
}

// ───────────────────────── 공통 ─────────────────────────

@Suppress("DEPRECATION")
private fun vibrate(ctx: Context, ms: Long) {
    val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    else v.vibrate(ms)
}

/** 권한·블루투스·Wi-Fi·위치 확인. 문제가 있으면 안내 문구를 돌려주고 해당 설정 화면을 엶 */
private fun checkReady(ctx: Context, problems: List<String>): String? {
    if (problems.isEmpty()) return null
    when {
        problems.any { it.startsWith("위치") } -> ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        problems.any { it.startsWith("블루투스를 켜") } -> ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        problems.any { it.startsWith("Wi-Fi를 켜") } -> ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
    }
    return problems.joinToString("\n")
}

@Composable
private fun PanelCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
private fun ThresholdSlider(value: Float, enabled: Boolean, hint: String, onChange: (Float) -> Unit) {
    PanelCard(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("감지 기준 세기", color = Color.White, fontSize = 14.sp)
            Text("${value.toInt()} dBm", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = -98f..-45f, enabled = enabled)
        Text(hint, color = Muted, fontSize = 12.sp)
    }
}

private fun reviewColor(level: ReviewLevel): Color = when (level) {
    ReviewLevel.NONE -> Muted
    ReviewLevel.SUSPECT -> Warn
    ReviewLevel.CAUTION -> Caution
    ReviewLevel.WARNING -> Bad
}

/** 다른 앱에 복사해 분석할 때 개인 식별 정보와 광고 원본 바이트는 포함하지 않음. */
private fun safeDeviceSummary(d: RfDevice): String = buildString {
    appendLine("FairTest - 기술적 검토 정보")
    appendLine("신호: ${if (d.type == SignalType.BLE) "BLE" else "Wi-Fi AP"}")
    appendLine("추정 분류: ${d.kind}")
    if (d.type == SignalType.BLE) appendLine("식별 상태: ${d.identificationStatus}")
    appendLine("검토 등급: ${d.review.label} (부정행위 확률 아님)")
    appendLine("RSSI: ${d.rssi} dBm")
    if (d.band != null) appendLine("대역: ${d.band}")
    if (d.type == SignalType.BLE) {
        val companies = d.companyIds.joinToString { "0x%04X (%s)".format(it, Classifier.companyName(it)) }
        appendLine("Company IDs: ${companies.ifBlank { "미제공" }}")
        appendLine("Appearance: ${d.appearance?.let { "0x%04X (%s)".format(it, kr.exam.rfscan.BleAppearance.describe(it)) } ?: "미제공"}")
        appendLine("식별 근거: ${d.identificationReasons.joinToString(" / ").ifBlank { "확인되지 않음" }}")
        appendLine("Service UUIDs: ${d.serviceUuids.joinToString().ifBlank { "미제공" }}")
        appendLine("Service Data UUIDs: ${d.serviceDataUuids.joinToString().ifBlank { "미제공" }}")
        appendLine("광고 수신 횟수: ${d.packets}")
    }
    appendLine("판단 근거: ${d.reviewReasons.joinToString(" / ")}")
    appendLine("참고: MAC/BSSID, 기기 이름, SSID, 광고 데이터 원문 제외. 서비스 UUID에는 드물게 고유 식별 정보가 있을 수 있으므로 외부 공유 전 확인하세요. 기기·사람·위치 미확정.")
}

private fun copyDeviceSummary(ctx: Context, d: RfDevice) {
    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("신호 분석 정보", safeDeviceSummary(d)))
    Toast.makeText(ctx, "주소·이름 제외 후 복사됨. 외부 공유 전 UUID 확인", Toast.LENGTH_LONG).show()
}

@Composable
private fun DeviceDetailDialog(d: RfDevice, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("탐지 신호 상세 정보") },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                Text("${d.kind} · ${d.review.label}", color = reviewColor(d.review), fontWeight = FontWeight.Bold)
                if (d.type == SignalType.BLE) Text("식별 상태: ${d.identificationStatus}", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Text(if (d.type == SignalType.BLE) "BLE 광고 신호" else "Wi-Fi 액세스 포인트")
                Text("RSSI: ${d.rssi} dBm · 수신 ${d.packets}회")
                d.band?.let { Text("주파수 대역: $it") }
                if (d.type == SignalType.BLE) {
                    Spacer(Modifier.height(10.dp))
                    Text("Company ID (제조사 데이터)", fontWeight = FontWeight.Bold)
                    if (d.companyIds.isEmpty()) Text("광고에 없음")
                    else d.companyIds.forEach { id -> Text("0x%04X · %s".format(id, Classifier.companyName(id))) }
                    Spacer(Modifier.height(8.dp))
                    Text("Appearance (광고 내 선언 기기 범주)", fontWeight = FontWeight.Bold)
                    val appearanceText = d.appearance?.let { value ->
                        "0x%04X · %s".format(value, kr.exam.rfscan.BleAppearance.describe(value))
                    } ?: "광고에 없음"
                    Text(appearanceText, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Service UUID", fontWeight = FontWeight.Bold)
                    if (d.serviceUuids.isEmpty()) Text("광고에 없음")
                    else d.serviceUuids.forEach {
                        Text(it, fontSize = 12.sp)
                        Text(ReviewRules.describeServiceUuid(it), color = Muted, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Service Data UUID", fontWeight = FontWeight.Bold)
                    if (d.serviceDataUuids.isEmpty()) Text("광고에 없음")
                    else d.serviceDataUuids.forEach { Text(it, fontSize = 12.sp) }
                }
                if (d.type == SignalType.BLE) {
                    Spacer(Modifier.height(10.dp))
                    Text("제품군 추정·미분류 사유", fontWeight = FontWeight.Bold)
                    d.identificationReasons.forEach { Text("• $it", fontSize = 13.sp) }
                }
                Spacer(Modifier.height(10.dp))
                Text("검토 단계 근거", fontWeight = FontWeight.Bold)
                d.reviewReasons.forEach { Text("• $it", fontSize = 13.sp) }
                Spacer(Modifier.height(8.dp))
                Text("이 등급은 기기 종류 확인 우선순위입니다. 부정행위의 증거나 강의실 내부 존재 확률이 아닙니다.",
                    color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        dismissButton = { TextButton(onClick = { copyDeviceSummary(ctx, d) }) { Text("정보 복사") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeviceRow(d: RfDevice, onDetails: (RfDevice) -> Unit) {
    val ctx = LocalContext.current
    val col = reviewColor(d.review)
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(
                onClickLabel = "상세 정보 열기",
                onLongClickLabel = "상세 정보 복사",
                onClick = { onDetails(d) },
                onLongClick = { copyDeviceSummary(ctx, d) },
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (d.type == SignalType.BLE) "BLE" else "Wi-Fi", fontSize = 11.sp, color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(4.dp))
                .background(if (d.type == SignalType.BLE) Color(0xFF3355AA) else Color(0xFF2E7D5B))
                .padding(horizontal = 6.dp, vertical = 2.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(d.kind, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f, fill = false))
                Text(d.review.label, fontSize = 11.sp, color = col,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .background(col.copy(alpha = 0.13f)).padding(horizontal = 6.dp, vertical = 3.dp))
            }
            val sub = if (d.type == SignalType.BLE) {
                d.companyIds.firstOrNull()?.let { "회사 0x%04X · %s".format(it, Classifier.companyName(it)) }
                    ?: "회사 ID 미제공"
            } else d.band ?: "Wi-Fi AP"
            Text(sub, color = Muted, fontSize = 11.sp)
            if (d.type == SignalType.BLE)
                Text(d.identificationStatus, color = Muted, fontSize = 11.sp)
            if (d.type == SignalType.BLE)
                d.appearance?.let { appearance ->
                    Text("Appearance: ${kr.exam.rfscan.BleAppearance.describe(appearance)}", color = Muted, fontSize = 11.sp)
                }
            if (d.type == SignalType.BLE && d.serviceUuids.isNotEmpty())
                Text("Service UUID ${d.serviceUuids.size}개", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(6.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text("${d.rssi} dBm", color = Color.White, fontSize = 13.sp)
            SignalBar(d.rssi, col, 60)
        }
    }
    HorizontalDivider(color = Color(0xFF2A313B))
}

@Composable
private fun SignalBar(rssi: Int, color: Color, widthDp: Int?, heightDp: Int = 6) {
    val pct = ((rssi + 100) * 2).coerceIn(4, 100) / 100f
    val w = if (widthDp == null) Modifier.fillMaxWidth() else Modifier.width(widthDp.dp)
    Box(Modifier.padding(top = 4.dp).then(w).height(heightDp.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF232A33))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(pct).background(color))
    }
}

/** "301호" → "302호", "3-1" → "3-2". 숫자가 없으면 그대로 */
private fun nextLabel(label: String): String {
    val m = Regex("^(.*?)(\\d+)(\\D*)$").find(label) ?: return label
    val (pre, num, post) = m.destructured
    return pre + (num.toInt() + 1).toString().padStart(num.length, '0') + post
}

/** BLE/Wi-Fi에서 같은 해시가 나와도 다른 행으로 취급하는 표시용 키. */
private fun patrolRowKey(d: RfDevice): String = "${d.type.name}:${d.id}"

// ───────────────────────── 순찰 모드 ─────────────────────────

private enum class Feedback(val label: String) { VIBRATE("진동"), SOUND("소리"), OFF("끔") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PatrolScreen() {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    val patrol = remember { RfPatrol(ctx) }
    val state by patrol.state.collectAsState()

    var threshold by remember { mutableFloatStateOf(prefs.getFloat("patrol_threshold", -88f)) }
    var feedback by remember { mutableStateOf(Feedback.valueOf(prefs.getString("feedback", Feedback.VIBRATE.name)!!)) }
    var label by remember { mutableStateOf(prefs.getString("next_label", "301호") ?: "301호") }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedDevice by remember { mutableStateOf<RfDevice?>(null) }
    // 순찰 모드 표시 순서는 스캔 결과와 독립적으로 관리합니다.
    // RSSI와 분류는 계속 갱신하되, 고정 중에는 기존 항목 위치를 유지합니다.
    val orderKeeper = remember { PatrolListOrder() }
    var orderLocked by remember { mutableStateOf(true) }
    var orderRefresh by remember { mutableIntStateOf(0) }
    var showAllPatrolDevices by remember { mutableStateOf(false) }
    val patrolScrollState = rememberScrollState()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (patrol.missingPermissions().isNotEmpty()) message = "권한이 거부되었습니다. 설정 > 앱 > FairTest > 권한에서 허용해주세요."
    }

    DisposableEffect(Unit) { onDispose { patrol.stop() } }
    // 화면이 꺼지면 BLE 스캔이 멈출 수 있어 순찰 중에는 화면을 켜 둠
    DisposableEffect(state.running) {
        view.keepScreenOn = state.running
        onDispose { view.keepScreenOn = false }
    }
    // 스크롤 중 목록 순서가 움직이지 않도록, 고정을 해제한 상태에서도 스크롤하면 자동 고정.
    LaunchedEffect(state.running, patrolScrollState.isScrollInProgress) {
        if (state.running && patrolScrollState.isScrollInProgress && !orderLocked) {
            orderLocked = true
        }
    }

    // 가까워질수록 빨라지는 진동·비프 (금속탐지기처럼)
    LaunchedEffect(state.running, feedback) {
        if (!state.running || feedback == Feedback.OFF) return@LaunchedEffect
        val tone = if (feedback == Feedback.SOUND) ToneGenerator(AudioManager.STREAM_MUSIC, 70) else null
        try {
            while (true) {
                val s = patrol.state.value.strongest
                if (s == null) { delay(300); continue }
                // -98 dBm → 1.5초 간격, -45 dBm → 0.1초 간격
                val t = ((s.rssi + 98).coerceIn(0, 53)) / 53f
                val interval = (1500 - 1400 * t).toLong()
                if (tone != null) tone.startTone(if (s.review == ReviewLevel.WARNING) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP, 60)
                else vibrate(ctx, if (s.review == ReviewLevel.WARNING) 70 else 35)
                delay(interval)
            }
        } finally {
            tone?.release()
        }
    }

    fun config() = PatrolConfig(rssiMin = threshold.toInt())

    fun toggle() {
        message = null
        if (state.running) {
            patrol.stop()
            orderKeeper.clear()
            return
        }
        if (patrol.missingPermissions().isNotEmpty()) { launcher.launch(RfScanner.requiredPermissions()); return }
        checkReady(ctx, patrol.readiness(config()))?.let { message = it; return }
        orderKeeper.clear()
        orderLocked = true
        showAllPatrolDevices = false
        patrol.start(scope, config())
    }

    Column(Modifier.fillMaxSize().verticalScroll(patrolScrollState).padding(16.dp)) {
        Text("복도를 걸으며 계속 감지합니다. 교실 문 앞마다 「기록」을 누르면 어느 교실에서 가장 센지 비교합니다.",
            fontSize = 13.sp, color = Muted, modifier = Modifier.padding(bottom = 12.dp))

        Button(onClick = { toggle() }, modifier = Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (state.running) Color(0xFF3A3F47) else Accent)) {
            Text(if (state.running) "순찰 멈춤" else "순찰 시작", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        message?.let { Text(it, color = Warn, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
        if (state.running) state.warnings.forEach { Text(it, color = Warn, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }

        // 미터
        PanelCard(Modifier.padding(top = 12.dp)) {
            val s = state.strongest
            val col = s?.let { reviewColor(it.review) } ?: Ok
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("가장 센 신호", color = Muted, fontSize = 12.sp)
                    Text(s?.kind ?: if (state.running) "기준 이상 신호 없음" else "대기 중", color = col,
                        fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (s != null) Text(if (s.type == SignalType.BLE) "블루투스" else "Wi-Fi ${s.band ?: ""}", color = Muted, fontSize = 12.sp)
                }
                Text(s?.let { "${it.rssi}" } ?: "–", color = col, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                Text(" dBm", color = Muted, fontSize = 13.sp)
            }
            SignalBar(s?.rssi ?: -100, col, null, 14)
            Text("기준 이상 ${state.live.size}개 · 블루투스 ${state.live.count { it.type == SignalType.BLE }} · Wi-Fi ${state.live.count { it.type == SignalType.WIFI }}" +
                (state.wifiAgeSec?.let { " · Wi-Fi ${it}초 전 측정" } ?: ""), color = Muted, fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp))
        }

        // 체크포인트 기록
        PanelCard(Modifier.padding(top = 12.dp)) {
            Text("문 앞에서 기록", color = Color.White, fontSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                OutlinedTextField(label, { label = it }, singleLine = true, modifier = Modifier.weight(1f),
                    label = { Text("위치 (예: 302호)") })
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    if (label.isBlank()) return@Button
                    patrol.mark(label.trim())
                    vibrate(ctx, 20)
                    label = nextLabel(label.trim())
                    prefs.edit().putString("next_label", label).apply()
                }, enabled = state.running, modifier = Modifier.height(56.dp)) { Text("기록") }
            }
            Text("기록하면 위치 번호가 자동으로 1 올라갑니다. 같은 위치를 다시 기록하면 덮어씁니다.", color = Muted, fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp))
        }

        // 비교 결과
        if (state.checkpoints.isNotEmpty()) {
            val verdicts = state.verdicts()
            PanelCard(Modifier.padding(top = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("위치별 비교 (${state.checkpoints.size}곳)", color = Color.White, fontSize = 14.sp)
                    TextButton(onClick = { patrol.clearCheckpoints() }) { Text("초기화", color = Muted) }
                }
                Text("각 신호를 가장 세게 잡힌 위치에 배정한 비교 결과입니다. 강의실 내 존재 여부는 확정할 수 없습니다.", color = Muted, fontSize = 12.sp)
                verdicts.forEachIndexed { i, v ->
                    val top = i == 0 && v.owned > 0
                    val col = when { v.ownedHighRisk > 0 -> Bad; v.owned > 0 -> Warn; else -> Ok }
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(v.label + if (top) "  ← 비교상 최상단" else "", color = if (top) col else Color.White,
                                fontSize = 16.sp, fontWeight = if (top) FontWeight.Bold else FontWeight.Normal)
                            Text(if (v.owned == 0) "이 위치에서 가장 센 신호 없음"
                                else v.ownedKinds.entries.joinToString(", ") { "${it.key} ${it.value}" },
                                color = Muted, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${v.owned}개", color = col, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            v.maxRssi?.let { Text("최대 $it dBm", color = Muted, fontSize = 11.sp) }
                        }
                    }
                    HorizontalDivider(color = Color(0xFF2A313B))
                }
            }
        }

        // 지금 보이는 신호: 표시 순서만 고정하고, 각 기기의 RSSI·분류 정보는 최신 값으로 교체.
        if (state.running && state.live.isNotEmpty()) {
            val ranked = state.live.sortedWith(
                compareByDescending<RfDevice> { it.rssi }
                    .thenBy { it.type.name }.thenBy { it.id }
            )
            val currentByKey = ranked.associateBy { patrolRowKey(it) }
            // 사용자가 재정렬 버튼을 누른 순간에도 새 순서를 즉시 그리도록 refresh 값을 키로 사용.
            val ordered = remember(state.live, orderLocked, orderRefresh) {
                orderKeeper.present(ranked.map { patrolRowKey(it) }, orderLocked)
                    .mapNotNull { currentByKey[it] }
            }
            val shown = if (showAllPatrolDevices) ordered else ordered.take(12)
            PanelCard(Modifier.padding(top = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("지금 보이는 신호 (${ordered.size}개)", color = Color.White, fontSize = 14.sp)
                    FilterChip(
                        selected = orderLocked,
                        onClick = { orderLocked = !orderLocked },
                        label = { Text(if (orderLocked) "순서 고정 중" else "실시간 정렬", fontSize = 12.sp) },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("RSSI는 계속 갱신 · 기존 항목 위치만 고정", color = Muted,
                        fontSize = 11.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        orderKeeper.rerank(ranked.map { patrolRowKey(it) })
                        orderRefresh++
                    }) { Text("현재 신호순 재정렬", fontSize = 12.sp) }
                }
                if (!orderLocked) {
                    Text("실시간 정렬 중입니다. 목록을 스크롤하거나 항목을 누르면 자동으로 고정됩니다.",
                        color = Muted, fontSize = 11.sp)
                }
                shown.forEach { device ->
                    key(patrolRowKey(device)) {
                        DeviceRow(device) {
                            if (!orderLocked) orderLocked = true
                            selectedDevice = it
                        }
                    }
                }
                if (ordered.size > 12) {
                    TextButton(onClick = { showAllPatrolDevices = !showAllPatrolDevices },
                        modifier = Modifier.fillMaxWidth()) {
                        Text(if (showAllPatrolDevices) "12개만 표시" else "나머지 ${ordered.size - 12}개도 보기")
                    }
                }
            }
        }

        ThresholdSlider(threshold, enabled = true,
            hint = "복도에서는 벽·문 때문에 신호가 약해지므로 -85~-90 dBm을 권장합니다. 바꾸면 순찰을 다시 시작합니다.") {
            threshold = it
            prefs.edit().putFloat("patrol_threshold", it).apply()
        }
        LaunchedEffect(threshold.toInt()) {
            if (patrol.state.value.running) { delay(400); patrol.start(scope, config()) }
        }

        PanelCard(Modifier.padding(top = 12.dp)) {
            Text("신호 알림", color = Color.White, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                Feedback.entries.forEach { f ->
                    FilterChip(selected = feedback == f, onClick = {
                        feedback = f; prefs.edit().putString("feedback", f.name).apply()
                    }, label = { Text(f.label) })
                }
            }
            Text("시험 중 복도에서는 진동을 권장합니다. 신호가 강할수록 알림 간격이 짧아집니다. 미분류 신호도 알림에 포함됩니다.", color = Muted, fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp))
        }
        Text("Wi-Fi를 자주 새로 측정하려면 개발자 옵션 → 'Wi-Fi 검색 제한'을 꺼주세요.", color = Muted, fontSize = 12.sp,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp))
    }
    selectedDevice?.let { DeviceDetailDialog(it) { selectedDevice = null } }
}

// ───────────────────────── 10초 스캔 ─────────────────────────

@Composable
private fun ScanScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scanner = remember { RfScanner(ctx) }
    val prefs = remember { ctx.getSharedPreferences("settings", Context.MODE_PRIVATE) }

    var report by remember { mutableStateOf<RfScanReport?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var threshold by remember { mutableFloatStateOf(prefs.getFloat("threshold", -75f)) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedDevice by remember { mutableStateOf<RfDevice?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (scanner.missingPermissions().isNotEmpty()) message = "권한이 거부되었습니다. 설정 > 앱 > FairTest > 권한에서 허용해주세요."
    }

    fun startScan() {
        message = null
        if (scanner.missingPermissions().isNotEmpty()) { launcher.launch(RfScanner.requiredPermissions()); return }
        checkReady(ctx, scanner.readiness())?.let { message = it; return }
        report = null
        selectedDevice = null
        scanning = true
        scope.launch {
            val t = threshold.toInt()
            val result = scanner.scan(RfScanConfig(durationMs = 10_000, bleRssiMin = t, wifiRssiMin = t)) { report = it }
            report = result
            scanning = false
            if (result.warnings.isNotEmpty()) message = result.warnings.joinToString("\n")
            if (result.strong.isNotEmpty()) vibrate(ctx, 400)
        }
    }

    val strong = report?.strong.orEmpty()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("한 자리에서 10초간 주변 블루투스·Wi-Fi 신호를 감지합니다. 기기 이름·식별자는 저장하지 않습니다.",
            fontSize = 13.sp, color = Muted, modifier = Modifier.padding(bottom = 12.dp))

        Button(onClick = { startScan() }, enabled = !scanning,
            modifier = Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(16.dp)) {
            val left = report?.let { ((it.config.durationMs - it.elapsedMs) / 1000).coerceAtLeast(0) } ?: 10
            Text(if (scanning) "감지 중… ${left}초" else if (report == null) "감지 시작" else "다시 감지",
                fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        message?.let { Text(it, color = Warn, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }

        ThresholdSlider(threshold, enabled = !scanning,
            hint = "오른쪽으로 갈수록 강한 신호만 셉니다. 신호가 강하더라도 교실 안에 있다고 확정할 수는 없습니다.") {
            threshold = it; prefs.edit().putFloat("threshold", it).apply()
        }

        val r = report
        if (r != null) {
            PanelCard(Modifier.padding(top = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("기준 이상 신호", color = Color.White)
                        Text("블루투스 ${strong.count { it.type == SignalType.BLE }} · Wi-Fi ${strong.count { it.type == SignalType.WIFI }}",
                            color = Muted, fontSize = 12.sp)
                    }
                    Text("${strong.size}", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
                        color = when {
                            strong.isEmpty() -> Ok
                            strong.any { it.review == ReviewLevel.WARNING } -> Bad
                            strong.any { it.review == ReviewLevel.CAUTION } -> Caution
                            strong.any { it.review == ReviewLevel.SUSPECT } -> Warn
                            else -> Ok
                        })
                }
                Text("전체 ${r.devices.size}개" + if (!r.wifiFresh && r.finished) " · Wi-Fi는 최근 캐시 결과" else "",
                    color = Muted, fontSize = 12.sp)
                if (strong.isEmpty() && r.finished)
                    Text("기준 이상 세기의 신호가 없습니다.", color = Ok, modifier = Modifier.padding(vertical = 8.dp))
                strong.sortedByDescending { it.rssi }.forEach { DeviceRow(it) { selectedDevice = it } }
            }
        }
    }
    selectedDevice?.let { DeviceDetailDialog(it) { selectedDevice = null } }
}


// ────────────────────── 입실 전·후 BLE 비교 ──────────────────────

private const val ROOM_SCAN_DURATION_MS = 45_000L

@Composable
private fun ArrivalComparisonScreen() {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val store = remember { RoomBaselineStore(ctx) }
    val readinessScanner = remember { RfScanner(ctx) }
    val scanConfig = remember {
        // 기준 목록에는 약한 신호도 모두 넣어야 입실 후 강해진 기존 신호를 신규로 오인하지 않음.
        RfScanConfig(durationMs = ROOM_SCAN_DURATION_MS, scanBle = true, scanWifi = false,
            bleRssiMin = -100, includeNames = false)
    }

    var baseline by remember { mutableStateOf(store.load()) }
    var report by remember { mutableStateOf<RfScanReport?>(null) }
    var lastWasComparison by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedDevice by remember { mutableStateOf<RfDevice?>(null) }
    var threshold by remember { mutableFloatStateOf(-80f) }
    var strongOnly by remember { mutableStateOf(false) }
    var confirmReplace by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        message = if (readinessScanner.missingPermissions(scanConfig).isEmpty())
            "권한을 허용했습니다. 버튼을 다시 눌러주세요."
        else "블루투스·위치 권한이 필요합니다. 설정에서 허용해주세요."
    }

    DisposableEffect(scanning) {
        // 제한 없는 BLE 광고 스캔은 화면이 꺼지면 중단될 수 있음.
        view.keepScreenOn = scanning
        onDispose { view.keepScreenOn = false }
    }

    fun beginScan(captureBaseline: Boolean) {
        if (scanning) return
        message = null
        if (readinessScanner.missingPermissions(scanConfig).isNotEmpty()) {
            permissionLauncher.launch(RfScanner.requiredPermissions(scanWifi = false))
            return
        }
        checkReady(ctx, readinessScanner.readiness(scanConfig))?.let { message = it; return }

        val previous = if (captureBaseline) null else store.load()
        if (!captureBaseline && previous == null) {
            baseline = null
            report = null
            message = "기준 스캔이 없거나 6시간이 지나 만료됐습니다. 빈 강의실에서 기준을 다시 저장하세요."
            return
        }

        val salt = if (captureBaseline) RoomBaselineStore.freshSalt() else previous!!.salt
        val scanner = RfScanner(ctx, comparisonSalt = salt)
        lastWasComparison = !captureBaseline
        report = null
        selectedDevice = null
        scanning = true
        scope.launch {
            try {
                val result = scanner.scan(scanConfig) { report = it }
                report = result
                if (result.warnings.isNotEmpty()) {
                    // 오류가 있는 스캔은 빈 기준으로 저장하지 않음.
                    message = result.warnings.joinToString("\n")
                } else if (captureBaseline) {
                    val ids = result.devices.filter { it.type == SignalType.BLE }.map { it.id }.toSet()
                    val saved = store.save(salt, ids)
                    if (saved == null) message = "기준 목록 저장에 실패했습니다. 다시 시도해주세요."
                    else {
                        baseline = saved
                        message = if (ids.isEmpty())
                            "BLE 신호 0개로 기준을 저장했습니다. 신호를 놓쳤을 수 있으니 비교 전에 기준 스캔 재시도를 권장합니다."
                        else "기준 BLE ${ids.size}개 저장 완료. 같은 강의실에서 입실 후 비교를 진행하세요."
                    }
                } else {
                    // 결과는 report에 보관. 해시 기준은 앱 내부 저장소에만 남음.
                    message = "비교가 끝났습니다. 기준에 없었던 BLE 관측값만 표시합니다."
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "스캔 중 오류가 발생했습니다. 블루투스·위치 설정을 확인한 뒤 다시 시도해주세요."
            } finally {
                scanning = false
            }
        }
    }

    val change = if (lastWasComparison && baseline != null && report != null)
        RoomComparison.compare(baseline!!.bleIds, report!!.devices) else null
    val newDevices = change?.newlyObserved.orEmpty()
    val focused = newDevices.filter { it.rssi >= threshold.toInt() }
    val shown = if (strongOnly) focused else newDevices
    val secondsLeft = report?.let { ((ROOM_SCAN_DURATION_MS - it.elapsedMs) / 1000).coerceAtLeast(0) }
        ?: ROOM_SCAN_DURATION_MS / 1000

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("빈 강의실의 BLE 신호를 기준으로 저장한 뒤, 학생 입실 후 처음 관측된 신호만 확인합니다. Wi-Fi AP는 비교 대상에서 제외합니다.",
            color = Muted, fontSize = 13.sp)

        PanelCard(Modifier.padding(top = 12.dp)) {
            Text("① 시험 전: 기준 스캔 (45초)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            val current = baseline
            if (current == null) {
                Text("저장된 기준 없음 · 빈 강의실에서 실행하세요.", color = Muted, fontSize = 12.sp)
            } else {
                Text("기준 BLE ${current.bleIds.size}개 · ${java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.KOREA).format(java.util.Date(current.createdAt))} 저장",
                    color = Ok, fontSize = 13.sp)
                Text("6시간 후 자동 만료 · 다른 강의실에서는 다시 기준을 측정해야 합니다.", color = Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = {
                if (baseline != null) confirmReplace = true else beginScan(true)
            }, enabled = !scanning, modifier = Modifier.fillMaxWidth()) {
                Text(if (baseline == null) "빈 강의실 기준 스캔 시작" else "기준 다시 측정")
            }
            if (baseline != null) {
                TextButton(onClick = { confirmClear = true }, enabled = !scanning) { Text("기준 초기화", color = Muted) }
            }
        }

        PanelCard(Modifier.padding(top = 12.dp)) {
            Text("② 학생 입실 후: 비교 스캔 (45초)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("기준 목록과 동일한 관측 주소는 숨기고, 기준에 없는 BLE 신호만 따로 보여줍니다.",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
            Spacer(Modifier.height(10.dp))
            Button(onClick = { beginScan(false) }, enabled = !scanning && baseline != null,
                modifier = Modifier.fillMaxWidth()) {
                Text("입실 후 비교 스캔 시작")
            }
            if (baseline == null) Text("기준 스캔을 먼저 완료해야 합니다.", color = Muted, fontSize = 12.sp)
        }

        if (scanning) {
            PanelCard(Modifier.padding(top = 12.dp)) {
                Text(if (lastWasComparison) "입실 후 비교 측정 중…" else "빈 강의실 기준 측정 중…",
                    color = Accent, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(
                    progress = { (1f - secondsLeft.toFloat() / (ROOM_SCAN_DURATION_MS / 1000).toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                )
                Text("남은 시간 약 ${secondsLeft}초 · 스캔이 끝날 때까지 이 화면을 열어 두세요.", color = Muted, fontSize = 12.sp)
            }
        }

        message?.let { Text(it, color = Warn, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)) }

        if (change != null) {
            PanelCard(Modifier.padding(top = 12.dp)) {
                Text("③ 기준에 없던 BLE 신호", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("이번 BLE ${change.totalObservedBle}개 중 기준과 일치 ${change.alreadyInBaseline}개 · 신규 관측 ${newDevices.size}개",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                Text("이 중 기준보다 센 신호(${threshold.toInt()} dBm 이상): ${focused.size}개",
                    color = if (focused.isEmpty()) Muted else Warn, fontSize = 13.sp)
                if (report?.finished == false) Text("아직 측정 중이며 목록이 달라질 수 있습니다.", color = Accent, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = strongOnly, onCheckedChange = { strongOnly = it })
                    Text("강한 신호만 보기", color = Color.White, fontSize = 13.sp)
                }
                Slider(value = threshold, onValueChange = { threshold = it }, valueRange = -98f..-45f)
                Text("-98 dBm(약한 신호 포함) ~ -45 dBm(매우 강함). RSSI는 거리나 강의실 내부 존재 확률이 아닙니다.",
                    color = Muted, fontSize = 11.sp)
                if (shown.isEmpty()) {
                    Text(if (newDevices.isEmpty()) "이번 비교 스캔에서 기준에 없는 BLE 주소가 관측되지 않았습니다."
                        else "현재 신호 필터를 충족하는 신규 관측 신호는 없습니다.",
                        color = Ok, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    shown.forEach { device ->
                        Text("신규 관측 · ${device.packets}회 광고 수신" +
                            if (device.packets < 3) " · 반복 확인 권장" else " · 반복 수신됨",
                            color = Warn, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                        DeviceRow(device) { selectedDevice = it }
                    }
                }
            }
        }

        Text("주의: '신규 관측'은 이번에 처음 검색된 주소라는 뜻입니다. 기준 스캔에서 놓친 장비나 주소를 바꾼 BLE 기기도 신규로 보일 수 있습니다. 이 결과만으로 반입·소지자·부정행위를 판단하지 마세요.",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp, bottom = 24.dp))
    }

    if (confirmReplace) AlertDialog(
        onDismissRequest = { confirmReplace = false },
        title = { Text("기준을 다시 측정할까요?") },
        text = { Text("기존 기준을 새 스캔 결과로 교체합니다. 기존 비교 결과는 초기화됩니다.") },
        confirmButton = { TextButton(onClick = {
            confirmReplace = false
            beginScan(true)
        }) { Text("다시 측정") } },
        dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("취소") } },
    )
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("기준 목록을 삭제할까요?") },
        text = { Text("휴대폰 내부에 저장된 비교용 해시와 임시 키를 삭제합니다.") },
        confirmButton = { TextButton(onClick = {
            store.clear()
            baseline = null
            report = null
            message = "기준 목록을 삭제했습니다."
            confirmClear = false
        }) { Text("삭제") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("취소") } },
    )
    selectedDevice?.let { DeviceDetailDialog(it) { selectedDevice = null } }
}
