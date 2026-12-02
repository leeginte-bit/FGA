package io.github.fate_grand_automata.scripts

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.github.lib_automata.Match
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Size
import io.github.lib_automata.VariantPattern
import java.io.OutputStream
import kotlin.test.Test

class VariantPatternTest {
    /**
     * A template that only knows its name and size.
     */
    private class FakeTemplate(override var tag: String, override val width: Int = 10) : Pattern {
        var closed = false

        override val height = 10
        override fun resize(size: Size): Pattern = FakeTemplate(tag, size.width)
        override fun resize(target: Pattern, size: Size) = Unit
        override fun findMatches(template: Pattern, similarity: Double) = emptySequence<Match>()
        override fun crop(region: Region): Pattern = this
        override fun save(stream: OutputStream) = Unit
        override fun copy(): Pattern = FakeTemplate(tag, width)
        override fun threshold(value: Double): Pattern = this
        override fun isWhite() = false
        override fun isBlack() = false
        override fun averageBrightness() = 0.0
        override fun floodFill(x: Double, y: Double, maxDiff: Double, newValue: Double): Pattern = this
        override fun fillText(): Pattern = this
        override fun close() {
            closed = true
        }
    }

    /**
     * A screen that shows the templates named in [visible] and records which ones were searched.
     */
    private class FakeScreen(private val visible: Set<String>) : Pattern by FakeTemplate("screen", 1280) {
        val searched = mutableListOf<String>()

        override fun findMatches(template: Pattern, similarity: Double): Sequence<Match> {
            searched += template.tag

            return if (template.tag in visible) {
                sequenceOf(Match(Region(0, 0, template.width, template.height), 0.9))
            } else emptySequence()
        }

        override fun findBestMatch(template: Pattern, similarity: Double) =
            findMatches(template, similarity).firstOrNull()
    }

    private fun variants() = VariantPattern(
        listOf(FakeTemplate("Jp/ok.png", 60), FakeTemplate("Kr/ok.png", 50), FakeTemplate("En/ok.png", 40))
    )

    @Test
    fun `finds the first version when it is on screen`() {
        val screen = FakeScreen(setOf("Jp/ok.png"))

        val matches = variants().findMatchesIn(screen, 0.8).toList()

        assertThat(matches.map { it.region.width }).containsExactly(60)
        assertThat(screen.searched).containsExactly("Jp/ok.png")
    }

    @Test
    fun `falls back to the next versions in order`() {
        val screen = FakeScreen(setOf("Kr/ok.png"))

        val matches = variants().findMatchesIn(screen, 0.8).toList()

        // The match takes the size of the version that was found
        assertThat(matches.map { it.region.width }).containsExactly(50)
        assertThat(screen.searched).containsExactly("Jp/ok.png", "Kr/ok.png")
    }

    @Test
    fun `tries the last matched version first next time`() {
        val pattern = variants()
        pattern.findMatchesIn(FakeScreen(setOf("Kr/ok.png")), 0.8).toList()

        val screen = FakeScreen(setOf("Kr/ok.png"))
        pattern.findMatchesIn(screen, 0.8).toList()

        assertThat(screen.searched).containsExactly("Kr/ok.png")
    }

    @Test
    fun `keeps the other versions when the last matched one is missing`() {
        val pattern = variants()
        pattern.findMatchesIn(FakeScreen(setOf("En/ok.png")), 0.8).toList()

        val screen = FakeScreen(setOf("Jp/ok.png"))
        val matches = pattern.findMatchesIn(screen, 0.8).toList()

        assertThat(matches.map { it.region.width }).containsExactly(60)
        assertThat(screen.searched).containsExactly("En/ok.png", "Jp/ok.png")
    }

    @Test
    fun `finds nothing when no version is on screen`() {
        val screen = FakeScreen(emptySet())
        val pattern = variants()

        assertThat(pattern.findMatchesIn(screen, 0.8).toList()).isEmpty()
        assertThat(pattern.findBestMatchIn(screen, 0.8)).isNull()
    }

    @Test
    fun `best match uses the same fallback order`() {
        val screen = FakeScreen(setOf("En/ok.png"))

        val match = variants().findBestMatchIn(screen, 0.8)

        assertThat(match?.region?.width).isEqualTo(40)
        assertThat(screen.searched).containsExactly("Jp/ok.png", "Kr/ok.png", "En/ok.png")
    }

    @Test
    fun `size comes from the first version`() {
        assertThat(variants().width).isEqualTo(60)
    }

    @Test
    fun `closing closes every version`() {
        val versions = listOf(FakeTemplate("Jp/ok.png"), FakeTemplate("Kr/ok.png"))

        VariantPattern(versions).close()

        assertThat(versions.all { it.closed }).isTrue()
    }
}
