package com.maloxx.android.data.lyrics

/**
 * Lyric domain models. Ported from MeloX/Core/Lyrics/LyricModels.swift.
 */

data class LyricSyllable(
    val text: String,
    val startTime: Double,
    val endTime: Double
)

data class LyricLine(
    val time: Double,
    val duration: Double? = null,
    val text: String,
    val syllables: List<LyricSyllable> = emptyList(),
    val translation: String? = null
) {
    val isSyllableSynced: Boolean get() = syllables.isNotEmpty()

    fun makePseudoSyllables(): List<LyricSyllable> {
        val duration = duration ?: return emptyList()
        if (duration <= 0) return emptyList()
        val chars = text.toCharArray()
        if (chars.isEmpty()) return emptyList()
        val perChar = duration / chars.size
        return chars.mapIndexed { index, c ->
            val start = time + index * perChar
            LyricSyllable(
                text = c.toString(),
                startTime = start,
                endTime = start + perChar
            )
        }
    }

    fun attachingTranslation(translation: String?): LyricLine =
        LyricLine(time, duration, text, syllables, translation)
}
