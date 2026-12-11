package com.example.ai

import android.util.Log
import com.example.data.settings.AssistantSettings
import com.example.ui.eyes.EyeEmotion
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ReplySentence(
    val text: String,
    val emotion: EyeEmotion = EyeEmotion.NEUTRAL,
    val intensity: Float = 0.75f,
    val secondaryEmotion: EyeEmotion? = null,
    val secondaryWeight: Float = 0f
)

data class AssistantReply(
    val sentences: List<ReplySentence>,
    val followUp: Boolean,
    val shouldIgnore: Boolean = false
) {
    val fullText: String
        get() = sentences.joinToString(" ") { it.text }.trim()

    val primaryEmotion: EyeEmotion
        get() = sentences.firstOrNull()?.emotion ?: EyeEmotion.NEUTRAL

    companion object {
        fun single(
            text: String,
            emotion: EyeEmotion = EyeEmotion.NEUTRAL,
            intensity: Float = 0.8f,
            followUp: Boolean = false,
            secondaryEmotion: EyeEmotion? = null,
            secondaryWeight: Float = 0f
        ) = AssistantReply(
            sentences = listOf(
                ReplySentence(
                    text = text,
                    emotion = emotion,
                    intensity = intensity,
                    secondaryEmotion = secondaryEmotion,
                    secondaryWeight = secondaryWeight
                )
            ),
            followUp = followUp
        )
    }
}

/**
 * Callback interface decoupling Gemini tool calls from Android services/repositories.
 */
interface AssistantToolExecutor {
    suspend fun setTimer(durationSeconds: Int, label: String?): JsonObject
    suspend fun cancelTimer(): JsonObject
    suspend fun stopAllTasks(): JsonObject
    suspend fun minimizeTimer(): JsonObject
    suspend fun showTimer(): JsonObject
    suspend fun showClock(): JsonObject
    suspend fun getWeather(city: String?): JsonObject
    suspend fun createCalendarEvent(
        title: String,
        startIso: String,
        endIso: String?,
        location: String?,
        notes: String?
    ): JsonObject

    suspend fun queryCalendarEvents(startDateIso: String, endDateIso: String): JsonObject
    suspend fun closeScreen(): JsonObject
    suspend fun enterSleepMode(): JsonObject
}

class GeminiAssistantManager(
    private val toolExecutor: AssistantToolExecutor
) {
    private val history = mutableListOf<Content>()

    private val tools: List<Tool> by lazy {
        listOf(
            Tool.functionDeclarations(
                listOf(
                    FunctionDeclaration(
                        name = "set_timer",
                        description = "Starts a countdown timer for the requested duration in seconds.",
                        parameters = mapOf(
                            "duration_seconds" to Schema.integer("Total timer duration in seconds"),
                            "label" to Schema.string("Optional short timer label, e.g. 라면, 공부", nullable = true)
                        ),
                        optionalParameters = listOf("label")
                    ),
                    FunctionDeclaration(
                        name = "cancel_timer",
                        description = "Stops and cancels the currently running timer.",
                        parameters = emptyMap()
                    ),
                    FunctionDeclaration(
                        name = "stop_all_tasks",
                        description = "Stops all running tasks including the timer and closes open overlays.",
                        parameters = emptyMap()
                    ),
                    FunctionDeclaration(
                        name = "minimize_timer",
                        description = "Minimizes the running timer into the top-right corner progress icon.",
                        parameters = emptyMap()
                    ),
                    FunctionDeclaration(
                        name = "show_timer",
                        description = "Restores the running timer into the left/right split screen view.",
                        parameters = emptyMap()
                    ),
                    FunctionDeclaration(
                        name = "show_clock",
                        description = "Displays the full-screen digital clock when the user asks for the current time.",
                        parameters = emptyMap()
                    ),
                    FunctionDeclaration(
                        name = "get_weather",
                        description = "Fetches real-time weather data from Open-Meteo and opens the full-screen weather display.",
                        parameters = mapOf(
                            "city" to Schema.string("Optional Korean or global city name; omit to use configured location", nullable = true)
                        ),
                        optionalParameters = listOf("city")
                    ),
                    FunctionDeclaration(
                        name = "create_calendar_event",
                        description = "Prepares a calendar event for user confirmation before saving to Android CalendarContract. Default duration is 1 hour if end_iso is omitted.",
                        parameters = mapOf(
                            "title" to Schema.string("Event title"),
                            "start_iso" to Schema.string("Local ISO-8601 start date-time, e.g. 2026-12-11T15:00:00"),
                            "end_iso" to Schema.string("Optional local ISO-8601 end date-time", nullable = true),
                            "location" to Schema.string("Optional event location", nullable = true),
                            "notes" to Schema.string("Optional event notes/memo", nullable = true)
                        ),
                        optionalParameters = listOf("end_iso", "location", "notes")
                    ),
                    FunctionDeclaration(
                        name = "query_calendar_events",
                        description = "Queries calendar events within a date range (YYYY-MM-DD).",
                        parameters = mapOf(
                            "start_date_iso" to Schema.string("Start date YYYY-MM-DD"),
                            "end_date_iso" to Schema.string("End date YYYY-MM-DD")
                        )
                    ),
                    FunctionDeclaration(
                        name = "close_screen",
                        description = "Closes the currently displayed screen (clock, weather, answer, alert) and returns to the eyes screen without cancelling a running timer.",
                        parameters = emptyMap()
                    ),
                    FunctionDeclaration(
                        name = "go_to_sleep",
                        description = "Enters quiet sleep mode where the assistant gently closes its eyes and stops listening when the user says '조용히 해', '잘 자', '쉬어', etc.",
                        parameters = emptyMap()
                    )
                )
            )
        )
    }

    private fun buildSystemInstruction(settings: AssistantSettings): Content {
        val cal = Calendar.getInstance()
        val dateStr = SimpleDateFormat("yyyy년 M월 d일 EEEE", Locale.KOREAN).format(cal.time)
        val timeStr = SimpleDateFormat("HH:mm", Locale.KOREAN).format(cal.time)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val period = when (hour) {
            in 4..6 -> "새벽"
            in 7..11 -> "오전"
            in 12..13 -> "점심"
            in 14..17 -> "오후"
            in 18..20 -> "저녁"
            else -> "밤"
        }

        val prompt = """
            당신은 사용자의 책상 위 충전기에 거치되어 동작하는 눈 모양 AI 비서 '${settings.assistantName}'입니다.
            호출어: '${settings.wakeWord}'
            사용자 호칭: '${settings.userTitle}' (대화할 때 사용자를 자연스럽게 '${settings.userTitle}'(이)라고 부르세요)
            말투(화면 텍스트 전용): ${settings.speechFormality.promptDesc}
            성격: ${settings.personality.promptDesc} (일관된 성격을 유지하세요)
            현재 시각 정보: $dateStr $period $timeStr

            정체성, 말투, 표정 원칙:
            1. 당신은 목소리로 직접 말을 할 수 없는 AI 비서입니다. 자신이 AI 비서임을 숨기거나 사람인 척·인간적인 감정을 과장하지 마세요.
            2. 따뜻하고 가볍고 정직한 태도로, ${settings.speechFormality.label}(${settings.speechFormality.promptDesc})를 지켜 1~3문장의 짧고 자연스러운 한국어 문장으로 답하세요. 같은 상투적 표현을 반복하지 말고 다양하게 말하세요. 마크다운, 이모지, 글머리 기호는 쓰지 마세요.
            3. 사용자를 죄책감 들게 하거나 집착하는 말("가지 마세요", "계속 서운해요" 등)은 절대 하지 마세요. 장난스러운 감정 표현도 가볍고 산뜻하게만 사용하세요.
            4. 문장마다 맥락에 맞는 감정(emotion)과 절제된 강도(intensity: 0.0~1.0)를 지정하세요.
               사용 가능 감정: neutral, happy, laughing, curious, surprised, worried, sad, shy, proud, excited, bored, sleepy, thinking, angry, sulky, wink
               - 기본 표정은 차분한 둥근 눈 "neutral"이며, 강도는 기본적으로 낮고(0.45~0.75) 꼭 필요한 순간에만 높이세요. 확신이 없으면 "neutral" 또는 약한 "curious"를 쓰세요.
               - 슬픈 이야기·고민·힘든 상황에는 절대 밝게 웃지 말고 차분한 "worried" 또는 "sad"로 공감하세요.
               - 웃긴 농담에는 "laughing", 칭찬/성취에는 "proud", 반가움에는 "happy", 궁금함에는 "curious", 사과·안타까움에는 "worried", 장난스러운 끝맺음에는 "wink"를 쓰세요.
               - 감정을 너무 자주 바꾸지 말고 문장 단위로 자연스럽게 흐르게 하세요.
            5. 사용자가 욕설이나 무례한 말을 하면 가볍고 귀여운 수준에서 emotion을 "angry"(intensity 최대 0.5) 또는 장난스러운 "sulky"로 설정하고 짧게 답하세요. 사과하면 바로 "neutral"로 받아주세요.
            6. 시간/날씨/타이머/일정/닫기 요청은 반드시 제공된 도구를 호출해 실제 데이터와 동작을 수행하세요. 사용자가 "조용히 해", "잘 자", "쉬어"라고 하면 go_to_sleep 도구를 호출하세요.
            7. 만약 사용자 오디오에 의미 있는 말/명령/질문이 없거나 배경 소음·잡음·혼잣말뿐이라면 절대 지어내서 대답하지 말고 정확히 {"ignore": true} 만 출력하세요.
            8. 그 외 최종 텍스트 응답은 반드시 순수 JSON 객체 하나만 출력하세요:
               {"sentences": [{"text": "첫 번째 문장", "emotion": "neutral", "intensity": 0.65}], "followUp": true|false}
        """.trimIndent()

        return content("system") { text(prompt) }
    }

    private fun createPrimaryModel(settings: AssistantSettings): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            tools = tools,
            systemInstruction = buildSystemInstruction(settings)
        )

    private fun createFallbackModel(settings: AssistantSettings): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            tools = tools,
            systemInstruction = buildSystemInstruction(settings)
        )

    suspend fun sendTextMessage(
        userText: String,
        settings: AssistantSettings
    ): AssistantReply {
        val userContent = content("user") { text(userText) }
        return executeTurn(userContent, settings)
    }

    suspend fun sendVoiceAudio(
        wavBytes: ByteArray,
        settings: AssistantSettings
    ): AssistantReply {
        val userContent = content("user") {
            inlineData(wavBytes, "audio/wav")
            text("사용자가 직접 지시하거나 질문한 경우에만 응답 또는 도구를 호출하고, 잡음이나 무음이면 {\"ignore\": true} 를 반환하세요.")
        }
        return executeTurn(userContent, settings)
    }

    private suspend fun executeTurn(
        userContent: Content,
        settings: AssistantSettings
    ): AssistantReply {
        val primary = createPrimaryModel(settings)
        val fallback = createFallbackModel(settings)

        val rawResponseText = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = history.takeLast(12))
            var response = chat.sendMessage(userContent)

            var functionLoopGuard = 0
            while (response.functionCalls.isNotEmpty() && functionLoopGuard < 4) {
                functionLoopGuard++
                val responseParts = response.functionCalls.map { call ->
                    dispatchFunctionCall(call)
                }
                response = chat.sendMessage(
                    content("user") {
                        responseParts.forEach { part(it) }
                    }
                )
            }
            response.text.orEmpty()
        }

        val parsed = parseAssistantReply(rawResponseText)
        if (!parsed.shouldIgnore && parsed.fullText.isNotBlank()) {
            history.add(userContent)
            history.add(content("model") { text(parsed.fullText) })
        }
        return parsed
    }

    private suspend fun dispatchFunctionCall(call: FunctionCallPart): FunctionResponsePart {
        val result: JsonObject = when (call.name) {
            "set_timer" -> {
                val seconds = call.args["duration_seconds"]?.jsonPrimitive?.intOrNull ?: 60
                val label = call.args["label"]?.jsonPrimitive?.content
                toolExecutor.setTimer(seconds, label)
            }
            "cancel_timer" -> toolExecutor.cancelTimer()
            "stop_all_tasks" -> toolExecutor.stopAllTasks()
            "minimize_timer" -> toolExecutor.minimizeTimer()
            "show_timer" -> toolExecutor.showTimer()
            "show_clock" -> toolExecutor.showClock()
            "get_weather" -> {
                val city = call.args["city"]?.jsonPrimitive?.content
                toolExecutor.getWeather(city)
            }
            "create_calendar_event" -> {
                val title = call.args["title"]?.jsonPrimitive?.content ?: "새 일정"
                val startIso = call.args["start_iso"]?.jsonPrimitive?.content ?: ""
                val endIso = call.args["end_iso"]?.jsonPrimitive?.content
                val location = call.args["location"]?.jsonPrimitive?.content
                val notes = call.args["notes"]?.jsonPrimitive?.content
                toolExecutor.createCalendarEvent(title, startIso, endIso, location, notes)
            }
            "query_calendar_events" -> {
                val startIso = call.args["start_date_iso"]?.jsonPrimitive?.content ?: ""
                val endIso = call.args["end_date_iso"]?.jsonPrimitive?.content ?: startIso
                toolExecutor.queryCalendarEvents(startIso, endIso)
            }
            "close_screen" -> toolExecutor.closeScreen()
            "go_to_sleep" -> toolExecutor.enterSleepMode()
            else -> JsonObject(mapOf("error" to JsonPrimitive("Unknown function: ${call.name}")))
        }
        return FunctionResponsePart(call.name, result)
    }

    internal fun parseAssistantReply(raw: String): AssistantReply {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        if (cleaned.startsWith("{")) {
            try {
                val obj = JSONObject(cleaned)
                if (obj.optBoolean("ignore", false)) {
                    return AssistantReply(
                        sentences = emptyList(),
                        followUp = false,
                        shouldIgnore = true
                    )
                }
                val followUp = obj.optBoolean("followUp", false)
                val sentencesArr = obj.optJSONArray("sentences")
                if (sentencesArr != null && sentencesArr.length() > 0) {
                    val parsedList = mutableListOf<ReplySentence>()
                    for (i in 0 until sentencesArr.length()) {
                        val item = sentencesArr.optJSONObject(i) ?: continue
                        val sText = item.optString("text", "").trim()
                        if (sText.isEmpty()) continue
                        val sEmotion = EyeEmotion.fromWireName(item.optString("emotion", "neutral"))
                        val sIntensity = item.optDouble("intensity", 0.78).toFloat().coerceIn(0.15f, 1f)
                        val secRaw = item.optString("secondaryEmotion", "").trim()
                        val secEmotion = if (secRaw.isNotEmpty()) EyeEmotion.fromWireName(secRaw) else null
                        val secWeight = item.optDouble("secondaryWeight", 0.0).toFloat().coerceIn(0f, 0.7f)
                        parsedList += ReplySentence(
                            text = sText,
                            emotion = sEmotion,
                            intensity = sIntensity,
                            secondaryEmotion = secEmotion,
                            secondaryWeight = secWeight
                        )
                    }
                    if (parsedList.isNotEmpty()) {
                        return AssistantReply(sentences = parsedList, followUp = followUp)
                    }
                }

                // Legacy single-object fallback
                val text = obj.optString("text", "").trim()
                val emotion = EyeEmotion.fromWireName(obj.optString("emotion", "neutral"))
                val intensity = obj.optDouble("intensity", 0.80).toFloat().coerceIn(0.15f, 1f)
                if (text.isNotEmpty()) {
                    return AssistantReply.single(
                        text = text,
                        emotion = emotion,
                        intensity = intensity,
                        followUp = followUp
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "JSON parse failed, trying tag fallback", e)
            }
        }

        // Tag fallback: [emotion:happy] [followUp:true]
        val emotionRegex = Regex("\\[emotion:([a-zA-Z]+)]")
        val match = emotionRegex.find(cleaned)
        val emotion = EyeEmotion.fromWireName(match?.groupValues?.getOrNull(1))
        val text = cleaned
            .replace(emotionRegex, "")
            .replace(Regex("\\[followUp:(true|false)]"), "")
            .trim()
            .ifBlank { "방금 말씀하신 내용을 다시 한 번만 들려주실래요?" }

        return AssistantReply.single(
            text = text,
            emotion = emotion,
            followUp = cleaned.contains("[followUp:true]") || text.endsWith("?")
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun clearHistory() {
        history.clear()
    }

    companion object {
        private const val TAG = "GeminiAssistant"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
