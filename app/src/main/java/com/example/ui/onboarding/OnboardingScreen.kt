package com.example.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.settings.AssistantPersonality
import com.example.data.settings.AssistantSettings
import com.example.data.settings.EyeColorPreset
import com.example.data.settings.EyeStyle
import com.example.data.settings.SpeechFormality
import com.example.ui.eyes.EyeCanvas
import com.example.ui.eyes.EyeEmotion
import com.example.ui.eyes.EyeMachineState
import com.example.ui.theme.TrueBlack

private val CharcoalPillFill = Color(0xFF151515)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialSettings: AssistantSettings,
    onComplete: (AssistantSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember(initialSettings) { mutableStateOf(initialSettings.assistantName) }
    var wakeWord by remember(initialSettings) { mutableStateOf(initialSettings.wakeWord) }
    var userTitle by remember(initialSettings) { mutableStateOf(initialSettings.userTitle) }
    var formality by remember(initialSettings) { mutableStateOf(initialSettings.speechFormality) }
    var personality by remember(initialSettings) { mutableStateOf(initialSettings.personality) }
    var eyeColor by remember(initialSettings) { mutableStateOf(initialSettings.eyeColorPreset) }

    val finishAction = {
        onComplete(
            initialSettings.copy(
                onboardingCompleted = true,
                assistantName = name.trim().ifBlank { "coten" },
                wakeWord = wakeWord.trim().ifBlank { "코튼아" },
                userTitle = userTitle.trim().ifBlank { "주인님" },
                speechFormality = formality,
                personality = personality,
                eyeColorPreset = eyeColor
            )
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        finishAction()
    }

    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = CharcoalPillFill,
        unfocusedContainerColor = CharcoalPillFill,
        disabledContainerColor = CharcoalPillFill,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = Color.White.copy(alpha = 0.72f),
        unfocusedLabelColor = Color.White.copy(alpha = 0.56f),
        cursorColor = Color.White
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TrueBlack)
            .padding(horizontal = 36.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 820.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left borderless live preview on TrueBlack
            Column(
                modifier = Modifier
                    .weight(0.36f)
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 180.dp, height = 112.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EyeCanvas(
                        emotion = EyeEmotion.NEUTRAL,
                        machineState = EyeMachineState.IDLE,
                        eyeStyle = EyeStyle.DOT,
                        eyeColor = eyeColor.color,
                        eyeSizeScale = 0.92f,
                        eyeSpacingScale = 1.0f
                    )
                }

                Text(
                    text = name.ifBlank { "coten" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "호칭: ${userTitle.ifBlank { "주인님" }} · \"${wakeWord.ifBlank { "코튼아" }}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f)
                )
                Text(
                    text = "${formality.label} · ${personality.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.55f)
                )
            }

            // Right borderless White & TrueBlack form
            Column(
                modifier = Modifier
                    .weight(0.64f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("비서 이름") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("onboarding_name_input")
                    )
                    TextField(
                        value = wakeWord,
                        onValueChange = { wakeWord = it },
                        label = { Text("호출어") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("onboarding_wakeword_input")
                    )
                }

                TextField(
                    value = userTitle,
                    onValueChange = { userTitle = it },
                    label = { Text("내 호칭 (비서가 나를 부르는 호칭)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_user_title_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("주인님", "친구", "선배", "사장님", "님").forEach { presetTitle ->
                        MonochromeChip(
                            label = presetTitle,
                            selected = userTitle == presetTitle,
                            onClick = { userTitle = presetTitle }
                        )
                    }
                }

                Text(
                    text = "답변 텍스트 말투 및 성격 (음성은 홍홍홍고 효과음으로만 반응)",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.7f)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpeechFormality.entries.forEach { item ->
                        MonochromeChip(
                            label = item.label,
                            selected = formality == item,
                            onClick = { formality = item }
                        )
                    }
                    AssistantPersonality.entries.forEach { item ->
                        MonochromeChip(
                            label = item.label,
                            selected = personality == item,
                            onClick = { personality = item }
                        )
                    }
                }

                Text(
                    text = "눈 색상",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.7f)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EyeColorPreset.entries.forEach { preset ->
                        val selected = eyeColor == preset
                        Box(
                            modifier = Modifier
                                .size(if (selected) 40.dp else 34.dp)
                                .clip(CircleShape)
                                .background(preset.color)
                                .clickable { eyeColor = preset },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = preset.label,
                                    tint = TrueBlack,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        val needed = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            add(Manifest.permission.READ_CALENDAR)
                            add(Manifest.permission.WRITE_CALENDAR)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        permissionsLauncher.launch(needed.toTypedArray())
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_complete_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = TrueBlack
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "마이크·캘린더·위치·알림 권한 허용 후 시작하기",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MonochromeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) Color.White else CharcoalPillFill
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) TrueBlack else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}
