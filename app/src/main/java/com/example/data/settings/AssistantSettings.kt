package com.example.data.settings

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.EyeAmber
import com.example.ui.theme.EyeIceBlue
import com.example.ui.theme.EyeLavender
import com.example.ui.theme.EyeSafeWhite
import com.example.ui.theme.EyeSoftMint
import com.example.ui.theme.EyeWarmCream

enum class SpeechFormality(val label: String, val promptDesc: String) {
    CASUAL("반말", "친근하고 자연스러운 반말(해체)"),
    POLITE("존댓말", "부드럽고 예의 바른 존댓말(해요체)")
}

enum class AssistantPersonality(val label: String, val promptDesc: String) {
    FRIENDLY("다정한", "따뜻하고 다정하며 사용자를 잘 챙기는 성격"),
    PLAYFUL("유쾌한", "밝고 재치 있으며 살짝 장난기 있는 성격"),
    CALM("차분한", "안정적이고 침착하며 군더더기 없는 성격"),
    CHIC("시크한", "쿨하고 간결하지만 은근히 챙겨주는 성격")
}

enum class EyeColorPreset(val label: String, val color: Color) {
    SAFE_WHITE("화이트", EyeSafeWhite),
    WARM_CREAM("웜 크림", EyeWarmCream),
    ICE_BLUE("아이스 블루", EyeIceBlue),
    SOFT_MINT("소프트 민트", EyeSoftMint),
    LAVENDER("라벤더", EyeLavender),
    AMBER("앰버 골드", EyeAmber)
}

enum class EyeStyle(val label: String) {
    DOT("동그란 점눈"),
    CAPSULE("부드러운 알약눈"),
    SPARKLE("반짝이 눈"),
    PIXEL("픽셀 도트 눈")
}

enum class SoundTone(val label: String, val pitchMultiplier: Float) {
    HIGH("높음", 1.15f),
    NORMAL("보통", 1.0f),
    LOW("낮음", 0.86f)
}

enum class ExpressionIntensityLevel(val label: String, val scale: Float) {
    CALM("차분", 0.62f),
    NORMAL("보통", 0.82f),
    RICH("풍부", 1.0f)
}

enum class IdleLivenessLevel(val label: String, val intervalMultiplier: Float) {
    QUIET("적게", 1.45f),
    NORMAL("보통", 1.0f),
    ACTIVE("활발", 0.70f)
}

enum class EyeContactLevel(val label: String, val gazeDurationMultiplier: Float) {
    LOW("적게", 0.68f),
    NORMAL("보통", 1.0f),
    HIGH("많이", 1.35f)
}

data class AssistantSettings(
    val onboardingCompleted: Boolean = false,
    val assistantName: String = "coten",
    val wakeWord: String = "코튼아",
    val userTitle: String = "주인님",
    val continuousMicStandby: Boolean = false,
    val speechFormality: SpeechFormality = SpeechFormality.POLITE,
    val personality: AssistantPersonality = AssistantPersonality.FRIENDLY,
    val eyeColorPreset: EyeColorPreset = EyeColorPreset.SAFE_WHITE,
    val eyeSizeScale: Float = 1.0f,
    val eyeSpacingScale: Float = 1.0f,
    val eyeStyle: EyeStyle = EyeStyle.DOT,
    val expressionIntensity: ExpressionIntensityLevel = ExpressionIntensityLevel.NORMAL,
    val idleLiveness: IdleLivenessLevel = IdleLivenessLevel.NORMAL,
    val eyeContactLevel: EyeContactLevel = EyeContactLevel.NORMAL,
    val soundEffectsEnabled: Boolean = true,
    val soundTone: SoundTone = SoundTone.NORMAL,
    val soundVolume: Float = 0.42f,
    val timerTickEnabled: Boolean = true,
    val timerTickVolume: Float = 0.35f,
    val weatherUseAutoLocation: Boolean = true,
    val weatherManualCity: String = "서울",
    val weatherManualLat: Double = 37.5665,
    val weatherManualLon: Double = 126.9780,
    val defaultCalendarId: Long = -1L,
    val defaultCalendarName: String = "기본 캘린더"
)
