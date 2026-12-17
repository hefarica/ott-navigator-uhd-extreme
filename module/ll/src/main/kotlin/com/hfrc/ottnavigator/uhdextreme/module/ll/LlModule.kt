package com.hfrc.ottnavigator.uhdextreme.module.ll

/**
 * Identity of the `:module:ll` module.
 *
 * The live/low-latency API lives next to this object:
 * - [LlProfile] / [LiveConfigFactory]: the LL and stable profiles and their Media3
 *   `MediaItem.LiveConfiguration`;
 * - [HlsPlaylistParser] / [DashManifestParser]: the manifest subset the live policy reads;
 * - [LatencyCalculator]: latency from the manifest edge and the player position, with an
 *   explicit unknown when the data is insufficient.
 *
 * The module is not wired into the player here: playback integration is owned by the app task.
 */
object LlModule {
    /** The module id declared by the Gradle wiring. */
    const val MODULE_ID: String = "module-ll"
}
