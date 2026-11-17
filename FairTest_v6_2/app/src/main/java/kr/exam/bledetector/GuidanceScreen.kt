package kr.exam.bledetector

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val GuidePanel = Color(0xFF181D24)
private val GuideMuted = Color(0xFFB1BAC7)
private val GuideAccent = Color(0xFF77A9FF)
private val GuideWarning = Color(0xFFFFCA70)

private const val CONTACT_EMAIL = "jh5746@knu.ac.kr"
private const val CONTACT_SUBJECT = "FairTest 문의 및 피드백"

/** 실제 운영 전 담당 교수와 학교의 시험 감독·개인정보 처리 지침을 확인해야 하는 예시 문구. */
private val studentNoticeExample = """
이번 시험에서는 전자기기 부정사용 예방을 위한 보조 수단으로 주변 블루투스 광고 신호와 Wi-Fi 액세스 포인트 신호를 확인할 수 있습니다.
이 도구는 다른 기기에 접속하거나 통신 내용을 읽지 않습니다. 일부 기기 식별 정보는 시험 전후 신호 비교를 위해 임시 처리될 수 있으며, 사용 후 기준 기록을 삭제합니다.
무선 신호만으로 기기 소지자 또는 부정행위 여부를 판정하지 않습니다. 필요한 조치는 담당 교수와 학교의 시험 감독 규정에 따라 진행합니다.
시험 중 허용되지 않은 전자기기 사용을 삼가 주시기 바랍니다.
""".trimIndent()

@Composable
fun FirstUseNoticeDialog(onAcknowledge: () -> Unit) {
    AlertDialog(
        // 중요한 주의사항은 확인 버튼으로만 닫습니다.
        onDismissRequest = {},
        title = { Text("FairTest 사용 전 확인", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("이 앱은 주변 무선 신호를 확인하는 시험 감독 보조 도구입니다.")
                Text("① 탐지 결과만으로 기기 소지자나 부정행위 여부를 특정·판정하지 마세요.")
                Text("② 새로 관측된 신호는 새로 입실한 기기의 증거가 아니며, RSSI는 거리·강의실 내부 존재 확률이 아닙니다.")
                Text("③ 신호만을 근거로 시험을 중단하거나 학생 소지품 확인을 요구하지 마세요. 담당 교수·학교 절차를 따르세요.")
                Text("④ 입실 비교용 식별정보가 임시 처리·저장될 수 있습니다. 시험 종료 후 기준 목록을 삭제하고 외부 공유에 주의하세요.")
                Text("사용법·학생 고지 문구 예시·탐지 한계 등은 [이용 안내] 탭에서 다시 확인할 수 있습니다.",
                    color = GuideAccent, fontSize = 12.sp)
            }
        },
        confirmButton = { Button(onClick = onAcknowledge) { Text("확인하고 시작") } },
    )
}

@Composable
fun GuidanceScreen() {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("이용 안내", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("제목을 누르면 세부 내용이 열립니다. 이 문서는 앱 사용 가이드이며, 학교의 공식 지침이나 법률 검토를 대신하지 않습니다.",
            color = GuideMuted, fontSize = 12.sp)

        GuideSection("사용 방법", initiallyExpanded = true) {
            GuideLabel("① 순찰 모드")
            GuideBody("복도를 이동하며 BLE·Wi-Fi 신호 세기를 확인하고, 위치 이름을 직접 입력해 비교합니다. 신호가 가장 강한 위치가 기기의 실제 위치라는 뜻은 아닙니다.")
            GuideBody("[지금 보이는 신호] 목록은 기본적으로 RSSI가 강한 순서대로 실시간 정렬됩니다. 스크롤하거나 기기 항목을 눌러도 실시간 정렬이 유지됩니다. 목록이 움직이지 않게 하려면 [순서 고정] 버튼을 직접 누르세요. 고정 중에도 RSSI는 계속 갱신되고 새 기기는 목록 아래에 추가됩니다. [현재 신호순 재정렬]을 누르면 고정 상태에서 그 순간의 RSSI 순서로 다시 배치되며, [고정 해제]를 누르면 실시간 정렬로 돌아갑니다.")
            GuideLabel("② 10초 스캔")
            GuideBody("한 자리에서 10초 동안 BLE·Wi-Fi 신호를 검색합니다. 감지 기준 RSSI를 조정할 수 있습니다. 스캔된 항목을 누르면 세부 정보를 보고, 길게 누르면 제한된 분석 정보를 복사할 수 있습니다.")
            GuideLabel("③ 입실 비교")
            GuideBody("학생이 없는 강의실에서 45초 기준 스캔을 저장하고, 학생 입실 후 같은 위치에서 45초 비교 스캔을 실행합니다. 이전에 관측되지 않은 BLE 주소만 표시하며 Wi-Fi는 비교하지 않습니다.")
            GuideBody("기준 목록은 임시 식별 해시로 저장됩니다. 6시간 뒤 다음 조회 시 만료되며, 시험이 끝나면 [입실 비교 → 기준 초기화]에서 직접 삭제하세요.")
            GuideLabel("스캔 전 확인")
            GuideBody("휴대전화의 블루투스·Wi-Fi·위치 서비스를 켜고 앱에서 요청한 권한을 허용하세요. Wi-Fi는 연결되어 있지 않아도 켜져 있으면 주변 AP를 검색할 수 있습니다.")
        }

        GuideSection("학생 고지 문구 예시") {
            GuideBody("이 문구는 참고용입니다. 시험 전에 담당 교수 및 학교 지침에 맞춰 표현과 고지 시점을 확인하세요.")
            Text(studentNoticeExample, color = Color.White, fontSize = 14.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(10.dp))
            Button(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipboard == null) {
                    Toast.makeText(context, "복사 기능을 사용할 수 없습니다.", Toast.LENGTH_SHORT).show()
                } else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("FairTest 학생 고지 문구", studentNoticeExample))
                    Toast.makeText(context, "학생 고지 문구를 복사했습니다.", Toast.LENGTH_SHORT).show()
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("학생 고지 문구 복사") }
        }

        GuideSection("탐지 결과 해석의 한계") {
            GuideLabel("'신규 관측'의 의미")
            GuideBody("기준 스캔에서는 보이지 않았지만 비교 스캔에서 확인된 BLE 주소입니다. 원래 있던 기기가 광고를 늦게 시작하거나 주소를 바꾸면 신규로 보일 수 있습니다.")
            GuideLabel("RSSI의 한계")
            GuideBody("RSSI가 강하면 가까울 가능성은 있지만, 장애물·휴대전화 방향·송신 출력에 크게 영향을 받습니다. 강의실 안에 있는지 또는 몇 m 떨어졌는지 확정할 수 없습니다.")
            GuideLabel("제조사·UUID와 3단계 분류")
            GuideBody("제조사 ID나 Service UUID는 제품 종류를 추정하는 단서입니다. '의심·주의·경고'는 기술적 검토 우선순위일 뿐, 실제 부정행위의 확률·증거를 의미하지 않습니다. 경고는 사전에 검증된 제품 패턴이 등록된 경우에만 적용됩니다.")
            GuideLabel("제품군 표시와 미분류 이유")
            GuideBody("기기 이름·회사 ID·Service UUID·Appearance를 함께 확인하지만, 이름이나 Appearance도 기기 자체가 송출한 선언값입니다. 카메라·안경형 단서는 실제 카메라 유무를 증명하지 않습니다. 제조사만 확인되는 경우에는 '제품 미확인', 정보가 거의 없으면 '광고 식별정보 부족'으로 표시합니다. 범용 칩 회사 ID만으로 자작 카메라로 판단하지 않습니다.")
            GuideLabel("미탐지 가능성")
            GuideBody("BLE 광고를 하지 않는 기기, 일반 Bluetooth 검색에서 발견되지 않는 연결된 기기, 스캔 범위 밖의 기기 등은 검색되지 않을 수 있습니다. 검색 결과가 없다고 장비가 없다는 뜻은 아닙니다.")
        }

        GuideSection("개인정보 주의사항") {
            GuideBody("앱은 무선기기 이름을 기본적으로 숨겨 표시하지만, 검색 과정에서 기기 주소나 광고 정보를 처리할 수 있습니다. 입실 비교 기능은 같은 기기 여부를 비교하기 위해 임시 해시 식별자와 키를 단말 내부에 저장합니다.")
            GuideBody("해시된 식별자도 상황에 따라 개인을 알아볼 수 있는 정보가 될 수 있습니다. 학생의 이름·학번·좌석과 연결하거나 시험 기록으로 장기 보관하지 마세요.")
            GuideBody("기기 상세 정보 복사·스크린샷·외부 메신저 공유 시 정보가 단말 밖으로 나갈 수 있습니다. Service UUID나 광고 데이터에도 식별 단서가 포함될 수 있으므로 필요한 내용만 공유하세요.")
            GuideBody("시험 후에는 [입실 비교]에서 기준 목록을 초기화하세요. 앱을 삭제하지 않는 한 복사한 내용이나 별도로 저장한 스크린샷은 자동으로 삭제되지 않습니다.")
        }

        GuideSection("감독관 운영 유의사항") {
            GuideBody("실제 시험에 사용하기 전 담당 교수와 적용 목적·운영 방법을 협의하고 학교의 시험 감독·개인정보 처리 규정을 확인하세요. 현장에서의 구두 고지만으로 모든 법적 요건이 충족되는 것은 아닙니다.")
            GuideBody("탐지 결과만으로 특정 학생을 지목하거나 소지품 검사·시험 중단·시간 변경을 결정하지 마세요. 추가 조치가 필요하면 담당 교수와 공식 감독 절차에 따르세요.")
            GuideBody("이 앱은 통신을 차단하거나 타인의 통신 내용을 해독하는 기능이 없습니다. 모든 검색 결과는 불완전한 기술적 참고자료로 취급하세요.")
        }

        // 사용자가 메일 앱을 직접 열고 전송 여부를 결정합니다. 앱에서 자동 발송하지 않습니다.
        GuideSection("문의 및 피드백") {
            GuideBody("FairTest의 기능 개선 제안, 오류 제보 및 사용 경험을 환영합니다.")
            Text(
                CONTACT_EMAIL,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:$CONTACT_EMAIL")
                        putExtra(Intent.EXTRA_SUBJECT, CONTACT_SUBJECT)
                    }
                    try {
                        context.startActivity(emailIntent)
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "이메일 앱을 찾을 수 없습니다. 주소를 복사해 주세요.", Toast.LENGTH_LONG).show()
                    } catch (_: SecurityException) {
                        Toast.makeText(context, "이메일 앱을 열 수 없습니다. 주소를 복사해 주세요.", Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("이메일로 의견 보내기") }
            TextButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    if (clipboard == null) {
                        Toast.makeText(context, "복사 기능을 사용할 수 없습니다.", Toast.LENGTH_SHORT).show()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("FairTest 문의 이메일", CONTACT_EMAIL))
                        Toast.makeText(context, "이메일 주소를 복사했습니다.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("이메일 주소 복사") }
            GuideBody("메일 앱이 열리면 수신 주소와 제목을 확인하고 직접 내용을 작성해 전송해 주세요. 앱은 이메일을 자동으로 발송하지 않습니다.")
            GuideBody("개인정보 보호를 위해 학생의 이름·학번·좌석, MAC 주소, 고유 광고 데이터, 개인을 식별할 수 있는 스캔 기록은 보내지 말아 주세요.")
            GuideBody("FairTest는 시험 감독을 돕기 위한 비공식 보조 도구이며, 학교의 공식 시험 관리 시스템이나 승인된 탐지 장비를 의미하지 않습니다.")
        }

        Text("FairTest · 시험 감독 보조용 무선 환경 분석 도구", color = GuideMuted,
            fontSize = 11.sp, modifier = Modifier.padding(vertical = 10.dp))
    }
}

@Composable
private fun GuideSection(
    title: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = GuidePanel),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
            Text(if (expanded) "▲" else "▼", color = GuideAccent, fontSize = 13.sp)
        }
        if (expanded) {
            HorizontalDivider(color = Color(0xFF343B46))
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun GuideLabel(value: String) {
    Text(value, color = GuideAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun GuideBody(value: String) {
    Text(value, color = GuideMuted, fontSize = 13.sp, lineHeight = 20.sp)
}
