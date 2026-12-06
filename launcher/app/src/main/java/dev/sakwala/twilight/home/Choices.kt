package dev.sakwala.twilight.home

/** How strong the glow wash is. The strengths are resources; this is only the order and the saved key. */
enum class GlowChoice(val key: String) {
    OFF("off"), SOFT("soft"), NORMAL("normal"), STRONG("strong");

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [NORMAL]. */
        fun parse(key: String?): GlowChoice = values().firstOrNull { it.key == key } ?: NORMAL

        /** Off, soft, normal, strong, then off again. */
        fun next(choice: GlowChoice): GlowChoice = values()[(choice.ordinal + 1) % values().size]
    }
}

/** The accent colour of focus rings, focused chips and buttons, and the chip hero name. The colours are resources. */
enum class AccentChoice(val key: String) {
    WARM("warm"), ICE("ice"), AMBER("amber");

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [WARM]. */
        fun parse(key: String?): AccentChoice = values().firstOrNull { it.key == key } ?: WARM

        /** Warm white, ice blue, amber, then warm white again. */
        fun next(choice: AccentChoice): AccentChoice = values()[(choice.ordinal + 1) % values().size]
    }
}

/** How the home screen shows what is playing: a card in the bottom-right corner, a mark on the app's tile, both, or nothing. */
enum class NowPlayingMode(val key: String) {
    CARD("card"), TILE("tile"), BOTH("both"), OFF("off");

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [BOTH]. */
        fun parse(key: String?): NowPlayingMode = values().firstOrNull { it.key == key } ?: BOTH

        /** Card, on the tile, both, off, then card again. */
        fun next(choice: NowPlayingMode): NowPlayingMode = values()[(choice.ordinal + 1) % values().size]
    }
}
