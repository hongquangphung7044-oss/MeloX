package com.maloxx.android.data.lyrics

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * LRC / YRC lyric parser. Ported from MeloX/Core/Lyrics/LyricParser.swift.
 *
 * Supports NetEase's YRC syllable format, plain LRC timestamps, YRC credit
 * blocks (JSON), and translation merging across YRC/LRC timelines.
 */
object LyricParser {

    private const val TRANSLATION_TOLERANCE = 0.75
    private const val TEXT_MATCH_WINDOW = 5.0

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val LRC_TIMESTAMP = Regex("""\[(\d+):(\d+(?:[\.:]\d+)?)\]""")
    private val SYLLABLE = Regex("""\((\d+),(\d+),[^)]*\)""")

    fun parse(
        yrc: String,
        lrc: String,
        translatedYRC: String = "",
        translatedLRC: String = ""
    ): List<LyricLine> {
        val synchronizedLines = parseYRC(yrc)
        val lineSynchronizedLines = parseLRC(lrc)
        val lines = synchronizedLines.ifEmpty { lineSynchronizedLines }
        if (lines.isEmpty()) return emptyList()

        val synchronizedTranslations = parseYRC(translatedYRC)
        val translatedYRCFallback = synchronizedTranslations.ifEmpty { parseLRC(translatedYRC) }
        val lineSynchronizedTranslations = parseLRC(translatedLRC)

        val directlyTranslatedLines = attachTranslations(translatedYRCFallback, lines)
        if (lineSynchronizedTranslations.isEmpty()) return directlyTranslatedLines

        if (synchronizedLines.isEmpty() || lineSynchronizedLines.isEmpty()) {
            return attachTranslations(lineSynchronizedTranslations, directlyTranslatedLines)
        }

        val translatedOriginalLines = attachTranslations(lineSynchronizedTranslations, lineSynchronizedLines)
        val canonicallyTranslatedLines = transferTranslations(translatedOriginalLines, lines)
        return fillMissingTranslations(canonicallyTranslatedLines, directlyTranslatedLines)
    }

    fun parseLRC(source: String): List<LyricLine> {
        val lines = source.split('\n').flatMap { parseLRCLine(it) }.sortedBy { it.time }
        return inferringDurations(lines)
    }

    fun parseYRC(source: String): List<LyricLine> =
        source.split('\n').mapNotNull { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("{")) parseYRCCredits(line) else parseYRCSyllableLine(line)
        }.sortedBy { it.time }

    private fun parseLRCLine(rawLine: String): List<LyricLine> {
        val matches = LRC_TIMESTAMP.findAll(rawLine).toList()
        if (matches.isEmpty()) return emptyList()
        val lastMatch = matches.last()
        val text = rawLine.substring(lastMatch.range.last + 1).trim()
        if (text.isEmpty()) return emptyList()

        return matches.mapNotNull { match ->
            val minutes = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val rawSeconds = match.groupValues[2].replace(":", ".")
            val seconds = rawSeconds.toDoubleOrNull() ?: return@mapNotNull null
            LyricLine(time = minutes * 60.0 + seconds, text = text)
        }
    }

    private fun inferringDurations(lines: List<LyricLine>): List<LyricLine> =
        lines.mapIndexed { index, line ->
            val nextTime = lines.getOrNull(index + 1)?.time
            val inferred = nextTime?.let { (it - line.time).takeIf { d -> d > 0 } }
                ?: estimatedLastLineDuration(line.text)
            LyricLine(line.time, inferred, line.text, line.syllables, line.translation)
        }

    private fun estimatedLastLineDuration(text: String): Double {
        val visible = text.count { !it.isWhitespace() }
        return minOf(maxOf(visible * 0.32, 2.0), 8.0)
    }

    private fun parseYRCSyllableLine(line: String): LyricLine? {
        if (!line.startsWith("[")) return null
        val closingBracket = line.indexOf(']')
        if (closingBracket < 0) return null
        val timing = line.substring(1, closingBracket).split(",", limit = 3)
        if (timing.size < 2) return null
        val lineStartMS = timing[0].toIntOrNull() ?: return null
        val lineDurationMS = timing[1].toIntOrNull() ?: return null

        val content = line.substring(closingBracket + 1)
        val matches = SYLLABLE.findAll(content).toList()
        if (matches.isEmpty()) {
            val text = content.trim()
            if (text.isEmpty()) return null
            return LyricLine(
                time = seconds(lineStartMS),
                duration = seconds(lineDurationMS),
                text = text
            )
        }

        val syllables = matches.mapIndexedNotNull { index, match ->
            val startMS = match.groupValues[1].toIntOrNull() ?: return@mapIndexedNotNull null
            val durationMS = match.groupValues[2].toIntOrNull() ?: return@mapIndexedNotNull null
            val textStart = match.range.last + 1
            val textEnd = matches.getOrNull(index + 1)?.range?.first ?: content.length
            if (textEnd < textStart) return@mapIndexedNotNull null
            val syllableText = content.substring(textStart, textEnd)
            if (syllableText.isEmpty()) return@mapIndexedNotNull null
            val startTime = seconds(startMS)
            LyricSyllable(
                text = syllableText,
                startTime = startTime,
                endTime = startTime + seconds(durationMS)
            )
        }
        if (syllables.isEmpty()) return null
        return LyricLine(
            time = seconds(lineStartMS),
            duration = seconds(lineDurationMS),
            text = syllables.joinToString("") { it.text },
            syllables = syllables
        )
    }

    private fun attachTranslations(
        translations: List<LyricLine>,
        lines: List<LyricLine>
    ): List<LyricLine> {
        if (translations.isEmpty()) return lines

        var lineIndex = 0
        val byIndex = mutableMapOf<Int, String>()
        for (translation in translations) {
            while (lineIndex + 1 < lines.size) {
                val currentDistance = kotlin.math.abs(lines[lineIndex].time - translation.time)
                val nextDistance = kotlin.math.abs(lines[lineIndex + 1].time - translation.time)
                val shouldAdvance = nextDistance < currentDistance ||
                    (nextDistance == currentDistance &&
                        !lines[lineIndex].isSyllableSynced &&
                        lines[lineIndex + 1].isSyllableSynced)
                if (!shouldAdvance) break
                lineIndex += 1
            }
            val line = lines[lineIndex]
            val normalized = translation.text.trim()
            if (kotlin.math.abs(line.time - translation.time) <= TRANSLATION_TOLERANCE &&
                normalized.isNotEmpty() &&
                normalized != line.text.trim() &&
                byIndex[lineIndex] == null
            ) {
                byIndex[lineIndex] = normalized
            }
        }
        return lines.mapIndexed { index, line ->
            line.attachingTranslation(byIndex[index] ?: line.translation)
        }
    }

    private fun transferTranslations(
        sourceLines: List<LyricLine>,
        targetLines: List<LyricLine>
    ): List<LyricLine> {
        if (sourceLines.isEmpty() || targetLines.isEmpty()) return targetLines

        var minimumTargetIndex = 0
        val byTarget = mutableMapOf<Int, String>()
        for (sourceLine in sourceLines) {
            val translation = sourceLine.translation ?: continue
            if (minimumTargetIndex >= targetLines.size) continue
            val candidateRange = minimumTargetIndex until targetLines.size
            val normalizedSource = normalizedLyricText(sourceLine.text)

            val textMatchedIndex = candidateRange.filter { index ->
                if (normalizedSource.isEmpty()) return@filter false
                val target = targetLines[index]
                kotlin.math.abs(target.time - sourceLine.time) <= TEXT_MATCH_WINDOW &&
                    normalizedLyricText(target.text) == normalizedSource
            }.minByOrNull { index ->
                kotlin.math.abs(targetLines[index].time - sourceLine.time)
            }
            val targetIndex = textMatchedIndex ?: candidateRange.filter { index ->
                val target = targetLines[index]
                target.isSyllableSynced &&
                    kotlin.math.abs(target.time - sourceLine.time) <= TRANSLATION_TOLERANCE
            }.minByOrNull { index ->
                kotlin.math.abs(targetLines[index].time - sourceLine.time)
            } ?: continue

            byTarget[targetIndex] = translation
            minimumTargetIndex = targetIndex + 1
        }
        return targetLines.mapIndexed { index, line ->
            line.attachingTranslation(byTarget[index] ?: line.translation)
        }
    }

    private fun fillMissingTranslations(
        primary: List<LyricLine>,
        fallback: List<LyricLine>
    ): List<LyricLine> {
        if (primary.size != fallback.size) return primary
        return primary.indices.map { index ->
            val primaryLine = primary[index]
            val fallbackLine = fallback[index]
            if (primaryLine.translation != null) return@map primaryLine
            val fallbackTranslation = fallbackLine.translation ?: return@map primaryLine
            val normalizedFallback = normalizedLyricText(fallbackTranslation)
            val neighborRange = maxOf(index - 1, 0)..minOf(index + 1, primary.size - 1)
            val isDuplicate = neighborRange.any { neighbor ->
                primary[neighbor].translation?.let { normalizedLyricText(it) == normalizedFallback } ?: false
            }
            if (isDuplicate) primaryLine else primaryLine.attachingTranslation(fallbackTranslation)
        }
    }

    private fun normalizedLyricText(text: String): String {
        val lowered = text.lowercase().trim()
        return lowered.filter { it.isLetterOrDigit() }
    }

    @Serializable
    private data class YRCCredits(
        @kotlinx.serialization.SerialName("t") val timestamp: Int = 0,
        @kotlinx.serialization.SerialName("c") val items: List<YRCCreditItem> = emptyList()
    )

    @Serializable
    private data class YRCCreditItem(
        @kotlinx.serialization.SerialName("tx") val text: String? = null
    )

    private fun parseYRCCredits(line: String): LyricLine? {
        val credits = try {
            json.decodeFromString(YRCCredits.serializer(), line)
        } catch (e: Exception) {
            return null
        }
        val text = credits.items.mapNotNull { it.text }.joinToString("").trim()
        if (text.isEmpty()) return null
        return LyricLine(time = seconds(credits.timestamp), text = text)
    }

    private fun seconds(milliseconds: Int): Double = milliseconds / 1000.0
}
