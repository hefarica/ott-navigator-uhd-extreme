package com.hfrc.ottnavigator.uhdextreme.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T192 · the open panel owns the DPAD, and a cold start always has a focused node.
 *
 * Measured defects this suite pins (t13 on 13ab6a9):
 * 1. With Buscar / Biblioteca multimedia / Emisoras de radio open, DOWN escaped to a Home rail slot
 *    on the second press: the panel had focus but not the keys, so Compose's global spatial search
 *    reached the rail.
 * 2. On cold start the app could compose with zero focused nodes, so nothing showed where the
 *    selection was.
 *
 * A JVM test cannot dispatch a real key, so this suite asserts the MECHANISM on the source: the
 * surface captures UP/DOWN, the rail is not a focus candidate while a panel is open, each measured
 * panel has a vertical focus path, and the first composition retries the entry focus. It fails on
 * the pre-fix tree (no capture, rail focusable, no startup handshake).
 *
 * If the source cannot be located the test FAILS; it never skips silently.
 */
class PanelDpadCaptureTest {

    private val home: String by lazy { stripComments(uiSource("OriginalHome.kt")) }

    // ------------------------------------------------------- the surface owns the keys

    @Test
    fun `the root installs one panel capture derived from the open panel`() {
        assertTrue(
            "the panel capture must be installed once, derived from panel != HOME",
            home.contains(".panelDpadCapture(focusManager, enabled = panel != HomePanel.HOME)"),
        )
        val capture = region("panelDpadCapture")
        assertTrue(
            "UP must move the focus inside the surface",
            capture.contains("Key.DirectionUp -> FocusDirection.Up"),
        )
        assertTrue(
            "DOWN must move the focus inside the surface",
            capture.contains("Key.DirectionDown -> FocusDirection.Down"),
        )
        assertTrue("the surface must move the focus itself", capture.contains("focusManager.moveFocus(direction)"))
        assertTrue(
            "an edge must be consumed instead of falling through to Home",
            capture.contains("return@onPreviewKeyEvent false") &&
                capture.substringAfter("focusManager.moveFocus(direction)").contains("true"),
        )
        assertFalse(
            "LEFT/RIGHT must stay with the default search so the Buscar text field keeps its cursor keys",
            capture.contains("Key.DirectionLeft -> FocusDirection.Left") ||
                capture.contains("Key.DirectionRight -> FocusDirection.Right"),
        )
    }

    @Test
    fun `the rail is not a focus candidate while a panel is open`() {
        val node = region("homeActionNode")
        assertTrue("homeActionNode must accept a focusable flag", home.contains("focusable: Boolean = true,"))
        assertTrue("homeActionNode must apply the flag", node.contains(".focusable(enabled = focusable)"))
        assertTrue(
            "the rail must disable its focus while a panel owns the surface",
            home.contains("homeFocusable = panel == HomePanel.HOME,"),
        )
        assertTrue(
            "RailItem must forward the flag to the action node",
            region("RailItem").contains("focusable = focusable"),
        )
        assertTrue("Rail must receive the flag", region("Rail").contains("homeFocusable: Boolean,"))
        assertTrue(
            "Rail must forward the flag to every slot",
            region("Rail").contains("focusable = homeFocusable,"),
        )
    }

    // ------------------------------------------------------- the three measured panels

    @Test
    fun `the measured panels expose a vertical focus path`() {
        val library = region("LibraryPanel")
        val radio = region("RadioPanel")
        val search = region("SearchPanel")
        val guide = region("GuidePanel")
        assertTrue("Biblioteca must expose focusable tabs", library.contains("PanelTabRow("))
        assertTrue("Biblioteca must expose a focusable info row", library.contains("PanelInfoRow("))
        assertTrue("Emisoras must expose focusable tabs", radio.contains("PanelTabRow("))
        assertTrue("Emisoras must expose a focusable info row", radio.contains("PanelInfoRow("))
        assertTrue("Buscar must expose a focusable hint row", search.contains("PanelInfoRow("))
        assertTrue(
            "Guia must expose a focusable empty state, or DOWN cannot leave its header",
            guide.contains("PanelInfoRow("),
        )
        assertTrue("the tab row must be focusable", region("PanelTabRow").contains(".focusable()"))
        assertTrue("the info row must be focusable", region("PanelInfoRow").contains(".focusable()"))
        assertTrue(
            "the tabs and the info row must take the shared focus treatment",
            region("PanelTabRow").contains(".focusHighlight(focused)") &&
                region("PanelInfoRow").contains(".focusHighlight(focused)"),
        )
    }

    // ------------------------------------------------------- cold start

    @Test
    fun `the first composition retries the entry focus`() {
        val startup = home.substringAfter("LaunchedEffect(Unit) {").substringBefore("\n    }\n")
        assertTrue("the startup handshake must retry", startup.contains("repeat(STARTUP_FOCUS_ATTEMPTS)"))
        assertTrue(
            "the handshake must ask for the Home entry focus",
            startup.contains("requestHomeFocus(restoreHomeId)"),
        )
        assertTrue(
            "the handshake must ask for the panel entry focus when a panel is already open",
            startup.contains("requestPanelFocus(panel)"),
        )
        assertTrue(
            "the handshake must fall back to the first focusable node",
            startup.contains("focusManager.moveFocus(FocusDirection.Next)"),
        )
        assertTrue(
            "the request must report success so the retry can stop",
            home.contains("fun requestHomeFocus(id: String?): Boolean"),
        )
        assertTrue(
            "the attempts constant is declared once",
            home.contains("private const val STARTUP_FOCUS_ATTEMPTS: Int ="),
        )
        val attempts = Regex("""STARTUP_FOCUS_ATTEMPTS: Int = (\d+)""").find(home)!!.groupValues[1].toInt()
        assertTrue("more than one attempt is required for a cold start", attempts > 1)
    }

    // ------------------------------------------------------- Home untouched

    @Test
    fun `Home keeps its own DPAD graph and its frozen contract`() {
        assertTrue(
            "the preview handler must not consume DPAD inside a panel",
            region("handleHomeKey")
                .contains("if (panel != HomePanel.HOME || event.type != KeyEventType.KeyDown) return false"),
        )
        assertTrue(
            "the Home graph only steers while Home is the surface",
            home.contains("onDirection = { id, dir -> panel == HomePanel.HOME && moveHomeFocus(id, dir) }"),
        )
        assertEquals("the 13 Home focus ids are the frozen contract", 13, HomeFocusPolicy.FOCUSABLE.size)
        assertEquals("the 38 Home tags are the frozen contract", 38, HomeTags.all.size)
    }

    // ------------------------------------------------------- helpers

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
     * Body of one function: from its declaration to the next top-level declaration. Works for both
     * block-bodied and expression-bodied functions (`fun Modifier.x(...) = ...`), which a brace
     * matcher would truncate at the first lambda brace.
     */
    private fun region(name: String): String {
        val declaration = Regex(
            """^[ \t]*(?:private |internal )?fun (?:[\w]+\.)?""" + Regex.escape(name) + """\(""",
            RegexOption.MULTILINE,
        ).find(home) ?: throw AssertionError("function $name not found in OriginalHome.kt")
        val start = declaration.range.first
        val afterDeclaration = start + declaration.value.length
        val boundary = Regex(
            """\n(?=(@Composable|private |internal |fun |object |enum |data |class |const ))""",
        ).find(home.substring(afterDeclaration))
        val end = if (boundary == null) home.length else afterDeclaration + boundary.range.first
        return home.substring(start, end)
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
