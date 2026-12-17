package com.hfrc.ottnavigator.uhdextreme.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T190 · structural invariants of Dynamic Visual Focus Highlighting.
 *
 * A JVM test cannot attach a real Compose tree, so this suite pins the invariants that make the
 * defect impossible in the SOURCE, mechanically and reproducibly. It fails on the pre-fix tree:
 * `OriginalHome.kt` had six `onFocusChanged` blocks placed after their focus target (t1 B2), the
 * rail filled slot 7 from the open panel (t1 B1) and the mini player drew a constant border
 * (t1 B3). It passes only while the highlight is a pure function of the node's own real focus.
 *
 * If a source file cannot be located the test FAILS; it never skips silently.
 */
class FocusHighlightInvariantTest {

    private val home: String by lazy { stripComments(uiSource("OriginalHome.kt")) }
    private val primitive: String by lazy { stripComments(uiSource("FocusHighlight.kt")) }

    // ------------------------------------------------------------------ mechanism

    @Test
    fun `focus observation is emitted before the focus target in every chain`() {
        assertFalse(
            "OriginalHome.kt must not observe focus itself: the observation belongs to the one " +
                "primitive, before the focus target",
            home.contains(".onFocusChanged"),
        )
        assertEquals(
            "exactly one focus observer call exists in the UI package",
            1,
            Regex("\\.onFocusChanged \\{").findAll(primitive).count(),
        )
        val helper = primitive.substringAfter("internal fun Modifier.trackFocus")
        assertTrue(
            "the single observer must be the trackFocus helper",
            helper.substringBefore("\n}").contains(".onFocusChanged"),
        )

        // Every observation site must be followed by the focus target of its own chain.
        val lines = home.lines()
        var sites = 0
        lines.forEachIndexed { index, line ->
            if (!line.contains(".trackFocus")) return@forEachIndexed
            val window = lines.drop(index + 1).take(8).joinToString("\n")
            val hasTarget = window.contains(".focusable(") ||
                window.contains(".clickable(") ||
                window.contains(".focusTarget(")
            assertTrue(
                "trackFocus at OriginalHome.kt:${index + 1} has no focus target below it in the " +
                    "chain; the observer would report Inactive forever (t1 B2)",
                hasTarget,
            )
            sites++
        }
        assertTrue("no trackFocus observation site found", sites >= 8)
    }

    // ------------------------------------------------------------------ source of truth

    @Test
    fun `every highlight reads the node's own focus state`() {
        val args = Regex("""\.focusHighlight\((\w+)\)""")
            .findAll(home)
            .map { it.groupValues[1] }
            .toList()
        assertTrue("the primitive is not applied anywhere", args.size >= 9)
        for (arg in args) {
            assertTrue(
                "the highlight input must be a per-node focus flag, got '$arg'",
                arg == "focused" || arg == "fieldFocused",
            )
        }
        for (forbidden in listOf("focusedHomeId", "restoreHomeId", "selected", "railSelected", "true", "false")) {
            assertFalse(
                "the highlight must not be derived from '$forbidden'",
                home.contains("focusHighlight($forbidden"),
            )
        }
    }

    @Test
    fun `no highlight state can survive focus loss`() {
        val highlightArgs = Regex("""\.focusHighlight\((\w+)\)""")
            .findAll(home)
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("no highlight carrier is used by the primitive", highlightArgs.isNotEmpty())
        val carriers = Regex("""var (\w+) by remember \{ mutableStateOf\(false\) \}""")
            .findAll(home)
            .map { it.groupValues[1] }
            .filter { it in highlightArgs }
            .toList()
        assertTrue("the highlight flags are not local state carriers", carriers.isNotEmpty())
        for (name in carriers) {
            val assignments = Regex("""\b$name = (\w+)""")
                .findAll(home)
                .map { it.groupValues[1].trim() }
                .toList()
            for (value in assignments) {
                assertTrue(
                    "$name is written from '$value'; a highlight flag may only take the observed " +
                        "focus value (it / isFocused), never a constant",
                    value == "it" || value == "isFocused",
                )
            }
        }
    }

    // ------------------------------------------------------------------ exclusivity by construction

    @Test
    fun `each surface owns exactly one highlight carrier`() {
        val slices = composableSlices(home)
        assertTrue("composable slicing failed", slices.size >= 12)
        var surfaces = 0
        for ((name, body) in slices) {
            val args = Regex("""\.focusHighlight\((\w+)\)""")
                .findAll(body)
                .map { it.groupValues[1] }
                .toList()
            if (args.isEmpty()) continue
            assertEquals("$name must apply the primitive exactly once", 1, args.size)
            val arg = args.single()
            assertEquals(
                "$name must declare its own focus carrier, not share one",
                1,
                Regex("""var $arg by remember \{""").findAll(body).count(),
            )
            surfaces++
        }
        assertTrue(
            "expected the rail slot, the 6 actions, the mini player, the panels and their rows " +
                "to be covered; found $surfaces surfaces",
            surfaces >= 9,
        )
    }

    // ------------------------------------------------------------------ the reported defect

    @Test
    fun `rail Power slot highlights from focus and not from panel identity`() {
        val railItem = home.functionBody("RailItem")
        assertTrue(railItem.contains(".focusHighlight(focused)"))
        assertFalse(
            "the panel-identity fill was the frozen lavender on Power (t1 B1)",
            railItem.contains("railSelected"),
        )
        // Panel identity survives as ink only, never as a box.
        assertTrue(railItem.contains("else if (selected) {"))
        assertTrue(railItem.contains("OriginalLook.accentBright"))

        val rail = home.functionBody("Rail")
        assertTrue(
            "slot 7 is Power and maps to the Home panel",
            rail.contains("Triple(HomeTags.railSlots[6], MdiIcons.power, HomePanel.HOME)"),
        )
        assertTrue(
            "the rail slot must paint the focus treatment on its own box",
            railItem.contains(".focusHighlight(focused),"),
        )
    }

    @Test
    fun `Reproduciendo is navigable and gets the ring instead of a constant border`() {
        val mini = home.functionBody("MiniPlaying")
        assertTrue(
            "the mini player is focusable through clickable, so it is a surface",
            mini.contains(".clickable(onClick = onOpen)"),
        )
        assertTrue(mini.contains(".focusHighlight(focused)"))
        assertFalse(
            "a border that never reads focus is not a focus indicator; it was the second mark " +
                "of the report (t1 B3)",
            mini.contains(".border("),
        )
    }

    // ------------------------------------------------------------------ transition and geometry

    @Test
    fun `the transition constant drives every animated draw value`() {
        assertTrue(FocusHighlightSpec.FOCUS_TRANSITION_MS in 80..120)
        assertTrue(primitive.contains("const val FOCUS_TRANSITION_MS: Int = 100"))
        assertEquals(
            "the fill must use the declared transition constant",
            1,
            Regex("durationMillis = FocusHighlightSpec.FOCUS_TRANSITION_MS").findAll(primitive).count(),
        )
    }

    @Test
    fun `the primitive draws and never lays out`() {
        val body = primitive.substringAfter("internal fun Modifier.focusHighlight(")
        for (forbidden in listOf(
            "padding(",
            ".size(",
            "requiredSize(",
            "offset(",
            "width(",
            "height(",
            "animateDpAsState",
            "animateIntSizeAsState",
        )) {
            assertFalse("focusHighlight must not change geometry, found '$forbidden'", body.contains(forbidden))
        }
        // T16: the measured treatment is a single filled rounded rectangle — no stroke, no shadow.
        for (required in listOf(".background(")) {
            assertTrue("focusHighlight must draw with '$required'", body.contains(required))
        }
        assertFalse("the original has no stroke: bg_rounded_light declares no <stroke>", body.contains(".border("))
        assertFalse("the original has no glow/shadow", body.contains("drawBehind"))
    }

    // ------------------------------------------------------------------ frozen Home contract

    @Test
    fun `the frozen Home contract keeps its 38 tags and its 13 focusable ids`() {
        // The 38 is a verifiable artifact, not a claim: HomeTags enforces it in its own init.
        assertEquals(38, HomeTags.all.size)
        assertEquals(13, HomeFocusPolicy.FOCUSABLE.size)
        assertEquals(7, HomeTags.railSlots.size)
        assertEquals(6, HomeTags.actions.size)
    }

    // ------------------------------------------------------------------ helpers

    private fun uiSource(name: String): String {
        val relative = "src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/$name"
        var dir: File? = File("").absoluteFile
        repeat(8) {
            val root = dir
            if (root != null) {
                val candidate = File(root, relative)
                if (candidate.isFile) return candidate.readText().replace("\r\n", "\n")
                dir = root.parentFile
            }
        }
        throw AssertionError("UI source not found: $relative (searched up from ${File("").absolutePath})")
    }

    /** One composable per entry, keyed by function name, without the `@Composable` marker. */
    private fun composableSlices(source: String): List<Pair<String, String>> =
        source.split("\n@Composable\nprivate fun ")
            .drop(1)
            .map { part -> part.substringBefore("(").trim() to part }

    /**
     * Blanks comments while keeping the line count, so a comment can never satisfy or defeat an
     * invariant: the suite reads code, not prose.
     */
    private fun stripComments(source: String): String {
        val block = Regex("/\\*[\\s\\S]*?\\*/")
        val withoutBlocks = block.replace(source) { match ->
            match.value.map { if (it == '\n') '\n' else ' ' }.joinToString("")
        }
        return withoutBlocks.lines().joinToString("\n") { line ->
            val start = line.indexOf("//")
            if (start < 0) line else line.substring(0, start) + " ".repeat(line.length - start)
        }
    }

    /** Body of one composable/function, from its declaration to the next top-level declaration. */
    private fun String.functionBody(name: String): String {
        val start = indexOf("private fun $name(")
        if (start < 0) throw AssertionError("function $name not found in OriginalHome.kt")
        val nextComposable = indexOf("\n@Composable\nprivate fun ", start + 1)
        val nextPrivate = indexOf("\nprivate fun ", start + 1)
        val end = when {
            nextComposable < 0 -> nextPrivate
            nextPrivate < 0 -> nextComposable
            else -> minOf(nextComposable, nextPrivate)
        }
        return if (end < 0) substring(start) else substring(start, end)
    }
}
