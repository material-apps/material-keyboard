package com.materialapps.keyboard.keyboard

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** The runtime-tinted custom outline icons share one geometry style: 24dp/24 viewport, transparent fill,
 * 1.8dp round-cap/round-join stroke in #FF000000. */
class IconStyleTest {
    private val custom = listOf(
        "ic_action_done", "ic_action_go", "ic_action_next", "ic_action_previous", "ic_action_search",
        "ic_action_send", "ic_arrow_left", "ic_arrow_right", "ic_back", "ic_cancel", "ic_caps_lock", "ic_check", "ic_chevron_right", "ic_clipboard",
        "ic_copy", "ic_delete", "ic_emoji", "ic_enter", "ic_expand", "ic_keyboard", "ic_lock", "ic_menu",
        "ic_one_handed", "ic_paste", "ic_pin", "ic_select_all", "ic_settings", "ic_shift", "ic_shift_on", "ic_space",
        "ic_switch_side", "ic_tools", "ic_trash", "ic_undo",
    )
    private val ns = "http://schemas.android.com/apk/res/android"

    private fun root(name: String): Element {
        val file = File("src/main/res/drawable/$name.xml")
        assertTrue("missing ${file.path}", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(file)
        return doc.documentElement
    }

    @Test fun everyCustomIconIsNormalized() {
        for (name in custom) {
            val vector = root(name)
            assertEquals("$name width", "24dp", vector.getAttributeNS(ns, "width"))
            assertEquals("$name height", "24dp", vector.getAttributeNS(ns, "height"))
            assertEquals("$name viewportWidth", "24", vector.getAttributeNS(ns, "viewportWidth"))
            assertEquals("$name viewportHeight", "24", vector.getAttributeNS(ns, "viewportHeight"))
            val paths = vector.getElementsByTagName("path")
            assertTrue("$name has paths", paths.length > 0)
            for (i in 0 until paths.length) {
                val p = paths.item(i) as Element
                assertEquals("$name path $i strokeWidth", "1.8", p.getAttributeNS(ns, "strokeWidth"))
                assertEquals("$name path $i strokeColor", "#FF000000", p.getAttributeNS(ns, "strokeColor"))
                assertEquals("$name path $i fillColor", "@android:color/transparent", p.getAttributeNS(ns, "fillColor"))
                assertEquals("$name path $i strokeLineCap", "round", p.getAttributeNS(ns, "strokeLineCap"))
                assertEquals("$name path $i strokeLineJoin", "round", p.getAttributeNS(ns, "strokeLineJoin"))
                assertTrue("$name path $i has data", p.getAttributeNS(ns, "pathData").isNotBlank())
            }
        }
    }

    @Test fun theDirectionalBackArrowAutoMirrors() {
        val ns = "http://schemas.android.com/apk/res/android"
        assertEquals("true", root("ic_back").getAttributeNS(ns, "autoMirrored"))
        assertEquals("true", root("ic_chevron_right").getAttributeNS(ns, "autoMirrored"))
    }

    @Test fun launcherGlyphLayersAreScaledInsideTheSafeZone() {
        // The adaptive foreground and monochrome layers shrink the key glyph cluster to 0.86 around the
        // 108dp viewport centre so the icon does not read as oversized in the launcher.
        val ns = "http://schemas.android.com/apk/res/android"
        for (name in listOf("ic_launcher_foreground", "ic_launcher_monochrome")) {
            val vector = root(name)
            assertEquals("$name viewportWidth", "108", vector.getAttributeNS(ns, "viewportWidth"))
            val groups = vector.getElementsByTagName("group")
            assertEquals("$name has one scale group", 1, groups.length)
            val group = groups.item(0) as Element
            assertEquals("$name scaleX", "0.86", group.getAttributeNS(ns, "scaleX"))
            assertEquals("$name scaleY", "0.86", group.getAttributeNS(ns, "scaleY"))
            assertEquals("$name pivotX", "54", group.getAttributeNS(ns, "pivotX"))
            assertEquals("$name pivotY", "54", group.getAttributeNS(ns, "pivotY"))
            assertEquals("$name keeps all eight paths inside the group", 8, group.getElementsByTagName("path").length)
        }
    }
}
