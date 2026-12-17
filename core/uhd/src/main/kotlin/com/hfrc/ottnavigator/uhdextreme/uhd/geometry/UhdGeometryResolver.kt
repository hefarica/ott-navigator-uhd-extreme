package com.hfrc.ottnavigator.uhdextreme.uhd.geometry

/**
 * Geometry contract from SPEC-INAPP-4K §4.
 *
 * Decisions use integer/Long cross-products only: SAR/DAR are corrected to square pixels before
 * any ladder step, the active region is centred on the canvas, and non-16:9 sources are
 * pillarboxed or letterboxed instead of stretched. No android.* API is used here.
 */
data class AspectRatio(val numerator: Int, val denominator: Int) {
    init {
        require(numerator > 0 && denominator > 0) { "aspect ratio terms must be positive" }
    }

    /** Reporting/assertion helper only; geometry decisions use integer cross-products. */
    val ratio: Double get() = numerator.toDouble() / denominator.toDouble()

    companion object {
        fun of(width: Int, height: Int): AspectRatio {
            require(width > 0 && height > 0) { "aspect terms must be positive" }
            val gcd = gcd(width, height)
            return AspectRatio(width / gcd, height / gcd)
        }

        private fun gcd(a: Int, b: Int): Int {
            var x = a
            var y = b
            while (y != 0) {
                val t = x % y
                x = y
                y = t
            }
            return x
        }
    }
}

enum class UhdBand(val label: String, val minimumStages: Int) {
    P0("P0", 0),
    P1("P1", 1),
    P2("P2", 1),
    P3("P3", 2),
    P4("P4", 2),
    P5("P5", 2),
    P5_5("P5.5", 3),
}

data class UhdSource(
    val widthPx: Int,
    val heightPx: Int,
    val sar: AspectRatio = AspectRatio(1, 1),
    /** Optional container DAR; it wins over SAR when present. */
    val dar: AspectRatio? = null,
) {
    init {
        require(widthPx > 0 && heightPx > 0) { "source dimensions must be positive" }
    }
}

data class ActiveRegion(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    init {
        require(x >= 0 && y >= 0 && width > 0 && height > 0) { "invalid active region" }
    }
}

data class UhdScaleStep(
    val fromWidth: Int,
    val fromHeight: Int,
    val toWidth: Int,
    val toHeight: Int,
) {
    init {
        require(fromWidth > 0 && fromHeight > 0 && toWidth > 0 && toHeight > 0) {
            "invalid scale step"
        }
        require(toWidth >= fromWidth && toHeight >= fromHeight) { "ladder must not downscale" }
        require(toWidth.toLong() <= fromWidth.toLong() * 2L) {
            "x factor exceeds the 2x per-axis limit"
        }
        require(toHeight.toLong() <= fromHeight.toLong() * 2L) {
            "y factor exceeds the 2x per-axis limit"
        }
    }

    val xFactor: Double get() = toWidth.toDouble() / fromWidth.toDouble()
    val yFactor: Double get() = toHeight.toDouble() / fromHeight.toDouble()
}

data class UhdGeometryPlan(
    val source: UhdSource,
    val squareWidth: Int,
    val squareHeight: Int,
    val dar: AspectRatio,
    val band: UhdBand,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val activeRegion: ActiveRegion,
    val pillarboxPx: Int,
    val letterboxPx: Int,
    val ladder: List<UhdScaleStep>,
) {
    val stages: Int get() = ladder.size
    /** The ladder always targets the active region, so no axis is stretched. */
    val stretched: Boolean get() = false
}

object UhdGeometryResolver {

    const val CANVAS_WIDTH: Int = 3840
    const val CANVAS_HEIGHT: Int = 2160

    fun resolve(
        source: UhdSource,
        canvasWidth: Int = CANVAS_WIDTH,
        canvasHeight: Int = CANVAS_HEIGHT,
    ): UhdGeometryPlan {
        require(canvasWidth > 0 && canvasHeight > 0) { "canvas must be positive" }
        val squareWidth: Int
        val squareHeight: Int
        val dar: AspectRatio
        if (source.dar != null) {
            // DAR from the container is authoritative; derive square width from it.
            dar = source.dar
            squareHeight = source.heightPx
            squareWidth = floorPositive(
                source.heightPx.toLong() * dar.numerator,
                dar.denominator.toLong(),
            )
        } else if (source.sar.numerator != source.sar.denominator) {
            squareWidth = floorPositive(
                source.widthPx.toLong() * source.sar.numerator,
                source.sar.denominator.toLong(),
            )
            squareHeight = source.heightPx
            dar = AspectRatio.of(squareWidth, squareHeight)
        } else {
            squareWidth = source.widthPx
            squareHeight = source.heightPx
            dar = AspectRatio.of(squareWidth, squareHeight)
        }
        val effectiveDar = snapDarToCanvas(dar, canvasWidth, canvasHeight)
        val active = activeRegion(effectiveDar, canvasWidth, canvasHeight)
        requireDarWithinTolerance(active, effectiveDar)
        val band = bandFor(squareHeight)
        val ladder = buildLadder(squareWidth, squareHeight, active.width, active.height, band)
        return UhdGeometryPlan(
            source = source,
            squareWidth = squareWidth,
            squareHeight = squareHeight,
            dar = effectiveDar,
            band = band,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            activeRegion = active,
            pillarboxPx = if (active.width < canvasWidth) (canvasWidth - active.width) / 2 else 0,
            letterboxPx = if (active.height < canvasHeight) (canvasHeight - active.height) / 2 else 0,
            ladder = ladder,
        )
    }

    /**
     * Snap a DAR within 0.1% of the canvas ratio to the exact canvas ratio. This turns a rounded
     * 854x480 panel stream (1.7792) into 16:9 instead of an accidental 2158-line active region.
     */
    private fun snapDarToCanvas(dar: AspectRatio, canvasWidth: Int, canvasHeight: Int): AspectRatio {
        val diff = kotlin.math.abs(
            dar.numerator.toLong() * canvasHeight - canvasWidth.toLong() * dar.denominator,
        )
        val reference = canvasWidth.toLong() * dar.denominator
        return if (diff * 1000L <= reference) {
            AspectRatio.of(canvasWidth, canvasHeight)
        } else {
            dar
        }
    }

    fun bandFor(sourceHeight: Int): UhdBand = when {
        sourceHeight >= 2160 -> UhdBand.P0
        sourceHeight >= 1440 -> UhdBand.P1
        sourceHeight >= 1080 -> UhdBand.P2
        sourceHeight >= 720 -> UhdBand.P3
        sourceHeight >= 576 -> UhdBand.P4
        sourceHeight >= 480 -> UhdBand.P5
        else -> UhdBand.P5_5
    }

    /**
     * The DAR comparison is a cross-product:
     * `dar.num * canvas.height <= canvas.width * dar.den` means height dominates (pillarbox).
     * Prefer an even integer dimension; an odd one is used only when even values drift past 0.5%.
     */
    private fun activeRegion(dar: AspectRatio, canvasWidth: Int, canvasHeight: Int): ActiveRegion {
        val canvasCross = canvasWidth.toLong() * dar.denominator
        val darCross = canvasHeight.toLong() * dar.numerator
        return if (darCross <= canvasCross) {
            val width = fitActiveWidth(
                canvasHeight.toLong() * dar.numerator,
                dar.denominator.toLong(),
                dar,
                canvasHeight,
                canvasWidth,
            )
            ActiveRegion(
                x = (canvasWidth - width) / 2,
                y = 0,
                width = width,
                height = canvasHeight,
            )
        } else {
            val height = fitActiveHeight(
                canvasWidth.toLong() * dar.denominator,
                dar.numerator.toLong(),
                dar,
                canvasWidth,
                canvasHeight,
            )
            ActiveRegion(
                x = 0,
                y = (canvasHeight - height) / 2,
                width = canvasWidth,
                height = height,
            )
        }
    }

    private fun fitActiveWidth(
        numerator: Long,
        denominator: Long,
        dar: AspectRatio,
        canvasHeight: Int,
        limit: Int,
    ): Int {
        val floor = (numerator / denominator).toInt()
        val candidates = (floor - 2..floor + 2).filter { it in 2..limit }
        val even = candidates.filter { it % 2 == 0 && widthDarOk(it, canvasHeight, dar) }
        val odd = candidates.filter { it % 2 != 0 && widthDarOk(it, canvasHeight, dar) }
        return (even + odd).minByOrNull { kotlin.math.abs(it - floor) }
            ?: floor.coerceIn(2, limit)
    }

    private fun fitActiveHeight(
        numerator: Long,
        denominator: Long,
        dar: AspectRatio,
        canvasWidth: Int,
        limit: Int,
    ): Int {
        val floor = (numerator / denominator).toInt()
        val candidates = (floor - 2..floor + 2).filter { it in 2..limit }
        val even = candidates.filter { it % 2 == 0 && heightDarOk(it, canvasWidth, dar) }
        val odd = candidates.filter { it % 2 != 0 && heightDarOk(it, canvasWidth, dar) }
        return (even + odd).minByOrNull { kotlin.math.abs(it - floor) }
            ?: floor.coerceIn(2, limit)
    }

    private fun widthDarOk(width: Int, canvasHeight: Int, dar: AspectRatio): Boolean {
        val error = kotlin.math.abs(
            width.toLong() * dar.denominator - canvasHeight.toLong() * dar.numerator,
        )
        return error * 1000L <= canvasHeight.toLong() * dar.numerator * 5L
    }

    private fun heightDarOk(height: Int, canvasWidth: Int, dar: AspectRatio): Boolean {
        val error = kotlin.math.abs(
            canvasWidth.toLong() * dar.denominator - height.toLong() * dar.numerator,
        )
        return error * 1000L <= height.toLong() * dar.numerator * 5L
    }

    private fun requireDarWithinTolerance(active: ActiveRegion, dar: AspectRatio) {
        // |active.w*dar.den - active.h*dar.num| / (active.h*dar.num) <= 0.5%.
        val error = kotlin.math.abs(
            active.width.toLong() * dar.denominator - active.height.toLong() * dar.numerator,
        )
        val reference = active.height.toLong() * dar.numerator
        require(error * 1000L <= reference * 5L) {
            "active region DAR drifted more than 0.5%: $active versus $dar"
        }
    }

    private fun buildLadder(
        startWidth: Int,
        startHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
        band: UhdBand,
    ): List<UhdScaleStep> {
        if (startWidth == targetWidth && startHeight == targetHeight) return emptyList()
        if (startWidth > targetWidth || startHeight > targetHeight) {
            // Already larger: no upscale ladder is required; never stretch/downscale here.
            return emptyList()
        }
        val needed = maxOf(
            stagesFor(startWidth, targetWidth),
            stagesFor(startHeight, targetHeight),
        )
        val stages = maxOf(band.minimumStages, needed, 1)
        val steps = ArrayList<UhdScaleStep>(stages)
        var currentWidth = startWidth
        var currentHeight = startHeight
        for (index in 1..stages) {
            val remaining = stages - index
            val divisor = 1L shl remaining
            val nextWidth = if (index == stages) {
                targetWidth
            } else {
                // Choose the smallest monotonic step that still leaves enough doubling
                // capacity for the remaining stages. This keeps every step <=2x and makes
                // the intermediate stage deterministic (720p: 1920x1080).
                val minimumNext = ceilDiv(targetWidth.toLong(), divisor)
                maxOf(currentWidth + 1, minimumNext)
                    .coerceAtMost(targetWidth)
                    .coerceAtMost(currentWidth * 2)
            }
            val nextHeight = if (index == stages) {
                targetHeight
            } else {
                val minimumNext = ceilDiv(targetHeight.toLong(), divisor)
                maxOf(currentHeight + 1, minimumNext)
                    .coerceAtMost(targetHeight)
                    .coerceAtMost(currentHeight * 2)
            }
            if (nextWidth == currentWidth && nextHeight == currentHeight) continue
            steps += UhdScaleStep(currentWidth, currentHeight, nextWidth, nextHeight)
            currentWidth = nextWidth
            currentHeight = nextHeight
        }
        return steps
    }

    /** Number of doublings needed so start*2^n >= target; integer-only decision. */
    private fun stagesFor(start: Int, target: Int): Int {
        if (start >= target) return 0
        var capacity = start.toLong()
        var stages = 0
        while (capacity < target) {
            capacity *= 2L
            stages++
            if (stages > 30) break
        }
        return stages
    }

    private fun floorPositive(numerator: Long, denominator: Long): Int =
        (numerator / denominator).toInt().coerceAtLeast(1)

    private fun ceilDiv(numerator: Long, denominator: Long): Int =
        ((numerator + denominator - 1L) / denominator).toInt()
}
