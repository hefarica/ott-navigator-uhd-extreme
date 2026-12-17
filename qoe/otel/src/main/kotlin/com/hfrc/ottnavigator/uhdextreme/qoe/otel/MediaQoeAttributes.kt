package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import io.opentelemetry.api.common.AttributeKey

/**
 * The `media.*` attribute names this module emits.
 *
 * These are **project-local attributes**: they are not a claim of conformance to any stable
 * OpenTelemetry semantic convention (none of them are taken from the semconv artifacts). The
 * names are frozen in `docs/QOE_EVENTS.md` and covered by the per-event tests.
 */
object MediaQoeAttributes {
    // Session identity and content metadata.
    val SESSION_ID: AttributeKey<String> = AttributeKey.stringKey("media.session.id")
    val ASSET_NAME: AttributeKey<String> = AttributeKey.stringKey("media.asset.name")
    val STREAM_TYPE: AttributeKey<String> = AttributeKey.stringKey("media.stream.type")
    val ASSET_LIVE: AttributeKey<Boolean> = AttributeKey.booleanKey("media.asset.live")
    val ASSET_DURATION_MS: AttributeKey<Long> = AttributeKey.longKey("media.asset.duration.ms")
    val DRM_TYPE: AttributeKey<String> = AttributeKey.stringKey("media.drm.type")

    // Playback / variant.
    val VARIANT: AttributeKey<String> = AttributeKey.stringKey("media.variant")
    val BITRATE_KBPS: AttributeKey<Long> = AttributeKey.longKey("media.bitrate.kbps")
    val VARIANT_REASON: AttributeKey<String> = AttributeKey.stringKey("media.variant.reason")

    // Buffer / rebuffer.
    val BUFFER_MS: AttributeKey<Long> = AttributeKey.longKey("media.buffer.ms")
    val REBUFFER_MS: AttributeKey<Long> = AttributeKey.longKey("media.rebuffer.ms")
    val REBUFFERED: AttributeKey<Boolean> = AttributeKey.booleanKey("media.rebuffered")

    // Frames / errors / seek.
    val DROPPED_FRAMES: AttributeKey<Long> = AttributeKey.longKey("media.dropped.frames")
    val ERROR_CODE: AttributeKey<String> = AttributeKey.stringKey("media.error.code")
    val ERROR_CATEGORY: AttributeKey<String> = AttributeKey.stringKey("media.error.category")
    val ERROR_FATAL: AttributeKey<Boolean> = AttributeKey.booleanKey("media.error.fatal")
    val SEEK_FROM: AttributeKey<Long> = AttributeKey.longKey("media.seek.from")
    val SEEK_TO: AttributeKey<Long> = AttributeKey.longKey("media.seek.to")

    // Session end / event discriminator.
    val WATCHED_MS: AttributeKey<Long> = AttributeKey.longKey("media.watched.ms")
    val END_REASON: AttributeKey<String> = AttributeKey.stringKey("media.session.end.reason")

    /**
     * Discriminator of the short `media.segment` spans: one value per QoE callback
     * (`playback.start`, `variant.changed`, `buffer.level`, `rebuffer.start`, `rebuffer.end`,
     * `dropped.frames`, `error`, `seek`). Project-local, not semconv.
     */
    val EVENT: AttributeKey<String> = AttributeKey.stringKey("media.event")
}
