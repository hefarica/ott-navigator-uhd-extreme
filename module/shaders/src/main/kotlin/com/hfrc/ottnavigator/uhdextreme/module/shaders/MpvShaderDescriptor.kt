package com.hfrc.ottnavigator.uhdextreme.module.shaders

/**
 * The mpv/libplacebo rendering plan derived from one [ShaderChain].
 *
 * @property glslShaders the `--glsl-shaders` list, in chain order, as asset-relative paths
 *   (Anime4K upscale/restore and the in-house mpv RCAS adaptation; all mpv user-shader files).
 * @property vfChain the FFmpeg/mpv `--vf` filters, in order, with every caller-supplied
 *   existing filter preserved ahead of the chain filters and never duplicated.
 * @property options the mpv options the chain needs where a filter is not the right tool
 *   (tone mapping, dither depth).
 * @property unrepresentablePasses passes this descriptor had to skip, with the reason the
 *   caller shows; empty when every pass maps.
 */
data class MpvShaderPlan(
    val glslShaders: List<String>,
    val vfChain: List<String>,
    val options: Map<String, String>,
    val unrepresentablePasses: List<ShaderPass>,
)

/**
 * Emits the mpv/libplacebo descriptor for a [ShaderChain].
 *
 * This is a text/option plan only: the native engine arrives with its own task, and this class
 * never launches mpv. Mapping:
 * - `xN SR` -> the vendored Anime4K upscale user shader in `--glsl-shaders` (the mpv sampler
 *   does the fractional scale for x1.5/x2.7/x4);
 * - `detail synthesis` -> the vendored Anime4K restore user shader;
 * - `CAS` -> the FFmpeg `cas` filter (the existing FFmpeg filter behaviour is kept, not
 *   replaced); `RCAS` -> the in-house mpv RCAS adaptation;
 * - `deband` -> the FFmpeg `deband` filter;
 * - `tone-map PQ to HLG` / `... to HDR10` -> `tone-mapping` + `target-trc` options;
 * - `dither` -> the `dither-depth=auto` option.
 *
 * Existing `vf` entries are preserved verbatim and ahead of the generated ones, so a caller that
 * already normalises the pixel format keeps that behaviour.
 */
object MpvShaderDescriptor {

    /** Build the descriptor for [chain]; [existingVf] is preserved, never dropped. */
    fun describe(chain: ShaderChain, existingVf: List<String> = emptyList()): MpvShaderPlan {
        val glsl = mutableListOf<String>()
        // Start from the caller's filters so they stay first and cannot be duplicated.
        val vf = existingVf.toMutableList()
        val options = linkedMapOf<String, String>()
        val unrepresentable = mutableListOf<ShaderPass>()

        for (pass in chain.passes) {
            when (pass.kind) {
                ShaderPassKind.SR_UPSCALE -> glsl += ShaderAssets.assetPath(ShaderAssets.ANIME4K_UPSCALE)
                ShaderPassKind.DETAIL_SYNTHESIS -> glsl += ShaderAssets.assetPath(ShaderAssets.ANIME4K_RESTORE)
                ShaderPassKind.SHARPEN_CAS -> addVf(
                    vf,
                    "lavfi=[cas=strength=" + ShaderTuning.MPV_CAS_STRENGTH + ":planes=1]",
                )
                ShaderPassKind.SHARPEN_RCAS -> glsl += ShaderAssets.assetPath(ShaderAssets.MPV_RCAS)
                ShaderPassKind.DEBAND -> addVf(vf, "deband")
                ShaderPassKind.TONE_MAP_PQ_TO_HLG -> {
                    options["tone-mapping"] = "bt.2446a"
                    options["target-trc"] = "hlg"
                }
                ShaderPassKind.TONE_MAP_PQ_TO_HDR10 -> {
                    options["tone-mapping"] = "bt.2446a"
                    options["target-trc"] = "pq"
                }
                ShaderPassKind.DITHER -> options["dither-depth"] = "auto"
            }
        }

        return MpvShaderPlan(
            glslShaders = glsl,
            vfChain = vf,
            options = options,
            unrepresentablePasses = unrepresentable,
        )
    }

    private fun addVf(target: MutableList<String>, filter: String) {
        if (filter !in target) target += filter
    }
}
