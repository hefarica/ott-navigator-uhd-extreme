package com.hfrc.ottnavigator.uhdextreme.qoe

import androidx.media3.common.PlaybackException

/**
 * Maps Media3 playback error codes to the QoE contract's `category` string.
 *
 * The mapping is exhaustive over the public `PlaybackException.ERROR_CODE_*` families and falls
 * back to `player` for an unknown family: an error is never dropped because its code is new.
 * `code` itself is the Media3 `errorCodeName` passed by the controller; the fatal flag is the
 * controller's retry decision, not a property of the code.
 */
internal object QoeErrorTaxonomy {

    const val CATEGORY_NETWORK: String = "network"
    const val CATEGORY_CONTAINER: String = "container"
    const val CATEGORY_DECODER: String = "decoder"
    const val CATEGORY_AUDIO: String = "audio"
    const val CATEGORY_DRM: String = "drm"
    const val CATEGORY_PLAYER: String = "player"

    /** The QoE category for a Media3 [errorCode]. */
    fun category(errorCode: Int): String = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        -> CATEGORY_NETWORK

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        -> CATEGORY_CONTAINER

        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        -> CATEGORY_DECODER

        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
        -> CATEGORY_AUDIO

        PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
        PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
        PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
        PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
        PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION,
        PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
        PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
        PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED,
        -> CATEGORY_DRM

        else -> CATEGORY_PLAYER
    }
}
