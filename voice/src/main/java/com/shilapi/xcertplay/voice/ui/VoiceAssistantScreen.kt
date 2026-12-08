package com.shilapi.xcertplay.voice.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shilapi.xcertplay.voice.AssistantSettingsSnapshot
import com.shilapi.xcertplay.voice.OnlineConfig
import com.shilapi.xcertplay.voice.RecognitionMode
import com.shilapi.xcertplay.voice.VoiceAssistantEngine
import com.shilapi.xcertplay.voice.VoiceMessage
import com.shilapi.xcertplay.voice.VoicePhase
import com.shilapi.xcertplay.voice.VoiceRole
import com.shilapi.xcertplay.voice.VoiceUiState
import com.shilapi.xcertplay.voice.tts.OfflineBurmeseTts

/**
 * The Myanmar voice screen. Copy is bilingual by design: the driver reads Burmese, while the
 * English line helps a passenger or installer who does not read it.
 */
@Composable
fun VoiceAssistantScreen(
    engine: VoiceAssistantEngine,
    onRequestMicrophone: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    openSettingsInitially: Boolean = false,
) {
    val state by engine.state.collectAsState()
    var showSettings by remember { mutableStateOf(openSettingsInitially) }

    LaunchedEffect(Unit) {
        engine.refresh()
        if (engine.state.value.settings?.autoListen == true) onRequestMicrophone()
    }

    VoiceTheme {
        Box(
            modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(VoiceColors.background, VoiceColors.backgroundLift))),
        ) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            ) {
                val wide = maxWidth >= 760.dp
                Column(Modifier.fillMaxSize()) {
                    Header(state, onClose = onClose, onSettings = { showSettings = true })
                    Spacer(Modifier.height(12.dp))
                    if (wide) {
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            AssistantPanel(
                                state = state,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onToggle = engine::toggleListening,
                                onSettings = { showSettings = true },
                            )
                            Spacer(Modifier.width(20.dp))
                            ConversationPanel(
                                state = state,
                                engine = engine,
                                modifier = Modifier.weight(1.15f).fillMaxHeight(),
                                onSettings = { showSettings = true },
                            )
                        }
                    } else {
                        AssistantPanel(
                            state = state,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                            onToggle = engine::toggleListening,
                            onSettings = { showSettings = true },
                        )
                        Spacer(Modifier.height(10.dp))
                        ConversationPanel(
                            state = state,
                            engine = engine,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            onSettings = { showSettings = true },
                        )
                    }
                }
            }
            if (showSettings) {
                SettingsOverlay(
                    state = state,
                    engine = engine,
                    onClose = { showSettings = false },
                )
            }
        }
    }
}

@Composable
private fun Header(state: VoiceUiState, onClose: () -> Unit, onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(
                "မြန်မာ အသံ",
                color = VoiceColors.text,
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Myanmar voice assistant · offline and online",
                color = VoiceColors.muted,
                fontSize = 13.sp,
            )
        }
        StatusChip(state)
        Spacer(Modifier.width(10.dp))
        SmallButton("ဆက်တင်") { onSettings() }
        Spacer(Modifier.width(8.dp))
        SmallButton("ပိတ်") { onClose() }
    }
}

@Composable
private fun StatusChip(state: VoiceUiState) {
    val (label, color) = when {
        state.status.offlineReady -> "အော့ဖ်လိုင်း အသင့်" to VoiceColors.accent
        state.status.onlineReady -> "အွန်လိုင်း အသင့်" to VoiceColors.accent
        else -> "ပြင်ဆင်ရန် လိုသည်" to VoiceColors.warning
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
    ) {
        Text(
            label,
            color = color,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun AssistantPanel(
    state: VoiceUiState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onToggle: () -> Unit,
    onSettings: () -> Unit,
) {
    val listening = state.phase == VoicePhase.LISTENING
    val pulse = rememberInfiniteTransition(label = "voice-pulse")
    val wave by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "voice-wave",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 186.dp else 238.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val orbColor = when (state.phase) {
                VoicePhase.LISTENING -> VoiceColors.accent
                VoicePhase.THINKING -> VoiceColors.warning
                VoicePhase.SPEAKING -> VoiceColors.accent
                VoicePhase.IDLE -> VoiceColors.surfaceHigh
            }
            Canvas(Modifier.fillMaxSize()) {
                val base = size.minDimension / 2f
                val extra = if (listening) (wave * 0.09f + state.amplitude * 0.10f) * base else 0f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(orbColor.copy(alpha = 0.34f), Color.Transparent),
                        center = center,
                        radius = base,
                    ),
                    radius = base,
                )
                drawCircle(
                    color = orbColor.copy(alpha = if (listening) 0.30f else 0.14f),
                    radius = base * (0.78f + wave * 0.05f) + extra,
                    style = Stroke(width = base * 0.035f),
                )
                drawCircle(
                    color = VoiceColors.surface,
                    radius = base * 0.66f,
                )
                drawCircle(
                    color = orbColor.copy(alpha = 0.18f),
                    radius = base * 0.66f,
                    style = Stroke(width = base * 0.025f),
                )
            }
            MicGlyph(
                tint = when (state.phase) {
                    VoicePhase.IDLE -> VoiceColors.text
                    VoicePhase.THINKING -> VoiceColors.warning
                    else -> VoiceColors.accent
                },
                modifier = Modifier.size(if (compact) 78.dp else 96.dp),
            )
        }

        Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
        Text(
            phaseLabel(state.phase),
            color = VoiceColors.text,
            fontSize = if (compact) 22.sp else 26.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            lineHeight = if (compact) 30.sp else 34.sp,
        )
        Text(
            phaseHint(state.phase),
            color = VoiceColors.muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp, start = 8.dp, end = 8.dp),
        )

        Spacer(Modifier.height(if (compact) 10.dp else 18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VoiceButton(
                text = when (state.phase) {
                    VoicePhase.IDLE -> "ပြောရန် နှိပ်ပါ"
                    VoicePhase.LISTENING -> "ရပ်မည်"
                    VoicePhase.THINKING -> "ပယ်ဖျက်"
                    VoicePhase.SPEAKING -> "ရပ်မည်"
                },
                primary = true,
                onClick = onToggle,
            )
            VoiceButton(text = "ဆက်တင်", primary = false, onClick = onSettings)
        }
        if (!compact) {
            Spacer(Modifier.height(14.dp))
            Text(
                "အသံဖိုင် ဤစက်ထဲတွင်သာ လုပ်ဆောင်သည် (အော့ဖ်လိုင်း)",
                color = VoiceColors.muted.copy(alpha = 0.8f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MicGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.07f
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.37f, h * 0.14f),
            size = Size(w * 0.26f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.13f),
        )
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.31f),
            size = Size(w * 0.52f, h * 0.40f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.71f),
            end = Offset(w * 0.5f, h * 0.84f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.36f, h * 0.84f),
            end = Offset(w * 0.64f, h * 0.84f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ConversationPanel(
    state: VoiceUiState,
    engine: VoiceAssistantEngine,
    modifier: Modifier = Modifier,
    onSettings: () -> Unit,
) {
    Column(modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = VoiceColors.surface,
            border = BorderStroke(1.dp, VoiceColors.border),
        ) {
            if (state.messages.isEmpty()) {
                EmptyConversation(onExample = engine::submitText)
            } else {
                val listState = rememberLazyListState()
                LaunchedEffect(state.messages.size) {
                    if (state.messages.isNotEmpty()) listState.scrollToItem(state.messages.lastIndex)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.messages, key = { it.id }) { message -> MessageBubble(message) }
                }
            }
        }

        state.error?.let { error ->
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = VoiceColors.danger.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, VoiceColors.danger.copy(alpha = 0.5f)),
            ) {
                Text(
                    error,
                    color = VoiceColors.danger,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        if (!state.status.offlineReady) {
            Spacer(Modifier.height(10.dp))
            ModelCard(state, engine, onSettings)
        }
    }
}

@Composable
private fun EmptyConversation(onExample: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("ဥပမာ အမိန့်များ", color = VoiceColors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExampleChip("သီချင်း ဖွင့်ပါ", onExample, Modifier.weight(1f))
            ExampleChip("အသံ မြှင့်ပါ", onExample, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExampleChip("YouTube ဖွင့်ပါ", onExample, Modifier.weight(1f))
            ExampleChip("အချိန် ဘယ်လောက်လဲ", onExample, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "ခလုတ်ကို နှိပ်ပြီး မြန်မာလို ပြောပါ။ ပြောပြီးလျှင် အလိုအလျောက် ရပ်ပါမည်။",
            color = VoiceColors.muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}

@Composable
private fun ExampleChip(text: String, onClick: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.clickable { onClick(text) },
        shape = RoundedCornerShape(12.dp),
        color = VoiceColors.surfaceHigh,
        border = BorderStroke(1.dp, VoiceColors.border),
    ) {
        Text(
            text,
            color = VoiceColors.text,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun MessageBubble(message: VoiceMessage) {
    val user = message.role == VoiceRole.USER
    Column(horizontalAlignment = if (user) Alignment.End else Alignment.Start) {
        Text(
            if (user) "သင်" else "DiPlay",
            color = if (user) VoiceColors.muted else VoiceColors.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Surface(
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (user) 14.dp else 4.dp,
                bottomEnd = if (user) 4.dp else 14.dp,
            ),
            color = if (user) VoiceColors.userBubble else VoiceColors.surfaceHigh,
        ) {
            Text(
                message.text,
                color = VoiceColors.text,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun ModelCard(state: VoiceUiState, engine: VoiceAssistantEngine, onSettings: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = VoiceColors.surface,
        border = BorderStroke(1.dp, VoiceColors.border),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("အော့ဖ်လိုင်း မော်ဒယ်", color = VoiceColors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("၇၈ MB · တစ်ခါသာ ဒေါင်းလုဒ်လုပ်ရန်", color = VoiceColors.muted, fontSize = 12.sp)
                }
                if (state.download == null) {
                    SmallButton("ဒေါင်းလုဒ်") { engine.downloadModel() }
                } else {
                    SmallButton("ရပ်") { engine.cancelDownload() }
                }
            }
            state.download?.let { progress ->
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress.percent / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = VoiceColors.accent,
                    trackColor = VoiceColors.border,
                )
                Text(
                    if (progress.percent > 0) "${progress.percent}%" else "ချိတ်ဆက်နေသည်…",
                    color = VoiceColors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "အင်တာနက် မရှိဘဲ မြန်မာလို ပြောနိုင်ရန် ဤမော်ဒယ်ကို တစ်ခါ ဒေါင်းလုဒ်လုပ်ပါ။",
                color = VoiceColors.muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Text(
                "အွန်လိုင်း အသုံးပြုရန် ဆက်တင်ထဲမှာ API key ထည့်ပါ။",
                color = VoiceColors.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp).clickable { onSettings() },
            )
        }
    }
}

@Composable
private fun SettingsOverlay(
    state: VoiceUiState,
    engine: VoiceAssistantEngine,
    onClose: () -> Unit,
) {
    val initial = state.settings ?: return
    var draft by remember { mutableStateOf(initial) }

    Box(
        Modifier
            .fillMaxSize()
            .background(VoiceColors.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxHeight(0.94f)
                .widthIn(max = 640.dp)
                .fillMaxWidth(0.94f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(22.dp),
            color = VoiceColors.surface,
            border = BorderStroke(1.dp, VoiceColors.border),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("အသံ ဆက်တင်", color = VoiceColors.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        Text("Voice settings", color = VoiceColors.muted, fontSize = 12.sp)
                    }
                    SmallButton("ပိတ်") { onClose() }
                }
                Spacer(Modifier.height(18.dp))

                SectionLabel("မည်သည့်နည်းဖြင့် မှတ်မည်", "Recognition")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeButton("အလိုအလျောက်", RecognitionMode.AUTO, draft.mode, Modifier.weight(1f)) {
                        draft = draft.copy(mode = it)
                    }
                    ModeButton("အော့ဖ်လိုင်း", RecognitionMode.OFFLINE, draft.mode, Modifier.weight(1f)) {
                        draft = draft.copy(mode = it)
                    }
                    ModeButton("အွန်လိုင်း", RecognitionMode.ONLINE, draft.mode, Modifier.weight(1f)) {
                        draft = draft.copy(mode = it)
                    }
                }
                Text(
                    "အလိုအလျောက် — မော်ဒယ်ရှိလျှင် အော့ဖ်လိုင်း၊ မရှိလျှင် အွန်လိုင်း။",
                    color = VoiceColors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.height(14.dp))

                SettingSwitch(
                    title = "အဖြေများကို အသံဖြင့် ပြော",
                    subtitle = "Speak replies aloud",
                    checked = draft.speakReplies,
                ) { draft = draft.copy(speakReplies = it) }
                SettingSwitch(
                    title = "ဖွင့်သည်နှင့် နားထောင်စတင်",
                    subtitle = "Start listening when the screen opens",
                    checked = draft.autoListen,
                ) { draft = draft.copy(autoListen = it) }
                SettingSwitch(
                    title = "နားထောင်စဉ် သီချင်းကို ခေတ္တရပ်",
                    subtitle = "Pause CarPlay music while recording",
                    checked = draft.pauseMedia,
                ) { draft = draft.copy(pauseMedia = it) }
                SettingSwitch(
                    title = "မသိသော မေးခွန်းများကို အွန်လိုင်းဖြင့် ဖြေ",
                    subtitle = "Use the cloud model for open questions",
                    checked = draft.onlineChat,
                ) { draft = draft.copy(onlineChat = it) }
                SettingSwitch(
                    title = "မြန်မာ TTS မရှိလျှင် အွန်လိုင်း အသံ သုံး",
                    subtitle = "Cloud fallback if no device or downloaded Burmese voice is ready",
                    checked = draft.onlineTts,
                ) { draft = draft.copy(onlineTts = it) }

                Spacer(Modifier.height(16.dp))
                Divider()
                Spacer(Modifier.height(16.dp))

                SectionLabel("အော့ဖ်လိုင်း မော်ဒယ်", "Offline model")
                Text(
                    if (state.status.offlineReady) "အသင့်ရှိပါသည် (၇၈ MB)" else "မရှိသေးပါ (၇၈ MB ဒေါင်းလုဒ် လိုသည်)",
                    color = if (state.status.offlineReady) VoiceColors.accent else VoiceColors.warning,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                state.download?.let { progress ->
                    LinearProgressIndicator(
                        progress = { progress.percent / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = VoiceColors.accent,
                        trackColor = VoiceColors.border,
                    )
                    Text(
                        if (progress.percent > 0) "${progress.percent}%" else "ချိတ်ဆက်နေသည်…",
                        color = VoiceColors.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.download == null) {
                        VoiceButton(
                            if (state.status.offlineReady) "ပြန်ဒေါင်းလုဒ်" else "ဒေါင်းလုဒ်လုပ်မည်",
                            primary = !state.status.offlineReady,
                        ) { engine.downloadModel() }
                    } else {
                        VoiceButton("ဒေါင်းလုဒ် ရပ်မည်", primary = false) { engine.cancelDownload() }
                    }
                    if (state.status.offlineReady) {
                        VoiceButton("ဖျက်မည်", primary = false) { engine.deleteModel() }
                    }
                }
                Text(
                    "မော်ဒယ်ကို USB မှ တင်လိုလျှင် အော့ဖ်လိုင်း ဖိုင်ကို ဒေါင်းလုဒ်လုပ်ပြီး ဖုန်းမှ ကူးထည့်နိုင်သည်။",
                    color = VoiceColors.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )

                Spacer(Modifier.height(16.dp))
                Divider()
                Spacer(Modifier.height(16.dp))

                SectionLabel("အော့ဖ်လိုင်း မြန်မာ အသံ", "Offline Burmese TTS")
                Text(
                    if (state.status.offlineTtsReady) "အသင့်ရှိပါသည် (၁၁၄ MB)" else "မရှိသေးပါ (၁၁၄ MB ဒေါင်းလုဒ် လိုသည်)",
                    color = if (state.status.offlineTtsReady) VoiceColors.accent else VoiceColors.warning,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                state.ttsDownload?.let { progress ->
                    LinearProgressIndicator(
                        progress = { progress.percent / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = VoiceColors.accent,
                        trackColor = VoiceColors.border,
                    )
                    Text(
                        if (progress.percent > 0) "${progress.percent}%" else "ချိတ်ဆက်နေသည်…",
                        color = VoiceColors.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.ttsDownload == null) {
                        VoiceButton(
                            if (state.status.offlineTtsReady) "ပြန်ဒေါင်းလုဒ်" else "ဒေါင်းလုဒ်လုပ်မည်",
                            primary = !state.status.offlineTtsReady,
                        ) { engine.downloadTtsModel() }
                    } else {
                        VoiceButton("ဒေါင်းလုဒ် ရပ်မည်", primary = false) { engine.cancelTtsModelDownload() }
                    }
                    if (state.status.offlineTtsReady && state.ttsDownload == null) {
                        VoiceButton("ဖျက်မည်", primary = false) { engine.deleteTtsModel() }
                    }
                }
                Text(
                    "တစ်ကြိမ်ဒေါင်းလုဒ်ပြီးလျှင် အင်တာနက်မလိုဘဲ မြန်မာလို အသံထွက်နိုင်သည်။",
                    color = VoiceColors.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    "Meta MMS Burmese voice · ONNX export by Will Wade · CC-BY-NC 4.0 (noncommercial use)",
                    color = VoiceColors.muted.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
                state.error?.let { message ->
                    Text(message, color = VoiceColors.danger, fontSize = 12.sp)
                }

                Spacer(Modifier.height(16.dp))
                Divider()
                Spacer(Modifier.height(16.dp))

                SectionLabel("အွန်လိုင်း ဝန်ဆောင်မှု", "Online service (OpenAI-compatible)")
                Text(
                    "OpenAI, Groq သို့မဟုတ် သင့်ကိုယ်ပိုင် gateway ကို သုံးနိုင်သည်။ Key သည် ဤစက်၏ သီးသန့် storage တွင်သာ သိမ်းထားသည်။",
                    color = VoiceColors.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(10.dp))
                OnlineField("Base URL", draft.online.baseUrl) {
                    draft = draft.copy(online = draft.online.copy(baseUrl = it))
                }
                OnlineField("API key", draft.online.apiKey, password = true) {
                    draft = draft.copy(online = draft.online.copy(apiKey = it))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OnlineField("ASR model", draft.online.asrModel, Modifier.weight(1f)) {
                        draft = draft.copy(online = draft.online.copy(asrModel = it))
                    }
                    OnlineField("Chat model", draft.online.chatModel, Modifier.weight(1f)) {
                        draft = draft.copy(online = draft.online.copy(chatModel = it))
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    when {
                        state.status.burmeseTts == true -> "ဤစက်တွင် မြန်မာ TTS အသံ ရှိပါသည်။"
                        state.status.offlineTtsReady -> "ဒေါင်းလုဒ်လုပ်ထားသော အော့ဖ်လိုင်း မြန်မာအသံ အသင့်ရှိသည်။"
                        state.status.onlineReady && draft.onlineTts -> "အွန်လိုင်း မြန်မာအသံ အသင့်ရှိသည်။"
                        state.status.burmeseTts == false -> "မြန်မာ TTS အသံ မရှိပါ။ အော့ဖ်လိုင်းမော်ဒယ် ဒေါင်းလုဒ်လုပ်ပါ။"
                        else -> "TTS အသံ စစ်ဆေးနေသည်…"
                    },
                    color = if (state.status.burmeseTts == false && !state.status.offlineTtsReady) VoiceColors.warning else VoiceColors.muted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceButton("အသံ စမ်းသပ်", primary = false) { engine.testVoice() }
                    VoiceButton("သိမ်းဆည်း", primary = true) {
                        engine.saveSettings(draft)
                        onClose()
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Offline ASR: freococo/myanmar_asr · Apache-2.0 · Model by freococo, ONNX export by thura2.",
                    color = VoiceColors.muted.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                Text(
                    OfflineBurmeseTts.MODEL_CREDIT,
                    color = VoiceColors.muted.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(burmese: String, english: String) {
    Text(burmese, color = VoiceColors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Text(english, color = VoiceColors.muted, fontSize = 11.sp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = VoiceColors.text, fontSize = 14.sp, lineHeight = 20.sp)
            Text(subtitle, color = VoiceColors.muted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoiceColors.onAccent,
                checkedTrackColor = VoiceColors.accent,
                uncheckedThumbColor = VoiceColors.muted,
                uncheckedTrackColor = VoiceColors.surfaceHigh,
                uncheckedBorderColor = VoiceColors.border,
            ),
        )
    }
}

@Composable
private fun OnlineField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else KeyboardType.Uri,
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = VoiceColors.text,
            unfocusedTextColor = VoiceColors.text,
            focusedBorderColor = VoiceColors.accent,
            unfocusedBorderColor = VoiceColors.border,
            focusedLabelColor = VoiceColors.accent,
            unfocusedLabelColor = VoiceColors.muted,
            cursorColor = VoiceColors.accent,
        ),
    )
}

@Composable
private fun ModeButton(
    label: String,
    mode: RecognitionMode,
    selected: RecognitionMode,
    modifier: Modifier = Modifier,
    onSelect: (RecognitionMode) -> Unit,
) {
    val active = mode == selected
    Surface(
        modifier = modifier.clickable { onSelect(mode) },
        shape = RoundedCornerShape(12.dp),
        color = if (active) VoiceColors.accent else VoiceColors.surfaceHigh,
        border = BorderStroke(1.dp, if (active) VoiceColors.accent else VoiceColors.border),
    ) {
        Text(
            label,
            color = if (active) VoiceColors.onAccent else VoiceColors.text,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
        )
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(VoiceColors.border))
}

@Composable
private fun SmallButton(text: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = VoiceColors.surfaceHigh,
        border = BorderStroke(1.dp, VoiceColors.border),
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        ),
    ) {
        Text(
            text,
            color = VoiceColors.text,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun VoiceButton(text: String, primary: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (primary) VoiceColors.accent else VoiceColors.surfaceHigh,
        border = BorderStroke(1.dp, if (primary) VoiceColors.accent else VoiceColors.border),
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        ),
    ) {
        Text(
            text,
            color = if (primary) VoiceColors.onAccent else VoiceColors.text,
            fontSize = 15.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
        )
    }
}

private fun phaseLabel(phase: VoicePhase): String = when (phase) {
    VoicePhase.IDLE -> "ပြောရန် အသင့်ရှိပါသည်"
    VoicePhase.LISTENING -> "နားထောင်နေပါသည်…"
    VoicePhase.THINKING -> "ခေတ္တစောင့်ပါ…"
    VoicePhase.SPEAKING -> "ပြန်ပြောနေပါသည်…"
}

private fun phaseHint(phase: VoicePhase): String = when (phase) {
    VoicePhase.IDLE -> "Tap the orb and speak Burmese"
    VoicePhase.LISTENING -> "Speak now · stops automatically when you pause"
    VoicePhase.THINKING -> "Recognising and running your request"
    VoicePhase.SPEAKING -> "Playing the answer"
}
