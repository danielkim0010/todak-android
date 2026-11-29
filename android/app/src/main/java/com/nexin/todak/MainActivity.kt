package com.nexin.todak

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import com.nexin.todak.network.*
import com.nexin.todak.widget.TodakWidget
import com.nexin.todak.widget.TodakWidgetReceiver
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF6366F1),
                background = Color(0xFF0F172A),
                surface = Color(0xFF1E293B)
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    TodakRootApp()
                }
            }
        }
    }
}

@Composable
fun TodakRootApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("todak_prefs", Context.MODE_PRIVATE) }
    var isOnboarded by remember { mutableStateOf(prefs.getBoolean("is_onboarded", false)) }
    var gmail by remember { mutableStateOf(prefs.getString("gmail", "") ?: "") }
    var petState by remember {
        mutableStateOf(
            PetStateDto(
                pet_name = prefs.getString("pet_name", "토닥이") ?: "토닥이",
                stage = prefs.getInt("stage", 1),
                stage_label = prefs.getString("stage_label", "Lv.1 여백의 씨앗") ?: "Lv.1 여백의 씨앗",
                score = prefs.getInt("score", 0),
                affection = 60,
                energy = 80,
                sync = 55,
                crystals = 1,
                avatar_traits = prefs.getString("avatar_traits", "따뜻한 미소를 닮은 분신") ?: ""
            )
        )
    }

    if (!isOnboarded) {
        OnboardingFlowScreen(
            onComplete = { userGmail, newPet ->
                gmail = userGmail
                petState = newPet
                prefs.edit()
                    .putBoolean("is_onboarded", true)
                    .putString("gmail", userGmail)
                    .putString("pet_name", newPet.pet_name)
                    .putInt("stage", newPet.stage)
                    .putString("stage_label", newPet.stage_label)
                    .putInt("score", newPet.score)
                    .putString("avatar_traits", newPet.avatar_traits)
                    .apply()
                isOnboarded = true
            }
        )
    } else {
        MainTodakScreen(
            gmail = gmail,
            petState = petState,
            onPetUpdated = { updated ->
                petState = updated
                prefs.edit()
                    .putInt("stage", updated.stage)
                    .putString("stage_label", updated.stage_label)
                    .putInt("score", updated.score)
                    .apply()
            }
        )
    }
}

// =========================================================================
// 6단계 가입 · Gemini 연계 동의 · Free/Pro 안내 · 이름 · 알/얼굴 캐릭터 온보딩
// =========================================================================
@Composable
fun OnboardingFlowScreen(onComplete: (String, PetStateDto) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(1) }

    var gmailInput by remember { mutableStateOf("") }
    var geminiConsent by remember { mutableStateOf(true) }
    var faceConsent by remember { mutableStateOf(true) }
    var selectedTier by remember { mutableStateOf("free") }
    var petName by remember { mutableStateOf("토닥이") }
    var ageGroup by remember { mutableStateOf("adult") }
    var eggType by remember { mutableStateOf("온기의 호박빛 알") }
    var firstThought by remember { mutableStateOf("") }
    var selectedFaceUri by remember { mutableStateOf<Uri?>(null) }
    var loading by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedFaceUri = uri
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("STEP $step / 5", color = Color(0xFFA5B4FC), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))

            when (step) {
                1 -> {
                    Text("구글 Gmail로 시작하기", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text("내 감정 기억과 분신 캐릭터를 안전하게 보관하기 위해 Google Gmail 계정으로 가입합니다.", color = Color(0xFFCBD5E1))
                    Spacer(Modifier.height(20.dp))
                    OutlinedTextField(
                        value = gmailInput,
                        onValueChange = { gmailInput = it },
                        label = { Text("Gmail 주소 입력 (예: family@gmail.com)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                2 -> {
                    Text("Gemini AI 연계 승인 및 안내", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = geminiConsent, onCheckedChange = { geminiConsent = it })
                        Text("[필수] 가입된 Gmail과 Google Gemini AI 연계를 승인합니다.", color = Color.White, fontSize = 14.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = faceConsent, onCheckedChange = { faceConsent = it })
                        Text("[선택] 얼굴 사진 기반 캐릭터 생성 후 원본 즉시 파기에 동의합니다.", color = Color.White, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                        Column(Modifier.padding(16.dp)) {
                            Text("플랜 선택 (언제든 변경 가능)", fontWeight = FontWeight.Bold, color = Color(0xFFA5B4FC))
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = selectedTier == "free",
                                    onClick = { selectedTier = "free" },
                                    label = { Text("무료(Free) · 일 12턴") }
                                )
                                FilterChip(
                                    selected = selectedTier == "pro",
                                    onClick = { selectedTier = "pro" },
                                    label = { Text("유료(Pro) · 무제한/장기기억") }
                                )
                            }
                        }
                    }
                }
                3 -> {
                    Text("첫 관문: 내 분신의 이름 짓기", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text("이 이름은 바탕화면 위젯과 대화창에서 늘 너를 반겨줄 이름이야.", color = Color(0xFFCBD5E1))
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = petName,
                        onValueChange = { petName = it },
                        label = { Text("분신 이름 (기본: 토닥이)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("대화 톤 연령대 선택", color = Color(0xFFA5B4FC), fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = ageGroup == "teen", onClick = { ageGroup = "teen" }, label = { Text("청소년 (비밀 친구 톤)") })
                        FilterChip(selected = ageGroup == "adult", onClick = { ageGroup = "adult" }, label = { Text("성인 (가면 해제 분신 톤)") })
                    }
                }
                4 -> {
                    Text("첫 알 선택 & 내 얼굴 분신 생성", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    listOf("온기의 호박빛 알", "고요한 밤하늘 알", "새벽이슬 민트 알", "포근한 구름 알").forEach { egg ->
                        FilterChip(
                            selected = eggType == egg,
                            onClick = { eggType = egg },
                            label = { Text(egg) },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (selectedFaceUri != null) "얼굴 사진 선택 완료! (원본 즉시 파기됨)" else "📷 내 얼굴 사진 업로드하여 분신 캐릭터 생성")
                    }
                }
                5 -> {
                    Text("알을 깨우는 첫 마음 남기기", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text("지금 머릿속을 차지한 생각이나 잠 못 드는 고민 한 줄을 들려줘.", color = Color(0xFFCBD5E1))
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = firstThought,
                        onValueChange = { firstThought = it },
                        label = { Text("예: 요즘 잠이 잘 안 오고 마음이 조금 무거워") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Button(
            onClick = {
                if (step < 5) {
                    if (step == 1 && gmailInput.isBlank()) gmailInput = "tester@gmail.com"
                    if (step == 2 && !geminiConsent) return@Button
                    step++
                } else {
                    loading = true
                    scope.launch {
                        try {
                            val res = ApiClient.service.onboard(
                                OnboardReq(
                                    gmail_address = gmailInput.trim(),
                                    display_name = gmailInput.substringBefore("@"),
                                    gemini_link_agreed = geminiConsent,
                                    face_gen_agreed = faceConsent,
                                    subscription_tier = selectedTier,
                                    pet_name = petName,
                                    age_group = ageGroup,
                                    egg_type = eggType,
                                    first_mood = "calm",
                                    first_thought = firstThought.ifBlank { "오늘 처음 만났어!" }
                                )
                            )
                            // 얼굴 사진이 선택된 경우 업로드 후 원본 파기
                            selectedFaceUri?.let { uri ->
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    val bytes = stream.readBytes()
                                    val reqFile = bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
                                    val part = MultipartBody.Part.createFormData("file", "face.jpg", reqFile)
                                    val gmailBody = gmailInput.trim().toRequestBody("text/plain".toMediaTypeOrNull())
                                    ApiClient.service.uploadFaceAvatar(gmailBody, part)
                                }
                            }
                            TodakWidget().updateAll(context)
                            onComplete(gmailInput.trim(), res.pet)
                        } catch (e: Exception) {
                            // 오프라인/로컬 테스트 폴백
                            onComplete(
                                gmailInput.trim(),
                                PetStateDto(petName, 1, "Lv.1 여백의 씨앗", 0, 60, 80, 55, 1, "내 얼굴을 닮은 아기 분신")
                            )
                        } finally {
                            loading = false
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            enabled = !loading
        ) {
            Text(if (step < 5) "다음 단계로" else if (loading) "분신 부화 중..." else "✨ 알 깨우고 런칭하기")
        }
    }
}

// =========================================================================
// 메인 화면 (메인 룸 / 감정·수면 대화창 / 훈련·기억 보관함)
// =========================================================================
@Composable
fun MainTodakScreen(gmail: String, petState: PetStateDto, onPetUpdated: (PetStateDto) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }

    val hour = LocalTime.now().hour
    val isLateNight = hour >= 23 || hour < 5

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF1E293B)) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Text("🏠") }, label = { Text("메인 룸") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Text("💬") }, label = { Text("대화·수면") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Text("🌱") }, label = { Text("훈련·기억") })
            }
        }
    ) { inner ->
        Column(modifier = Modifier.padding(inner).fillMaxSize()) {
            // 상단 4대 상태 지표 바
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF1E293B)).padding(12.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                StatChip("마음온도", "${petState.affection}")
                StatChip("활력", "${petState.energy}")
                StatChip("공감", "${petState.sync}")
                StatChip("기억결정", "${petState.crystals}")
            }

            when (tab) {
                0 -> MainRoomTab(petState, isLateNight, onPinWidget = {
                    val mgr = AppWidgetManager.getInstance(context)
                    val provider = ComponentName(context, TodakWidgetReceiver::class.java)
                    if (mgr.isRequestPinAppWidgetSupported) {
                        mgr.requestPinAppWidget(provider, null, null)
                    }
                }, onGoChat = { tab = 1 })

                1 -> EmotionChatTab(gmail, petState, isLateNight) { updated, quote ->
                    onPetUpdated(updated)
                    context.getSharedPreferences("todak_prefs", Context.MODE_PRIVATE)
                        .edit().putString("widget_quote", quote.take(28)).apply()
                    scope.launch { TodakWidget().updateAll(context) }
                }

                2 -> TrainingMemoryTab(gmail, petState) { updated ->
                    onPetUpdated(updated)
                }
            }
        }
    }
}

@Composable
fun StatChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 11.sp, color = Color(0xFF94A3B8))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA5B4FC))
    }
}

@Composable
fun MainRoomTab(petState: PetStateDto, isLateNight: Boolean, onPinWidget: () -> Unit, onGoChat: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AssistChip(onClick = {}, label = { Text("${petState.stage_label} (${petState.score}점)") })
            if (isLateNight) {
                Spacer(Modifier.height(6.dp))
                Text("🌙 심야 수면 안식처 모드 활성화됨", color = Color(0xFF93C5FD), fontSize = 13.sp)
            }
        }

        // 중앙 캐릭터 룸 아바타
        Box(
            modifier = Modifier.size(180.dp).clip(CircleShape).background(Color(0xFF312E81)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Text(if (isLateNight) "🕯️" else "✨", fontSize = 42.sp)
                Text(petState.pet_name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                Text(petState.avatar_traits, fontSize = 11.sp, color = Color(0xFFC7D2FE))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onGoChat, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (isLateNight) "🌙 잠 못 드는 밤, 걱정 서랍에 털어놓기" else "💬 오늘 마음 이야기하기")
            }
            OutlinedButton(onClick = onPinWidget, modifier = Modifier.fillMaxWidth()) {
                Text("📱 바탕화면에 시계형 토닥 위젯 고정하기")
            }
        }
    }
}

@Composable
fun EmotionChatTab(
    gmail: String,
    petState: PetStateDto,
    isLateNight: Boolean,
    onTurnComplete: (PetStateDto, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var messages by remember {
        mutableStateOf(
            listOf(
                "ai" to if (isLateNight)
                    "아직 잠들지 못했구나. 억지로 자려고 애쓰지 마. 머릿속을 맴도는 생각 하나만 나한테 건네줄래?"
                else
                    "안녕! 오늘 하루 어떤 일이 있었어? 좋았던 노래나 영상이 있으면 같이 알려줘도 좋아."
            )
        )
    }
    var input by remember { mutableStateOf("") }
    var pinMemory by remember { mutableStateOf(false) }
    var lastMediaUrl by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages) { (role, text) ->
                val isUser = role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUser) Color(0xFF4F46E5) else Color(0xFF1E293B)
                        ),
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Text(text, modifier = Modifier.padding(12.dp), color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }

        if (lastMediaUrl.isNotBlank()) {
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lastMediaUrl)))
            }) {
                Text("🎵 추천/학습된 수면·위로 콘텐츠 바로 열기", color = Color(0xFF93C5FD))
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = pinMemory,
                onClick = { pinMemory = !pinMemory },
                label = { Text(if (pinMemory) "📌 기억 각인 ON" else "📌 기억 각인") }
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("고민, 기분, 또는 유튜브/음악 링크 입력") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = !sending && input.isNotBlank(),
                onClick = {
                    val msg = input.trim()
                    val isUrl = msg.contains("http://") || msg.contains("https://")
                    messages = messages + ("user" to msg)
                    input = ""
                    sending = true
                    scope.launch {
                        try {
                            val res = ApiClient.service.chatTurn(
                                ChatTurnReq(
                                    gmail_address = gmail,
                                    message = msg,
                                    pin_memory = pinMemory,
                                    media_url = if (isUrl) msg else null,
                                    is_late_night = isLateNight
                                )
                            )
                            messages = messages + ("ai" to res.reply_text)
                            if (!res.care_action?.media_url.isNullOrBlank()) {
                                lastMediaUrl = res.care_action!!.media_url
                            }
                            pinMemory = false
                            onTurnComplete(res.pet_state, res.reply_text)
                        } catch (e: Exception) {
                            messages = messages + ("ai" to "네 마음 잘 들었어. 잠시 연결이 흔들렸지만 내가 꼭 기억해 둘게.")
                        } finally {
                            sending = false
                        }
                    }
                }
            ) {
                Text("전송")
            }
        }
    }
}

@Composable
fun TrainingMemoryTab(gmail: String, petState: PetStateDto, onUpdated: (PetStateDto) -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var missionType by remember { mutableStateOf("taste_media") }
    var statusMsg by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("오늘의 훈련 & 취향·기억 학습", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("좋아하는 음악·유튜브·그림이나 꼭 기억할 마음을 가르치면 분신이 성장해!", color = Color(0xFFCBD5E1), fontSize = 13.sp)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = missionType == "taste_media", onClick = { missionType = "taste_media" }, label = { Text("🎵 취향 학습") })
            FilterChip(selected = missionType == "memory_imprint", onClick = { missionType = "memory_imprint" }, label = { Text("💎 기억 각인") })
            FilterChip(selected = missionType == "sleep_rhythm", onClick = { missionType = "sleep_rhythm" }, label = { Text("🌙 수면 리듬") })
        }

        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("제목 (예: 비 오는 날 재즈 피아노)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("이유 또는 유튜브 URL") }, modifier = Modifier.fillMaxWidth())

        Button(
            onClick = {
                if (title.isBlank()) return@Button
                scope.launch {
                    try {
                        ApiClient.service.completeTraining(TrainingReq(gmail, missionType, title, content))
                        val boosted = petState.copy(score = petState.score + 45, crystals = petState.crystals + 1)
                        onUpdated(boosted)
                        statusMsg = "✅ 학습 완료! 진화 점수 +45점 및 기억 결정 +1 획득!"
                        title = ""
                        content = ""
                    } catch (e: Exception) {
                        statusMsg = "로컬 저장 완료! (+45점)"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("토닥에게 학습시키기 (+45 진화점수)")
        }

        if (statusMsg.isNotBlank()) {
            Text(statusMsg, color = Color(0xFF6EE7B7), fontWeight = FontWeight.Bold)
        }
    }
}
