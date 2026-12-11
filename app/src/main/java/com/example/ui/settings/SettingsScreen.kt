package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.calendar.DeviceCalendarInfo
import com.example.data.settings.AssistantPersonality
import com.example.data.settings.AssistantSettings
import com.example.data.settings.EyeColorPreset
import com.example.data.settings.EyeContactLevel
import com.example.data.settings.EyeStyle
import com.example.data.settings.ExpressionIntensityLevel
import com.example.data.settings.IdleLivenessLevel
import com.example.data.settings.SoundTone
import com.example.data.settings.SpeechFormality
import com.example.data.weather.CityOption
import com.example.data.weather.WeatherRepository
import com.example.state.SampleDialogueItem
import com.example.ui.common.CutoutSafeInfo
import com.example.ui.theme.AssistantBlueAccent
import com.example.ui.theme.SurfaceCardDark
import com.example.ui.theme.SurfaceElevatedDark
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.TrueBlack
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AssistantSettings,
    availableCalendars: List<DeviceCalendarInfo>,
    wakeStandbyNote: String,
    isSampleTestMode: Boolean,
    sampleDialogues: List<SampleDialogueItem>,
    cutoutInfo: CutoutSafeInfo,
    weatherRepository: WeatherRepository,
    onUpdateSettings: ((AssistantSettings) -> AssistantSettings) -> Unit,
    onRefreshCalendars: () -> Unit,
    onPermissionsUpdated: () -> Unit,
    onPreviewHumming: () -> Unit,
    onTriggerSample: (SampleDialogueItem) -> Unit,
    onBackToEyes: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var citySearchQuery by remember { mutableStateOf("") }
    var cityResults by remember { mutableStateOf(WeatherRepository.presetKoreanCities) }
    var permissionRefreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefreshTick++
                onPermissionsUpdated()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun isGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    val micGranted = remember(permissionRefreshTick) { isGranted(Manifest.permission.RECORD_AUDIO) }
    val calendarGranted = remember(permissionRefreshTick) {
        isGranted(Manifest.permission.READ_CALENDAR) && isGranted(Manifest.permission.WRITE_CALENDAR)
    }
    val locationGranted = remember(permissionRefreshTick) { isGranted(Manifest.permission.ACCESS_COARSE_LOCATION) }
    val notificationsGranted = remember(permissionRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    val openAppPermissionSettings = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionRefreshTick++
        if (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            onUpdateSettings { it.copy(weatherUseAutoLocation = true) }
        }
        onPermissionsUpdated()
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        permissionRefreshTick++
        if (granted.values.all { it }) {
            onRefreshCalendars()
        }
        onPermissionsUpdated()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshTick++
        onUpdateSettings { it.copy(weatherUseAutoLocation = granted) }
        onPermissionsUpdated()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        permissionRefreshTick++
        onPermissionsUpdated()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        permissionRefreshTick++
        onPermissionsUpdated()
    }

    val accentColor = AssistantBlueAccent
    val cardColor = SurfaceCardDark
    val textColor = Color.White
    val subTextColor = TextSecondaryDark

    val borderlessFieldColors = TextFieldDefaults.colors(
        focusedContainerColor = SurfaceElevatedDark,
        unfocusedContainerColor = SurfaceElevatedDark,
        disabledContainerColor = SurfaceElevatedDark,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = Color.White.copy(alpha = 0.72f),
        unfocusedLabelColor = TextSecondaryDark,
        cursorColor = Color.White
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TrueBlack)
            .padding(cutoutInfo.safePadding)
            .padding(horizontal = 28.dp, vertical = 18.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBackToEyes,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "눈 화면으로 돌아가기",
                        tint = textColor
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "비서 설정",
                    style = MaterialTheme.typography.headlineMedium,
                    color = textColor,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = onSignOut,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceElevatedDark,
                    contentColor = Color(0xFFFF7A7A)
                ),
                modifier = Modifier.testTag("settings_logout_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    tint = Color(0xFFFF7A7A),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("로그아웃", color = Color(0xFFFF7A7A))
            }
        }

        // Emulation sample dialogues (only shown in Sample Test Mode)
        if (isSampleTestMode) {
            SettingsSectionCard(
                title = "에뮬레이션 샘플 대사",
                icon = Icons.Rounded.PlayArrow,
                cardColor = cardColor,
                textColor = textColor,
                accentColor = accentColor
            ) {
                Text(
                    text = "마이크 입력이 어려운 에뮬레이터 환경에서 다양한 감정, 우측 상단 축소 연출, 시계·날씨·타이머 기능을 바로 시험해 볼 수 있습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = subTextColor
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sampleDialogues.forEach { sample ->
                        Button(
                            onClick = {
                                onBackToEyes()
                                onTriggerSample(sample)
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SurfaceElevatedDark,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("settings_sample_${sample.id}")
                        ) {
                            Text("${sample.label} · ${sample.userPrompt}")
                        }
                    }
                }
            }
        }

        // 0. App Permissions Management
        SettingsSectionCard(
            title = "앱 권한 관리",
            icon = Icons.Rounded.Security,
            cardColor = cardColor,
            textColor = textColor,
            accentColor = accentColor
        ) {
            Text(
                text = "음성 대화, 일정 관리, 날씨, 타이머 알림을 위해 필요한 권한을 바로 허용하거나 시스템 설정에서 변경할 수 있습니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = subTextColor
            )

            PermissionStatusRow(
                icon = Icons.Rounded.Mic,
                title = "마이크",
                description = "음성 인식 및 앱 실행 중 상시 듣기",
                granted = micGranted,
                accentColor = accentColor,
                textColor = textColor,
                subTextColor = subTextColor,
                onRequest = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onOpenSystemSettings = openAppPermissionSettings
            )
            PermissionStatusRow(
                icon = Icons.Rounded.CalendarMonth,
                title = "캘린더",
                description = "일정 조회 및 새 일정 등록",
                granted = calendarGranted,
                accentColor = accentColor,
                textColor = textColor,
                subTextColor = subTextColor,
                onRequest = {
                    calendarPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_CALENDAR,
                            Manifest.permission.WRITE_CALENDAR
                        )
                    )
                },
                onOpenSystemSettings = openAppPermissionSettings
            )
            PermissionStatusRow(
                icon = Icons.Rounded.LocationOn,
                title = "위치",
                description = "현재 위치 기반 날씨 조회",
                granted = locationGranted,
                accentColor = accentColor,
                textColor = textColor,
                subTextColor = subTextColor,
                onRequest = { locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                onOpenSystemSettings = openAppPermissionSettings
            )
            PermissionStatusRow(
                icon = Icons.Rounded.Notifications,
                title = "알림",
                description = "타이머 진행 및 완료 알림",
                granted = notificationsGranted,
                accentColor = accentColor,
                textColor = textColor,
                subTextColor = subTextColor,
                onRequest = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onOpenSystemSettings = openAppPermissionSettings
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!micGranted || !calendarGranted || !locationGranted || !notificationsGranted) {
                    Button(
                        onClick = {
                            val missing = buildList {
                                if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
                                if (!calendarGranted) {
                                    add(Manifest.permission.READ_CALENDAR)
                                    add(Manifest.permission.WRITE_CALENDAR)
                                }
                                if (!locationGranted) add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                            if (missing.isNotEmpty()) {
                                multiPermissionLauncher.launch(missing.toTypedArray())
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("settings_grant_all_permissions_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TrueBlack)
                    ) {
                        Text("미허용 권한 한 번에 요청", fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = openAppPermissionSettings,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceElevatedDark,
                        contentColor = textColor
                    ),
                    modifier = Modifier.testTag("settings_open_app_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("시스템 앱 설정 열기", color = textColor)
                }
            }
        }

        // 1. Eye Appearance
        SettingsSectionCard(
            title = "눈 모양 & 스타일",
            icon = Icons.Rounded.Palette,
            cardColor = cardColor,
            textColor = textColor,
            accentColor = accentColor
        ) {
            Text("눈 색상", style = MaterialTheme.typography.labelLarge, color = subTextColor)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EyeColorPreset.entries.forEach { preset ->
                    val selected = settings.eyeColorPreset == preset
                    Box(
                        modifier = Modifier
                            .size(if (selected) 40.dp else 34.dp)
                            .clip(CircleShape)
                            .background(preset.color)
                            .clickable {
                                onUpdateSettings { it.copy(eyeColorPreset = preset) }
                            },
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

            Text("눈 스타일", style = MaterialTheme.typography.labelLarge, color = subTextColor)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EyeStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.eyeStyle == style,
                        onClick = { onUpdateSettings { it.copy(eyeStyle = style) } },
                        label = { Text(style.label) },
                        border = null,
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
            }

            Text(
                text = "눈 크기 (${(settings.eyeSizeScale * 100).toInt()}%)",
                style = MaterialTheme.typography.bodyMedium,
                color = subTextColor
            )
            Slider(
                value = settings.eyeSizeScale,
                onValueChange = { v -> onUpdateSettings { it.copy(eyeSizeScale = v) } },
                valueRange = 0.7f..1.4f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accentColor)
            )

            Text(
                text = "눈 간격 (${(settings.eyeSpacingScale * 100).toInt()}%)",
                style = MaterialTheme.typography.bodyMedium,
                color = subTextColor
            )
            Slider(
                value = settings.eyeSpacingScale,
                onValueChange = { v -> onUpdateSettings { it.copy(eyeSpacingScale = v) } },
                valueRange = 0.7f..1.5f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accentColor)
            )

            Text("표정 강도", style = MaterialTheme.typography.labelLarge, color = subTextColor)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpressionIntensityLevel.entries.forEach { level ->
                    FilterChip(
                        selected = settings.expressionIntensity == level,
                        onClick = { onUpdateSettings { it.copy(expressionIntensity = level) } },
                        label = { Text(level.label) },
                        border = null,
                        shape = CircleShape,
                        modifier = Modifier.testTag("settings_expression_${level.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
            }

            Text("활발함 · 대기 중 움직임", style = MaterialTheme.typography.labelLarge, color = subTextColor)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IdleLivenessLevel.entries.forEach { level ->
                    FilterChip(
                        selected = settings.idleLiveness == level,
                        onClick = { onUpdateSettings { it.copy(idleLiveness = level) } },
                        label = { Text(level.label) },
                        border = null,
                        shape = CircleShape,
                        modifier = Modifier.testTag("settings_liveness_${level.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
            }

            Text("시선 접촉", style = MaterialTheme.typography.labelLarge, color = subTextColor)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EyeContactLevel.entries.forEach { level ->
                    FilterChip(
                        selected = settings.eyeContactLevel == level,
                        onClick = { onUpdateSettings { it.copy(eyeContactLevel = level) } },
                        label = { Text(level.label) },
                        border = null,
                        shape = CircleShape,
                        modifier = Modifier.testTag("settings_eye_contact_${level.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
            }
        }

        // 2. Persona & Wake Word
        SettingsSectionCard(
            title = "비서 이름 · 호칭 · 호출어 · 말투",
            icon = Icons.Rounded.RecordVoiceOver,
            cardColor = cardColor,
            textColor = textColor,
            accentColor = accentColor
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    value = settings.assistantName,
                    onValueChange = { v -> onUpdateSettings { it.copy(assistantName = v) } },
                    label = { Text("비서 이름") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    colors = borderlessFieldColors
                )
                TextField(
                    value = settings.wakeWord,
                    onValueChange = { v -> onUpdateSettings { it.copy(wakeWord = v) } },
                    label = { Text("호출어") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    colors = borderlessFieldColors
                )
            }

            TextField(
                value = settings.userTitle,
                onValueChange = { v -> onUpdateSettings { it.copy(userTitle = v) } },
                label = { Text("내 호칭 (비서가 나를 부르는 호칭)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = borderlessFieldColors
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("상시 음성 감지 (켜면 부르지 않아도 말소리에 반응 · 기본 꺼짐)", color = textColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.continuousMicStandby,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(continuousMicStandby = on) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeechFormality.entries.forEach { f ->
                    FilterChip(
                        selected = settings.speechFormality == f,
                        onClick = { onUpdateSettings { it.copy(speechFormality = f) } },
                        label = { Text(f.label) },
                        border = null,
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
                AssistantPersonality.entries.forEach { p ->
                    FilterChip(
                        selected = settings.personality == p,
                        onClick = { onUpdateSettings { it.copy(personality = p) } },
                        label = { Text(p.label) },
                        border = null,
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
            }

            Text(
                text = "듣기 상태: $wakeStandbyNote",
                style = MaterialTheme.typography.bodyMedium,
                color = subTextColor
            )
        }

        // 3. Humming Sound Effects & Timer Tick Sound
        SettingsSectionCard(
            title = "홍홍홍고 허밍 효과음 & 타이머 초침 소리",
            icon = Icons.Rounded.MusicNote,
            cardColor = cardColor,
            textColor = textColor,
            accentColor = accentColor
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("홍홍홍고 허밍 효과음 (음성 대신 효과음만 재생)", color = textColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.soundEffectsEnabled,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(soundEffectsEnabled = on) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SoundTone.entries.forEach { t ->
                    FilterChip(
                        selected = settings.soundTone == t,
                        onClick = { onUpdateSettings { it.copy(soundTone = t) } },
                        label = { Text("톤: ${t.label}") },
                        border = null,
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
                Button(
                    onClick = onPreviewHumming,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceElevatedDark,
                        contentColor = textColor
                    )
                ) {
                    Text("미리 듣기")
                }
            }

            Text("효과음 볼륨 (${(settings.soundVolume * 100).toInt()}%)", color = subTextColor)
            Slider(
                value = settings.soundVolume,
                onValueChange = { v -> onUpdateSettings { it.copy(soundVolume = v) } },
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accentColor)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("타이머 초침 소리", color = textColor)
                }
                Switch(
                    checked = settings.timerTickEnabled,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(timerTickEnabled = on) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                )
            }

            Text("초침 볼륨 (${(settings.timerTickVolume * 100).toInt()}%)", color = subTextColor)
            Slider(
                value = settings.timerTickVolume,
                onValueChange = { v -> onUpdateSettings { it.copy(timerTickVolume = v) } },
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accentColor)
            )
        }

        // 4. Weather Location
        SettingsSectionCard(
            title = "날씨 지역 설정",
            icon = Icons.Rounded.LocationOn,
            cardColor = cardColor,
            textColor = textColor,
            accentColor = accentColor
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("현재 위치 자동 사용", color = textColor)
                Switch(
                    checked = settings.weatherUseAutoLocation,
                    onCheckedChange = { on ->
                        if (on) {
                            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        } else {
                            onUpdateSettings { it.copy(weatherUseAutoLocation = false) }
                        }
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                )
            }

            Text(
                text = "선택된 기본 지역: ${settings.weatherManualCity}",
                color = subTextColor
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = citySearchQuery,
                    onValueChange = { citySearchQuery = it },
                    label = { Text("도시 검색 (예: 부산, 도쿄)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    colors = borderlessFieldColors
                )
                Button(
                    onClick = {
                        scope.launch {
                            cityResults = weatherRepository.searchCities(citySearchQuery)
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TrueBlack)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "검색")
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cityResults.forEach { city: CityOption ->
                    FilterChip(
                        selected = !settings.weatherUseAutoLocation && settings.weatherManualCity == city.name,
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    weatherUseAutoLocation = false,
                                    weatherManualCity = city.name,
                                    weatherManualLat = city.latitude,
                                    weatherManualLon = city.longitude
                                )
                            }
                        },
                        label = { Text(city.name) },
                        border = null,
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.White,
                            selectedLabelColor = TrueBlack,
                            containerColor = SurfaceElevatedDark,
                            labelColor = Color.White
                        )
                    )
                }
            }
        }

        // 5. Default Calendar Selection
        SettingsSectionCard(
            title = "기본 캘린더 선택",
            icon = Icons.Rounded.CalendarMonth,
            cardColor = cardColor,
            textColor = textColor,
            accentColor = accentColor
        ) {
            if (availableCalendars.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "기기 캘린더를 불러오려면 권한이 필요합니다.",
                        color = subTextColor,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            calendarPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.READ_CALENDAR,
                                    Manifest.permission.WRITE_CALENDAR
                                )
                            )
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TrueBlack)
                    ) {
                        Text("캘린더 권한 허용", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableCalendars.forEach { cal ->
                        FilterChip(
                            selected = settings.defaultCalendarId == cal.id,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        defaultCalendarId = cal.id,
                                        defaultCalendarName = cal.displayName
                                    )
                                }
                            },
                            label = { Text("${cal.displayName} (${cal.accountName})") },
                            border = null,
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = TrueBlack,
                                containerColor = SurfaceElevatedDark,
                                labelColor = Color.White
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    cardColor: Color,
    textColor: Color,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = cardColor
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = textColor,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    accentColor: Color,
    textColor: Color,
    subTextColor: Color,
    onRequest: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceElevatedDark
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) accentColor else subTextColor,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = textColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = subTextColor
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (granted) {
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.18f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "허용됨",
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "허용됨",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onRequest,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TrueBlack)
                    ) {
                        Text("권한 허용", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onOpenSystemSettings,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceCardDark,
                            contentColor = textColor
                        )
                    ) {
                        Text("설정")
                    }
                }
            }
        }
    }
}
