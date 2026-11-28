package com.onevoice.app.nav

data class MappedDestination(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val steps: List<String>,
)

val DEMO_DESTINATIONS = listOf(
    MappedDestination(
        id = "reception",
        name = "reception",
        aliases = listOf("reception", "front desk", "lobby desk", "help desk"),
        steps = listOf(
            "The mapped route shows reception ahead. Keep the corridor wall on your right if you can feel it.",
            "There may be a waiting area on your left. Continue carefully straight.",
            "Reception should be near the end of this mapped segment. Please pause and confirm with staff before assuming you have arrived.",
        ),
    ),
    MappedDestination(
        id = "lift",
        name = "lift",
        aliases = listOf("lift", "elevator", "lifts"),
        steps = listOf(
            "The map indicates the lift area ahead and slightly to the left.",
            "Approach slowly. Lift doors and thresholds can be hard to judge by camera alone.",
            "I cannot verify the floor or which lift is open. Please use tactile cues and ask for help if needed.",
        ),
    ),
    MappedDestination(
        id = "pharmacy",
        name = "pharmacy",
        aliases = listOf("pharmacy", "chemist", "medical store"),
        steps = listOf(
            "The mapped route suggests following the main corridor, then turning left near the pharmacy signs.",
            "Listen for OCR of pharmacy or medicine signs if you want confirmation.",
            "I can only confirm arrival with a mapped landmark. Please verify before collecting medicines.",
        ),
    ),
    MappedDestination(
        id = "exit",
        name = "exit",
        aliases = listOf("exit", "way out", "entrance", "main door"),
        steps = listOf(
            "The map shows an exit route towards the main entrance.",
            "Move carefully and check for doors or glass. Camera detection can miss transparent doors.",
            "Pause before outdoor traffic. I will not instruct you to cross a road from camera analysis alone.",
        ),
    ),
)

fun findDestination(query: String): MappedDestination? {
    val q = query.lowercase().trim()
    return DEMO_DESTINATIONS.firstOrNull { dest ->
        dest.aliases.any { alias -> q.contains(alias) || alias.contains(q) }
    }
}

fun navigationIntro(dest: MappedDestination): String =
    "I have a demo indoor map for ${dest.name}. ${dest.steps.first()} " +
        "This is cautious guidance from a mapped test route, not a guarantee that the path is clear."
