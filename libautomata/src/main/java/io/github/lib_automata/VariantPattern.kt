package io.github.lib_automata

import java.io.OutputStream

/**
 * A template with several versions of the same on-screen element, for example the same button
 * in Japanese and in Korean when a translation patch replaces the game's text.
 *
 * Matching tries the versions in order and returns the matches of the first one that is found.
 * The version that matched last is tried first next time, so once the screen's language is known,
 * the other versions only cost time while the element is not on screen.
 *
 * Everything that isn't matching (size, cropping, saving, ...) uses the first version.
 *
 * Owns its versions: closing it closes all of them.
 */
class VariantPattern(variants: List<Pattern>) : Pattern {
    init {
        require(variants.isNotEmpty()) { "A VariantPattern needs at least one version" }
    }

    val variants: List<Pattern> = variants.toList()

    private val primary get() = variants.first()

    @Volatile
    private var lastMatched = 0

    override var tag: String = this.variants.joinToString("|") { it.tag }

    override fun toString() = tag

    /**
     * Indices in the order to try them: the last matched version first, then the rest in order.
     */
    private fun tryOrder(): List<Int> {
        val last = lastMatched
        return listOf(last) + variants.indices.filter { it != last }
    }

    /**
     * Finds the matches of the first version of this template that appears in [haystack].
     * Drains each version's matches before returning, so no matching resources stay open.
     */
    fun findMatchesIn(haystack: Pattern, similarity: Double): Sequence<Match> {
        for (index in tryOrder()) {
            val matches = haystack.findMatches(variants[index], similarity).toList()

            if (matches.isNotEmpty()) {
                lastMatched = index
                return matches.asSequence()
            }
        }

        return emptySequence()
    }

    /**
     * Finds the best match of the first version of this template that appears in [haystack].
     */
    fun findBestMatchIn(haystack: Pattern, similarity: Double): Match? {
        for (index in tryOrder()) {
            val match = haystack.findBestMatch(variants[index], similarity)

            if (match != null) {
                lastMatched = index
                return match
            }
        }

        return null
    }

    override val width get() = primary.width
    override val height get() = primary.height

    override fun resize(size: Size): Pattern =
        VariantPattern(variants.map { it.resize(size) })

    override fun resize(target: Pattern, size: Size) =
        primary.resize(target, size)

    override fun findMatches(template: Pattern, similarity: Double) =
        primary.findMatches(template, similarity)

    override fun findBestMatch(template: Pattern, similarity: Double) =
        primary.findBestMatch(template, similarity)

    override fun crop(region: Region) = primary.crop(region)

    override fun save(stream: OutputStream) = primary.save(stream)

    override fun copy(): Pattern = VariantPattern(variants.map { it.copy() })

    override fun threshold(value: Double) = primary.threshold(value)

    override fun isWhite() = primary.isWhite()

    override fun isBlack() = primary.isBlack()

    override fun averageBrightness() = primary.averageBrightness()

    override fun floodFill(x: Double, y: Double, maxDiff: Double, newValue: Double) =
        primary.floodFill(x, y, maxDiff, newValue)

    override fun fillText() = primary.fillText()

    override fun close() {
        variants.forEach { it.close() }
    }
}
