package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.settings.SettingsCatalog
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsModel
import org.junit.Assert.*
import org.junit.Test

class Ajustes924Test {
    @Test fun oldValuesSurviveOpeningBothCatalogues() {
        val previous = linkedMapOf("show_numbers" to "false", "auto_frame_rate" to "false",
            "buffer_seconds" to SettingsCatalog.rows.single { it.id == "buffer_seconds" }.values.last(),
            "recording" to "false", "ml_upscaling" to "true", "pip" to "true",
            "remove_sd" to "false", "preserved_future_id" to "unchanged")
        val copy = previous.toMap()
        val model = SettingsModel()
        assertEquals(previous.size - 1, model.load(previous))
        val before = model.snapshotValues()
        Ajustes924.rows.forEach { r ->
            assertTrue(Ajustes924.title(r, false).isNotBlank())
            assertEquals(r.label,Ajustes924.title(r,true))
            Ajustes924.block(r.id,true,true,true)
        }
        assertEquals(before, model.snapshotValues())
        assertEquals(copy, previous)
        for ((id,value) in previous) if (id != "preserved_future_id") assertEquals(value,model.value(id))
        assertEquals("unchanged", previous["preserved_future_id"])
        assertNull(model.value("preserved_future_id"))
    }
    @Test fun automaticBufferDoesNotBecomeAnExplicitOverride() {
        val old = linkedMapOf("show_numbers" to "false")
        val model = SettingsModel()
        assertEquals(1, model.load(old))
        assertFalse(model.isOn("show_numbers"))
        assertFalse(old.containsKey("buffer_seconds"))
        assertFalse(Ajustes924.legacy)
    }
    @Test fun completeCatalogueHasNoDuplicateOrInertToggles() {
        val ids = Ajustes924.rows.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertEquals(SettingsCatalog.rows.map { it.id }.filterNot { it == "recording" }, ids)
        assertEquals(setOf("pip","show_numbers","auto_frame_rate","buffer_seconds"),
            ids.filter { Ajustes924.block(it,true,true,true) == null }.toSet())
        for (id in listOf("hud_style","audio_delay_ms","remove_sd","favorites_first","merge_categories",
                "guide_catchup","decoder_instances","ml_upscaling","ml_chain_x4","ml_model_real_esrgan_x4",
                "sharpen_chain_cas","sharpen_chain_rcas","hdr10_output","hlg_output","dolby_vision_output",
                "multiview","picture_in_picture","upscale_to_4k","cast_media_session")) {
            assertTrue(id in ids)
            assertFalse(Ajustes924.block(id,true,true,true).isNullOrBlank())
        }
        assertNotNull(Ajustes924.block("future_option",true,true,true))
    }
    @Test fun fallbackProfileCannotBypassGates() {
        assertNotNull(Ajustes924.block("pip",true,true,false))
        assertNotNull(Ajustes924.block("auto_frame_rate",true,false,true))
        Ajustes924.controls.forEach { assertNotNull(Ajustes924.block(it,false,true,true)) }
    }
}
