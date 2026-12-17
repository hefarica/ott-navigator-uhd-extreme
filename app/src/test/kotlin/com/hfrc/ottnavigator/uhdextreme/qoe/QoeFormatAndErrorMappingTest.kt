package com.hfrc.ottnavigator.uhdextreme.qoe

import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The logic the Media3 bridge relies on: ladder label and kbps from a real `Format`, and the
 * error-category taxonomy over the public `PlaybackException` constants.
 */
class QoeFormatAndErrorMappingTest {

    @Test
    fun `format mapping produces a ladder label and kbps`() {
        val format = Format.Builder()
            .setHeight(1080)
            .setAverageBitrate(6_000_000)
            .build()

        assertEquals("1080p", variantLabel(format))
        assertEquals(6_000, bitrateKbps(format))
    }

    @Test
    fun `an unknown or bitrate-less format maps safely`() {
        assertEquals("unknown", variantLabel(null))
        assertEquals(0, bitrateKbps(null))

        val noHeight = Format.Builder().build()
        assertEquals("unknown", variantLabel(noHeight))
        assertEquals(0, bitrateKbps(noHeight))

        val negative = Format.Builder().setHeight(720).setAverageBitrate(0).build()
        assertEquals("720p", variantLabel(negative))
        assertEquals(0, bitrateKbps(negative))
    }

    @Test
    fun `IO errors map to the network category`() {
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_NETWORK,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_IO_UNSPECIFIED),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_NETWORK,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_NETWORK,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_NETWORK,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_NETWORK,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED),
        )
    }

    @Test
    fun `parsing, decoder, audio and DRM errors get their own category`() {
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_CONTAINER,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_DECODER,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_DECODER,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_DECODING_FAILED),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_AUDIO,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_DRM,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED),
        )
        assertEquals(
            QoeErrorTaxonomy.CATEGORY_PLAYER,
            QoeErrorTaxonomy.category(PlaybackException.ERROR_CODE_UNSPECIFIED),
        )
    }
}
