package com.example.ui.eyes

enum class EyeEmotion {
    NEUTRAL,
    HAPPY,
    LAUGHING,
    CURIOUS,
    SURPRISED,
    WORRIED,
    SAD,
    SHY,
    PROUD,
    EXCITED,
    BORED,
    SLEEPY,
    THINKING,
    ANGRY,
    SULKY,
    WINK;

    companion object {
        fun fromWireName(raw: String?): EyeEmotion {
            return when (raw?.trim()?.lowercase()) {
                "happy", "joy", "glad", "cheerful" -> HAPPY
                "laughing", "laugh", "haha", "giggle", "amused" -> LAUGHING
                "curious", "wonder", "questioning", "interested" -> CURIOUS
                "surprised", "shocked", "amazed", "startled" -> SURPRISED
                "worried", "concerned", "anxious", "troubled", "apologetic" -> WORRIED
                "sad", "down", "sorrow", "unhappy" -> SAD
                "shy", "embarrassed", "bashful", "blush" -> SHY
                "proud", "smug", "confident", "satisfied" -> PROUD
                "excited", "thrilled", "eager", "hyped" -> EXCITED
                "bored", "unimpressed", "meh", "flat" -> BORED
                "sleepy", "tired", "drowsy", "yawn" -> SLEEPY
                "thinking", "pondering", "considering" -> THINKING
                "angry", "mad", "annoyed", "stern" -> ANGRY
                "sulky", "pouty", "upset", "grumpy" -> SULKY
                "wink", "playful", "teasing" -> WINK
                else -> NEUTRAL
            }
        }
    }
}

enum class EyeMachineState {
    IDLE,
    SLEEPING,
    LISTENING,
    THINKING,
    SPEAKING,
    FOLLOW_UP,
    TIMER_SPLIT,
    FULLSCREEN_INTERACTION,
    TIMER_FINISHED
}
