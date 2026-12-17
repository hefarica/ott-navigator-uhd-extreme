package com.hfrc.ottnavigator.uhdextreme.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T191 · DPAD navigability of every surface: a panel may never open without a focus owner.
 *
 * A JVM test cannot attach a real Compose tree, so this suite pins the mechanism in the SOURCE:
 * every `HomePanel` value owns exactly one entry requester, that requester is attached to a
 * navigable node of its panel, and opening a panel requests it. It fails on the pre-fix tree,
 * where `requestFocus` existed only for the 13 Home ids and a panel composed with zero focused
 * nodes (the operator's "no es navegable el resto de la UI").
 *
 * If the source cannot be located the test FAILS; it never skips silently.
 */
class PanelEntryFocusTest {

    private val home: String by lazy { stripComments(uiSource("OriginalHome.kt")) }

    // ---------------------------------------------------------------- single focus owner

    @Test
    fun `every requestFocus lives in a named entry point`() {
        val owners = listOf("requestHomeFocus", "requestPanelFocus", "requestPanelEntry")
        val total = Regex("""\.requestFocus\(""").findAll(home).count()
        assertTrue("no requestFocus found", total >= 3)
        val insideOwners = owners.sumOf { name ->
            Regex("""\.requestFocus\(""").findAll(region(name)).count()
        }
        assertEquals(
            "a requestFocus exists outside the three entry points; that is how a surface ends up " +
                "with no focus owner (or with two)",
            total,
            insideOwners,
        )
        for (owner in owners) {
            assertTrue("$owner must issue a requestFocus", region(owner).contains(".requestFocus("))
        }
    }

    // ---------------------------------------------------------------- every panel covered

    @Test
    fun `every panel value owns exactly one entry requester`() {
        val enumBody = Regex("""private enum class HomePanel \{([^}]*)\}""").find(home)?.groupValues?.get(1)
        assertTrue("HomePanel enum not found", enumBody != null)
        val panels = enumBody!!.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals("the panel enum changed size; re-check the entry owners", 14, panels.size)

        val wired = panels.filter { it != "HOME" }
        assertEquals(13, wired.size)
        for (panel in wired) {
            assertTrue(
                "panel $panel receives no entry requester in the dispatch",
                home.contains("entryFocus = panelFocusRequesters.getValue(HomePanel.$panel)"),
            )
        }
        assertEquals(
            "each of the 13 panels must be wired exactly once",
            13,
            Regex("""entryFocus = panelFocusRequesters\.getValue\(""").findAll(home).count(),
        )
    }

    @Test
    fun `the entry requester is attached to a navigable node of every panel`() {
        val attachments = Regex("""focusRequester = entryFocus""").findAll(home).count()
        assertTrue(
            "the panel requesters are created but never attached to a node: $attachments attachments",
            attachments >= 13,
        )
        // The shared header is the entry node of most panels; the player uses its first action.
        assertTrue(region("PanelHeader").contains("focusRequester = focusRequester"))
        assertTrue(region("IconText").contains(".focusRequester(focusRequester)"))
        assertTrue(region("PlayerActionLabel").contains(".focusRequester(focusRequester)"))
    }

    @Test
    fun `opening a panel requests its entry focus`() {
        val effect = home
            .substringAfter("LaunchedEffect(panel, focusEpoch)")
            .substringBefore("BoxWithConstraints(")
        assertTrue("the panel branch of the effect disappeared", effect.contains("requestPanelFocus(panel)"))
        assertTrue("the panel must compose before the focus is requested", effect.contains("withFrameNanos"))
        assertTrue("the Home path must still restore its own id", effect.contains("requestHomeFocus(restoreHomeId)"))
    }

    // ---------------------------------------------------------------- entry points are armed

    @Test
    fun `panels are only entered through an armed entry point`() {
        // A bare `panel = HomePanel.X` skips the focus request, which is exactly the defect.
        val direct = Regex("""\bpanel = HomePanel\.[A-Z_]+""").findAll(home).map { it.value }.toList()
        assertEquals(
            "panels must be entered through openPanel/pushPanel/closeHome, found: $direct",
            1,
            direct.size,
        )
        assertTrue("the single direct entry must be the Home close path", region("closeHome").contains(direct.single()))
        for (setter in listOf("openPanel", "pushPanel")) {
            assertTrue("$setter must assign the panel", region(setter).contains("panel = target"))
        }
        assertTrue(
            "subpanels must be pushed with the row that opened them",
            home.contains("onOpen = { next, opener -> pushPanel(next, opener) }"),
        )
        assertTrue(
            "at least Live/Radio/Search/Settings must push subpanels",
            Regex("""pushPanel\(""").findAll(home).count() >= 4,
        )
    }

    @Test
    fun `back pops one level and restores the opener`() {
        val back = region("handleBack")
        assertTrue("BACK must pop a panel level", back.contains("panelParents.removeLastOrNull()"))
        assertTrue(
            "BACK must restore the row that opened the subpanel",
            back.contains("pendingPanelEntry = panelReturnRequesters.remove(panel)"),
        )
        assertTrue(
            "a first-level panel must still return to Home",
            back.indexOf("removeLastOrNull") < back.indexOf("closeHome()"),
        )
    }

    @Test
    fun `internal subview switches re-arm the panel focus`() {
        // Switching an inner page/category disposes the row that owned the focus.
        for (surface in listOf("LIVE", "REPRODUCTOR", "CONTROLES")) {
            assertTrue(
                "surface $surface re-arms its entry focus",
                home.contains("""requestPanelEntry(entryFocus, "$surface")"""),
            )
        }
    }

    // ---------------------------------------------------------------- Home untouched

    @Test
    fun `the explicit Home graph stays the single DPAD owner of Home`() {
        assertTrue(
            "the Home graph must only steer DPAD while Home is the surface",
            home.contains("onDirection = { id, dir -> panel == HomePanel.HOME && moveHomeFocus(id, dir) }"),
        )
        assertTrue(
            "the preview handler must not consume DPAD inside a panel",
            region("handleHomeKey")
                .contains("if (panel != HomePanel.HOME || event.type != KeyEventType.KeyDown) return false"),
        )
        assertEquals("the 13 Home focus ids are the frozen contract", 13, HomeFocusPolicy.FOCUSABLE.size)
        assertEquals("the 38 Home tags are the frozen contract", 38, HomeTags.all.size)
    }

    // ---------------------------------------------------------------- helpers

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

    /**
     * Exact body of one function by brace matching from its declaration, so a local function is
     * bounded by its own braces and never swallows the next declaration.
     */
    private fun region(name: String): String {
        val start = home.indexOf("fun $name(")
        if (start < 0) throw AssertionError("function $name not found in OriginalHome.kt")
        val bodyStart = home.indexOf('{', start)
        if (bodyStart < 0) throw AssertionError("function $name has no body")
        var depth = 0
        var index = bodyStart
        while (index < home.length) {
            when (home[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return home.substring(start, index + 1)
                }
            }
            index++
        }
        throw AssertionError("function $name is not brace-balanced")
    }

    /** Blanks comments while keeping line count: the suite reads code, not prose. */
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
}
