package com.onevoice.app.agent

enum class IntentKind {
    DESCRIBE,
    READ_TEXT,
    FIND_OBJECT,
    OBSTACLE,
    PEOPLE,
    NAVIGATE,
    HELP,
    STOP,
    REPEAT,
    SLOWER,
    UNKNOWN,
}

data class Intent(
    val kind: IntentKind,
    val raw: String,
    val target: String? = null,
    val confidence: Float = 0.8f,
)

private val objectAliases = mapOf(
    "bottle" to listOf("bottle", "water bottle", "drink"),
    "cup" to listOf("cup", "mug"),
    "phone" to listOf("phone", "mobile"),
    "book" to listOf("book"),
    "backpack" to listOf("backpack", "bag"),
    "handbag" to listOf("handbag", "purse", "wallet"),
    "chair" to listOf("chair", "seat"),
    "couch" to listOf("couch", "sofa"),
    "person" to listOf("person", "people", "someone"),
    "laptop" to listOf("laptop", "computer"),
    "keyboard" to listOf("keyboard"),
    "remote" to listOf("remote"),
    "tv" to listOf("tv", "television"),
)

fun parseIntent(raw: String): Intent {
    val text = raw.trim()
    if (text.isEmpty()) return Intent(IntentKind.UNKNOWN, raw, confidence = 0f)

    fun matches(vararg patterns: Regex) = patterns.any { it.containsMatchIn(text) }

    when {
        matches(Regex("""\b(stop|cancel|quit|enough)\b""", RegexOption.IGNORE_CASE)) ->
            return Intent(IntentKind.STOP, text)

        matches(Regex("""\b(repeat|say that again|again)\b""", RegexOption.IGNORE_CASE)) ->
            return Intent(IntentKind.REPEAT, text)

        matches(Regex("""\b(slower|slow down|speak slowly)\b""", RegexOption.IGNORE_CASE)) ->
            return Intent(IntentKind.SLOWER, text)

        matches(Regex("""\b(help|what can you do|commands)\b""", RegexOption.IGNORE_CASE)) ->
            return Intent(IntentKind.HELP, text)

        matches(
            Regex("""\b(read|ocr)\b.*\b(sign|board|text|label|menu|display)\b""", RegexOption.IGNORE_CASE),
            Regex("""\bread (this|that|the)\b""", RegexOption.IGNORE_CASE),
        ) -> return Intent(IntentKind.READ_TEXT, text)

        matches(
            Regex("""\b(find|locate|where(?:'s| is)|look for)\b""", RegexOption.IGNORE_CASE),
        ) -> return Intent(IntentKind.FIND_OBJECT, text, extractObject(text))

        matches(
            Regex("""\b(obstacle|hazard|anything in (my |the )?way|path clear)\b""", RegexOption.IGNORE_CASE),
        ) -> return Intent(IntentKind.OBSTACLE, text)

        matches(
            Regex("""\b(anyone|somebody|someone|people)\b.*\b(near|around|ahead|here)\b""", RegexOption.IGNORE_CASE),
            Regex("""\bis there (a )?person\b""", RegexOption.IGNORE_CASE),
        ) -> return Intent(IntentKind.PEOPLE, text)

        matches(
            Regex("""\b(take me|navigate|guide me|directions?|go to|walk to)\b""", RegexOption.IGNORE_CASE),
        ) -> return Intent(IntentKind.NAVIGATE, text, extractDestination(text))

        matches(
            Regex("""\b(describe|what('?s| is) (around|in front|near|here)|look around|surroundings|room)\b""", RegexOption.IGNORE_CASE),
            Regex("""\bwhat (can|do) you see\b""", RegexOption.IGNORE_CASE),
            Regex("""\bwhat is in front of me\b""", RegexOption.IGNORE_CASE),
        ) -> return Intent(IntentKind.DESCRIBE, text)
    }

    return Intent(IntentKind.UNKNOWN, text, confidence = 0.2f)
}

private fun extractObject(text: String): String? {
    val lower = text.lowercase()
    for ((canonical, aliases) in objectAliases) {
        if (aliases.any { lower.contains(it) }) return canonical
    }
    val match = Regex(
        """\b(?:find|locate|where(?:'s| is)|look for)(?:\s+my)?\s+([a-z][a-z\s]{1,40})""",
        RegexOption.IGNORE_CASE,
    ).find(text)
    return match?.groupValues?.getOrNull(1)
        ?.replace(Regex("""\b(please|now|for me)\b""", RegexOption.IGNORE_CASE), "")
        ?.trim()
}

private fun extractDestination(text: String): String? {
    val match = Regex(
        """\b(?:take me to|navigate to|guide me to|go to|walk to|directions? to)\s+(.+)$""",
        RegexOption.IGNORE_CASE,
    ).find(text)
    return match?.groupValues?.getOrNull(1)
        ?.replace(Regex("""[.?!,]+$"""), "")
        ?.replace(Regex("""\bplease\b""", RegexOption.IGNORE_CASE), "")
        ?.trim()
}

fun helpMessage(): String =
    "You can say: describe what's around me; read this sign; find my bottle; " +
        "is there an obstacle; is anyone nearby; or take me to reception. " +
        "Say stop, repeat, or slower anytime. Say camera on or camera off. " +
        "In always listening mode, say pause listening to pause. " +
        "WhatsApp, shopping, and UPI payments are coming in later versions."

// Device-level commands handled by the screen before the vision agent runs.

private val pauseListeningRegex = Regex(
    """\b(stop|pause) listening\b|\bgo to sleep\b""",
    RegexOption.IGNORE_CASE,
)
private val cameraOnRegex = Regex(
    """\b(turn on|start|open|enable|switch on)\s+(the\s+)?camera\b|\bcamera on\b""",
    RegexOption.IGNORE_CASE,
)
private val cameraOffRegex = Regex(
    """\b(turn off|stop|close|disable|switch off)\s+(the\s+)?camera\b|\bcamera off\b""",
    RegexOption.IGNORE_CASE,
)

fun isPauseListeningCommand(text: String): Boolean = pauseListeningRegex.containsMatchIn(text)

fun isCameraOnCommand(text: String): Boolean = cameraOnRegex.containsMatchIn(text)

fun isCameraOffCommand(text: String): Boolean = cameraOffRegex.containsMatchIn(text)
