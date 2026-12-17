package com.hfrc.ottnavigator.uhdextreme.uhd.capability

/**
 * One capability reading, with the "cannot answer" states modelled explicitly.
 *
 * The three states exist so the rest of the app can never mistake a missing measurement for a
 * capability: [Measured] carries a value that was actually read, [NotAvailable] is a real N/D (the
 * device or the build cannot do this), [Unknown] means the probe could not measure it. Neither of
 * the last two carries a value, so no caller can read a fabricated 0 or a fabricated "PASS".
 */
sealed interface Fact<out T> {
    /** The platform answered, and this is what it said. */
    data class Measured<T>(val value: T) : Fact<T>

    /** The platform answered "no": not applicable / not supported on this device. */
    data class NotAvailable(val reason: String) : Fact<Nothing>

    /** The probe could not measure it (no context, driver returned nothing, call threw). */
    data class Unknown(val reason: String) : Fact<Nothing>
}

/** The measured value, or null for both N/D and UNKNOWN. Never a default. */
fun <T> Fact<T>.valueOrNull(): T? = (this as? Fact.Measured)?.value

/** True only when the platform actually answered with a value. */
fun Fact<*>.isMeasured(): Boolean = this is Fact.Measured

/** Depth of a measurement in pixels that counts as 4K UHD. */
const val UHD_WIDTH: Int = 3840
const val UHD_HEIGHT: Int = 2160

/**
 * One video codec as the platform declares it. Bounds are the codec's own declaration; a codec that
 * does not declare a bound never appears here with a guessed one.
 */
data class VideoCodecFact(
    val componentName: String,
    val mime: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFps: Int,
    val hardwareAccelerated: Boolean,
) {
    init {
        require(componentName.isNotBlank()) { "a codec needs a component name" }
        require(maxWidth > 0 && maxHeight > 0) { "declared bounds must be positive, got ${maxWidth}x$maxHeight" }
    }

    /** Whether this codec's declaration reaches 3840x2160. */
    val reachesUhd: Boolean get() = maxWidth >= UHD_WIDTH && maxHeight >= UHD_HEIGHT
}

/** Where the codec declarations come from. Injected so tests never touch MediaCodecList. */
interface CodecSource {
    fun videoEncoders(): List<VideoCodecFact>
    fun videoDecoders(): List<VideoCodecFact>
}

/** One 3840x2160 framebuffer check with the exact texture format that was allocated. */
data class FboCheck(
    val label: String,
    val internalFormat: Int,
    val format: Int,
    val type: Int,
    val status: Int,
    val complete: Boolean,
)

/** What a GL context reported. Null fields mean "this source could not read it". */
data class GlFacts(
    val maxTextureSize: Int?,
    val extensions: Set<String>?,
    val error: String? = null,
    val maxViewportDims: List<Int>? = null,
    val fbo4kChecks: List<FboCheck>? = null,
    val glVersion: String? = null,
)

/** Where the GL facts come from. */
fun interface GlSource {
    fun read(): GlFacts
}

/** Free/total memory as the platform reports it, or the error that prevented reading it. */
data class MemoryFacts(
    val freeBytes: Long?,
    val totalBytes: Long?,
    val lowMemory: Boolean?,
    val error: String? = null,
)

/** Where the memory facts come from. */
fun interface MemorySource {
    fun read(): MemoryFacts
}

/** A measured memory reading. */
data class MemoryReading(
    val freeBytes: Long,
    val totalBytes: Long,
    val lowMemory: Boolean,
) {
    init {
        require(freeBytes >= 0) { "free memory cannot be negative" }
        require(totalBytes >= 0) { "total memory cannot be negative" }
    }
}

/**
 * The GL extensions that decide whether an on-device 4K shader ladder is even possible.
 *
 * Kept as data so the report can say which ones were present and which were not, instead of a
 * single opaque "GL ok".
 */
object RelevantGlExtensions {
    const val FLOAT_COLOR_BUFFER: String = "GL_EXT_color_buffer_float"
    const val TEXTURE_FLOAT: String = "GL_OES_texture_float"
    const val TEXTURE_FLOAT_LINEAR: String = "GL_OES_texture_float_linear"
    const val ANISOTROPIC: String = "GL_EXT_texture_filter_anisotropic"
    const val YUV_TARGET: String = "GL_EXT_YUV_target"

    val ALL: List<String> = listOf(
        FLOAT_COLOR_BUFFER,
        TEXTURE_FLOAT,
        TEXTURE_FLOAT_LINEAR,
        ANISOTROPIC,
        YUV_TARGET,
    )
}

/**
 * Everything the probe could establish, each fact in its own state.
 *
 * There is deliberately **no** `supported` / `pass` / `canDo4k` boolean anywhere in this type: the
 * report answers "what did the platform say", and the decision to promise anything belongs to the
 * caller that owns the spec.
 */
data class UhdCapabilityReport(
    /** Largest video *encoder* that reaches 3840x2160, or N/D / UNKNOWN with the reason. */
    val encode4k: Fact<VideoCodecFact>,
    /** Largest video *decoder* that reaches 3840x2160 - decode-only is a different answer. */
    val decode4k: Fact<VideoCodecFact>,
    /** `GL_MAX_TEXTURE_SIZE`, the ceiling any GPU upscale path has to respect. */
    val maxTextureSize: Fact<Int>,
    /** Every extension string the context reported; empty set is a real measurement. */
    val glExtensions: Fact<Set<String>>,
    /** The relevant extensions only, each true/false, when the extension list was readable. */
    val relevantExtensions: Fact<Map<String, Boolean>>,
    /** Free/total memory at probe time. */
    val memory: Fact<MemoryReading>,
    /** `GL_MAX_VIEWPORT_DIMS` [width, height], or N/D/UNKNOWN. */
    val maxViewportDims: Fact<List<Int>> = Fact.Unknown("GL_MAX_VIEWPORT_DIMS was not measured"),
    /** One check per real 4K texture format; null/UNKNOWN means no GL context answered. */
    val fbo4k: Fact<List<FboCheck>> = Fact.Unknown("4K FBO completeness was not measured"),
    /** True only when at least one real format returned GL_FRAMEBUFFER_COMPLETE. */
    val fbo4kSupported: Boolean? = null,
    /** The format label that completed, when any did. */
    val fbo4kPreferred: String? = null,
    /** GL_VERSION string; reports ES2/ES3 and driver identity. */
    val glVersion: String? = null,
    /** True when at least one fact was actually measured. */
    val anyMeasured: Boolean,
)

/**
 * The pure capability probe for SPEC-INAPP-4K.
 *
 * Every source is injected; the Android defaults live in [android]. The probe never throws: a
 * source that fails becomes [Fact.Unknown] with its reason, and a source that answers "no" becomes
 * [Fact.NotAvailable]. It never decides by device model.
 */
class UhdCapabilityProbe(
    private val codecs: CodecSource,
    private val gl: GlSource,
    private val memory: MemorySource,
) {
    /** Run all three sources and fold them into one report. */
    fun probe(): UhdCapabilityReport {
        val encoders = safely("video encoders") { codecs.videoEncoders() }
        val decoders = safely("video decoders") { codecs.videoDecoders() }
        val glFacts = try {
            gl.read()
        } catch (t: Throwable) {
            GlFacts(maxTextureSize = null, extensions = null, error = t.javaClass.simpleName)
        }
        val memFacts = try {
            memory.read()
        } catch (t: Throwable) {
            MemoryFacts(freeBytes = null, totalBytes = null, lowMemory = null, error = t.javaClass.simpleName)
        }

        val encode4k = pickUhd("encoder", encoders)
        val decode4k = pickUhd("decoder", decoders)
        val maxTexture = textureSize(glFacts)
        val extensions = extensionSet(glFacts)
        val relevant = relevantExtensions(extensions)
        val viewport = viewportDims(glFacts)
        val fbo = fboChecks(glFacts)
        val fboSupported = fbo.valueOrNull()?.any { it.complete }
        val fboPreferred = fbo.valueOrNull()?.firstOrNull { it.complete }?.label
        val mem = memoryReading(memFacts)

        val facts: List<Fact<*>> = listOf(
            encode4k,
            decode4k,
            maxTexture,
            extensions,
            relevant,
            viewport,
            fbo,
            mem,
        )
        return UhdCapabilityReport(
            encode4k = encode4k,
            decode4k = decode4k,
            maxTextureSize = maxTexture,
            glExtensions = extensions,
            relevantExtensions = relevant,
            maxViewportDims = viewport,
            fbo4k = fbo,
            fbo4kSupported = fboSupported,
            fbo4kPreferred = fboPreferred,
            glVersion = glFacts.glVersion,
            memory = mem,
            anyMeasured = facts.any { it.isMeasured() },
        )
    }

    private fun viewportDims(facts: GlFacts): Fact<List<Int>> {
        val dims = facts.maxViewportDims
        return when {
            dims == null -> Fact.Unknown(
                "GL_MAX_VIEWPORT_DIMS was not readable" + (facts.error?.let { ": $it" } ?: ""),
            )
            dims.size < 2 || dims[0] <= 0 || dims[1] <= 0 ->
                Fact.Unknown("GL_MAX_VIEWPORT_DIMS returned $dims")
            else -> Fact.Measured(listOf(dims[0], dims[1]))
        }
    }

    private fun fboChecks(facts: GlFacts): Fact<List<FboCheck>> {
        val checks = facts.fbo4kChecks
        return if (checks == null) {
            Fact.Unknown(
                "3840x2160 FBO completeness was not readable" +
                    (facts.error?.let { ": $it" } ?: ""),
            )
        } else {
            Fact.Measured(checks)
        }
    }

    private fun <T> safely(what: String, block: () -> List<T>): Fact<List<T>> = try {
        val v = block()
        if (v.isEmpty()) Fact.NotAvailable("no $what declared") else Fact.Measured(v)
    } catch (t: Throwable) {
        Fact.Unknown("$what could not be read: ${t.javaClass.simpleName}")
    }

    /**
     * The largest codec of [kind] that reaches 4K, as a fact.
     *
     * The reason distinguishes the two interesting negatives: "nothing declared" (N/D) and
     * "declared but smaller than 4K" (N/D with the largest size), so a 1080p encoder is never
     * mistaken for a missing one - and never reported as 4K.
     */
    private fun pickUhd(kind: String, declared: Fact<List<VideoCodecFact>>): Fact<VideoCodecFact> =
        when (declared) {
            is Fact.Unknown -> Fact.Unknown(declared.reason)
            is Fact.NotAvailable -> Fact.NotAvailable("no video $kind declared: ${declared.reason}")
            is Fact.Measured -> {
                val list = declared.value
                val uhd = list.filter { it.reachesUhd }.maxByOrNull { it.maxWidth.toLong() * it.maxHeight }
                if (uhd != null) {
                    Fact.Measured(uhd)
                } else {
                    val biggest = list.maxByOrNull { it.maxWidth.toLong() * it.maxHeight }
                    Fact.NotAvailable(
                        "no video $kind reaches ${UHD_WIDTH}x$UHD_HEIGHT; largest declared is " +
                            "${biggest?.maxWidth}x${biggest?.maxHeight}",
                    )
                }
            }
        }

    private fun textureSize(facts: GlFacts): Fact<Int> {
        val v = facts.maxTextureSize
        return when {
            v == null -> Fact.Unknown(
                "GL_MAX_TEXTURE_SIZE was not readable" + (facts.error?.let { ": $it" } ?: " (no current GL context)"),
            )
            v <= 0 -> Fact.Unknown("GL_MAX_TEXTURE_SIZE returned $v, which is not a texture limit")
            else -> Fact.Measured(v)
        }
    }

    private fun extensionSet(facts: GlFacts): Fact<Set<String>> {
        val set = facts.extensions
        return if (set == null) {
            Fact.Unknown("GL extensions were not readable" + (facts.error?.let { ": $it" } ?: ""))
        } else {
            Fact.Measured(set)
        }
    }

    private fun relevantExtensions(extensions: Fact<Set<String>>): Fact<Map<String, Boolean>> =
        when (extensions) {
            is Fact.Measured -> Fact.Measured(
                RelevantGlExtensions.ALL.associateWith { extensions.value.contains(it) },
            )
            is Fact.Unknown -> Fact.Unknown(extensions.reason)
            is Fact.NotAvailable -> Fact.NotAvailable(extensions.reason)
        }

    private fun memoryReading(facts: MemoryFacts): Fact<MemoryReading> {
        val free = facts.freeBytes
        val total = facts.totalBytes
        val low = facts.lowMemory
        return when {
            free == null || total == null || low == null -> Fact.Unknown(
                "memory could not be read" + (facts.error?.let { ": $it" } ?: ""),
            )
            free < 0 || total < 0 -> Fact.Unknown("memory reported negative values (free=$free total=$total)")
            else -> Fact.Measured(MemoryReading(free, total, low))
        }
    }

    companion object {
        /** The Android-backed probe. All three sources read real platform data. */
        fun android(context: android.content.Context): UhdCapabilityProbe = UhdCapabilityProbe(
            codecs = MediaCodecCodecSource(),
            gl = GlEsGlSource(),
            memory = ActivityManagerMemorySource(context.applicationContext),
        )
    }
}

/**
 * Reads video encoders and decoders from [android.media.MediaCodecList] with ALL_CODECS.
 *
 * A codec that throws while its capabilities are read is skipped, never guessed: skipping can only
 * make the report more conservative (fewer declared codecs), never more optimistic.
 */
class MediaCodecCodecSource : CodecSource {

    override fun videoEncoders(): List<VideoCodecFact> = read(encoder = true)

    override fun videoDecoders(): List<VideoCodecFact> = read(encoder = false)

    private fun read(encoder: Boolean): List<VideoCodecFact> {
        val out = ArrayList<VideoCodecFact>()
        val list = android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS)
        for (info in list.codecInfos) {
            if (info.isEncoder != encoder) continue
            for (mime in info.supportedTypes) {
                if (!mime.startsWith("video/")) continue
                try {
                    val caps = info.getCapabilitiesForType(mime).videoCapabilities ?: continue
                    val w = caps.supportedWidths.upper
                    val h = caps.supportedHeights.upper
                    if (w <= 0 || h <= 0) continue
                    out += VideoCodecFact(
                        componentName = info.name,
                        mime = mime,
                        maxWidth = w,
                        maxHeight = h,
                        maxFps = caps.supportedFrameRates.upper.toInt(),
                        hardwareAccelerated = info.isHardwareAccelerated,
                    )
                } catch (_: Throwable) {
                    // Skip this codec: an unreadable capability is not a capability.
                }
            }
        }
        return out
    }
}

/**
 * Reads GL facts from the current context.
 *
 * Without a current EGL context every call returns 0 / null, which is why the probe maps 0 to
 * [Fact.Unknown] instead of "max texture size 0".
 */
class GlEsGlSource : GlSource {
    override fun read(): GlFacts {
        val current = readCurrent()
        if (current.maxTextureSize != null) return current
        // No EGL context exists on the startup worker. Create a tiny offscreen ES2 context so
        // GL_MAX_TEXTURE_SIZE is actually measured instead of returning a fabricated 0.
        return readOffscreen() ?: current
    }

    private fun readCurrent(): GlFacts {
        val size = IntArray(1)
        var error: String? = null
        try {
            android.opengl.GLES20.glGetIntegerv(android.opengl.GLES20.GL_MAX_TEXTURE_SIZE, size, 0)
        } catch (t: Throwable) {
            error = t.javaClass.simpleName
        }
        val hasContext = size[0] > 0
        val extensions = if (hasContext) {
            try {
                android.opengl.GLES20.glGetString(android.opengl.GLES20.GL_EXTENSIONS)
                    ?.split(' ')
                    ?.filter { it.isNotBlank() }
                    ?.toSet()
            } catch (t: Throwable) {
                error = error ?: t.javaClass.simpleName
                null
            }
        } else {
            null
        }
        val viewport = if (hasContext) readViewport() else null
        val glVersion = if (hasContext) {
            try {
                android.opengl.GLES20.glGetString(android.opengl.GLES20.GL_VERSION)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
        return GlFacts(
            maxTextureSize = if (hasContext) size[0] else null,
            extensions = extensions,
            error = error,
            maxViewportDims = viewport,
            glVersion = glVersion,
        )
    }

    private fun readViewport(): List<Int>? {
        return try {
            val viewport = IntArray(2)
            android.opengl.GLES20.glGetIntegerv(0x0D3A, viewport, 0) // GL_MAX_VIEWPORT_DIMS
            if (viewport[0] > 0 && viewport[1] > 0) {
                listOf(viewport[0], viewport[1])
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Allocate a real 3840x2160 color texture and attach it to an FBO for each candidate format.
     * The status is the driver's answer; an unsupported internal format is incomplete, not a crash.
     */
    private fun readFboChecks(): List<FboCheck> {
        val formats = listOf(
            Triple("RGBA8", 0x8058, 0x1401),
            Triple("RGBA1010102", 0x8059, 0x8368),
            Triple("R11F_G11F_B10F", 0x8C3A, 0x8C3B),
        )
        return formats.map { (label, internalFormat, type) ->
            checkFbo(label, internalFormat, type)
        }
    }

    private fun checkFbo(label: String, internalFormat: Int, type: Int): FboCheck {
        val format = if (internalFormat == 0x8C3A) 0x1907 else 0x1908 // GL_RGB / GL_RGBA
        val texture = IntArray(1)
        val framebuffer = IntArray(1)
        return try {
            android.opengl.GLES20.glGenTextures(1, texture, 0)
            android.opengl.GLES20.glBindTexture(android.opengl.GLES20.GL_TEXTURE_2D, texture[0])
            android.opengl.GLES20.glTexImage2D(
                android.opengl.GLES20.GL_TEXTURE_2D,
                0,
                internalFormat,
                UHD_WIDTH,
                UHD_HEIGHT,
                0,
                format,
                type,
                null,
            )
            android.opengl.GLES20.glGenFramebuffers(1, framebuffer, 0)
            android.opengl.GLES20.glBindFramebuffer(android.opengl.GLES20.GL_FRAMEBUFFER, framebuffer[0])
            android.opengl.GLES20.glFramebufferTexture2D(
                android.opengl.GLES20.GL_FRAMEBUFFER,
                android.opengl.GLES20.GL_COLOR_ATTACHMENT0,
                android.opengl.GLES20.GL_TEXTURE_2D,
                texture[0],
                0,
            )
            val status = android.opengl.GLES20.glCheckFramebufferStatus(
                android.opengl.GLES20.GL_FRAMEBUFFER,
            )
            FboCheck(
                label = label,
                internalFormat = internalFormat,
                format = format,
                type = type,
                status = status,
                complete = status == android.opengl.GLES20.GL_FRAMEBUFFER_COMPLETE,
            )
        } catch (t: Throwable) {
            FboCheck(
                label = label,
                internalFormat = internalFormat,
                format = format,
                type = type,
                status = -1,
                complete = false,
            )
        } finally {
            try {
                android.opengl.GLES20.glBindFramebuffer(android.opengl.GLES20.GL_FRAMEBUFFER, 0)
                if (framebuffer[0] != 0) {
                    android.opengl.GLES20.glDeleteFramebuffers(1, framebuffer, 0)
                }
                if (texture[0] != 0) {
                    android.opengl.GLES20.glDeleteTextures(1, texture, 0)
                }
            } catch (_: Throwable) {
                // Best-effort cleanup; the status was already captured.
            }
        }
    }

    private fun readOffscreen(): GlFacts? {
        var display: android.opengl.EGLDisplay? = null
        var context: android.opengl.EGLContext? = null
        var surface: android.opengl.EGLSurface? = null
        return try {
            display = android.opengl.EGL14.eglGetDisplay(android.opengl.EGL14.EGL_DEFAULT_DISPLAY)
            if (display == android.opengl.EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!android.opengl.EGL14.eglInitialize(display, version, 0, version, 1)) return null
            val configAttrs = intArrayOf(
                android.opengl.EGL14.EGL_RENDERABLE_TYPE,
                android.opengl.EGL14.EGL_OPENGL_ES2_BIT,
                android.opengl.EGL14.EGL_SURFACE_TYPE,
                android.opengl.EGL14.EGL_PBUFFER_BIT,
                android.opengl.EGL14.EGL_RED_SIZE, 8,
                android.opengl.EGL14.EGL_GREEN_SIZE, 8,
                android.opengl.EGL14.EGL_BLUE_SIZE, 8,
                android.opengl.EGL14.EGL_ALPHA_SIZE, 8,
                android.opengl.EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val count = IntArray(1)
            if (!android.opengl.EGL14.eglChooseConfig(display, configAttrs, 0, configs, 0, 1, count, 0) || count[0] <= 0) {
                return null
            }
            val config = configs[0] ?: return null
            context = android.opengl.EGL14.eglCreateContext(
                display,
                config,
                android.opengl.EGL14.EGL_NO_CONTEXT,
                intArrayOf(android.opengl.EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, android.opengl.EGL14.EGL_NONE),
                0,
            )
            if (context == android.opengl.EGL14.EGL_NO_CONTEXT) {
                context = android.opengl.EGL14.eglCreateContext(
                    display,
                    config,
                    android.opengl.EGL14.EGL_NO_CONTEXT,
                    intArrayOf(android.opengl.EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, android.opengl.EGL14.EGL_NONE),
                    0,
                )
            }
            if (context == android.opengl.EGL14.EGL_NO_CONTEXT) return null
            surface = android.opengl.EGL14.eglCreatePbufferSurface(
                display,
                config,
                intArrayOf(
                    android.opengl.EGL14.EGL_WIDTH, 1,
                    android.opengl.EGL14.EGL_HEIGHT, 1,
                    android.opengl.EGL14.EGL_NONE,
                ),
                0,
            )
            if (surface == android.opengl.EGL14.EGL_NO_SURFACE) return null
            if (!android.opengl.EGL14.eglMakeCurrent(display, surface, surface, context)) return null
            val size = IntArray(1)
            android.opengl.GLES20.glGetIntegerv(android.opengl.GLES20.GL_MAX_TEXTURE_SIZE, size, 0)
            val extensions = android.opengl.GLES20.glGetString(android.opengl.GLES20.GL_EXTENSIONS)
                ?.split(' ')
                ?.filter { it.isNotBlank() }
                ?.toSet()
            val glVersion = android.opengl.GLES20.glGetString(android.opengl.GLES20.GL_VERSION)
            GlFacts(
                maxTextureSize = if (size[0] > 0) size[0] else null,
                extensions = extensions,
                error = null,
                maxViewportDims = readViewport(),
                fbo4kChecks = readFboChecks(),
                glVersion = glVersion,
            )
        } catch (t: Throwable) {
            GlFacts(maxTextureSize = null, extensions = null, error = t.javaClass.simpleName)
        } finally {
            try {
                if (display != null && display != android.opengl.EGL14.EGL_NO_DISPLAY) {
                    android.opengl.EGL14.eglMakeCurrent(
                        display,
                        android.opengl.EGL14.EGL_NO_SURFACE,
                        android.opengl.EGL14.EGL_NO_SURFACE,
                        android.opengl.EGL14.EGL_NO_CONTEXT,
                    )
                    if (surface != null && surface != android.opengl.EGL14.EGL_NO_SURFACE) {
                        android.opengl.EGL14.eglDestroySurface(display, surface)
                    }
                    if (context != null && context != android.opengl.EGL14.EGL_NO_CONTEXT) {
                        android.opengl.EGL14.eglDestroyContext(display, context)
                    }
                    android.opengl.EGL14.eglTerminate(display)
                }
            } catch (_: Throwable) {
                // Cleanup is best effort; the measured value is already captured.
            }
        }
    }
}

/** Reads free/total memory from [android.app.ActivityManager.MemoryInfo]. */
class ActivityManagerMemorySource(private val context: android.content.Context) : MemorySource {
    override fun read(): MemoryFacts {
        return try {
            val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE)
                as? android.app.ActivityManager
                ?: return MemoryFacts(null, null, null, error = "ActivityManager unavailable")
            val info = android.app.ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            MemoryFacts(
                freeBytes = info.availMem,
                totalBytes = info.totalMem,
                lowMemory = info.lowMemory,
            )
        } catch (t: Throwable) {
            MemoryFacts(null, null, null, error = t.javaClass.simpleName)
        }
    }
}