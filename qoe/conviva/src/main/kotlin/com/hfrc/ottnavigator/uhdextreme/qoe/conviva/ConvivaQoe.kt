package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Entry point of the Conviva QoE backend.
 *
 * Activation rules (all fail-safe, none throws):
 * 1. a non-blank customer key must resolve, either from the runtime encrypted store
 *    ([ConvivaKeyStore], highest priority) or from `BuildConfig.CONVIVA_CUSTOMER_KEY` fed by
 *    `keystore.properties`;
 * 2. `com.conviva.sensor.ConvivaSensor` must be on the runtime classpath (the proprietary AAR
 *    dropped into the gitignored `app/port/qoe/conviva/libs/`).
 *
 * When a prerequisite is missing the module stays disabled, keeps the [QoeSink] as
 * [com.hfrc.ottnavigator.uhdextreme.qoe.api.NoopSink], and reports the exact reason in
 * [ConvivaQoeHandle.diagnostics]. Nothing is logged with secret material.
 *
 * The app wiring task owns the handle lifecycle: build it only when Conviva is desired, register
 * `handle.sink` with the QoE dispatcher, and call [ConvivaQoeHandle.close] on shutdown.
 */
object ConvivaQoe {

    /** Default application name reported to Conviva. */
    const val DEFAULT_APPLICATION_NAME: String = "OTT Navigator UHD Extreme"

    /** FQCN of the proprietary sensor class the loader guard checks. */
    const val SENSOR_CLASS: String = "com.conviva.sensor.ConvivaSensor"

    /** Where the operator must drop the proprietary AAR (gitignored). */
    const val AAR_LOCATION: String = "app/port/qoe/conviva/libs/*.aar"

    /** Whether the proprietary Conviva classes are present on this runtime. */
    fun isSensorPresent(): Boolean {
        return try {
            Class.forName(SENSOR_CLASS, false, ConvivaQoe::class.java.classLoader)
            true
        } catch (t: Throwable) {
            false
        }
    }

    /** Production factory: runtime key store, BuildConfig key and the real classpath check. */
    fun create(
        keyStore: ConvivaKeyStore? = null,
        applicationName: String = DEFAULT_APPLICATION_NAME,
    ): ConvivaQoeHandle = createInternal(
        keyStore = keyStore,
        applicationName = applicationName,
        buildConfigKey = BuildConfig.CONVIVA_CUSTOMER_KEY,
        sensorPresent = isSensorPresent(),
    )

    /**
     * Testable factory. `buildConfigKey` and `sensorPresent` are explicit so a unit test can
     * cover every activation branch without the AAR or a committed key.
     */
    internal fun createInternal(
        keyStore: ConvivaKeyStore?,
        applicationName: String,
        buildConfigKey: String,
        sensorPresent: Boolean,
    ): ConvivaQoeHandle {
        val storeKey = keyStore?.customerKey()?.trim().orEmpty()
        val key = when {
            storeKey.isNotBlank() -> storeKey to ConvivaDiagnostics.KEY_SOURCE_RUNTIME_STORE
            buildConfigKey.trim().isNotBlank() ->
                buildConfigKey.trim() to ConvivaDiagnostics.KEY_SOURCE_BUILD_CONFIG

            else -> null to ConvivaDiagnostics.KEY_SOURCE_MISSING
        }
        val customerKey = key.first
        val keySource = key.second

        val missing = ArrayList<String>()
        if (customerKey.isNullOrBlank()) {
            missing.add(
                "missing customer key: set CONVIVA_CUSTOMER_KEY in keystore.properties " +
                    "(BuildConfig) or provide a runtime encrypted store",
            )
        }
        if (!sensorPresent) {
            missing.add("Conviva sensor AAR not present: drop it into " + AAR_LOCATION)
        }
        if (missing.isNotEmpty()) {
            return disabled(
                reason = missing.joinToString("; "),
                keySource = keySource,
                customerKeyConfigured = !customerKey.isNullOrBlank(),
                sensorPresent = sensorPresent,
            )
        }

        val sensor = try {
            ConvivaSdkSensorAdapter(customerKey!!, applicationName)
        } catch (t: Throwable) {
            // AAR present but initialized badly (version mismatch, missing native init, ...).
            LOG.log(Level.WARNING, "Conviva sensor initialization failed", t)
            return disabled(
                reason = "Conviva SDK failed to initialize: " + t.javaClass.simpleName,
                keySource = keySource,
                customerKeyConfigured = true,
                sensorPresent = true,
            )
        }

        val sink = ConvivaQoeSink(sensor, customerKey)
        return ConvivaQoeHandle(
            sink = sink,
            diagnostics = ConvivaDiagnostics(
                enabled = true,
                reason = "enabled",
                keySource = keySource,
                customerKeyConfigured = true,
                sensorClassesPresent = true,
            ),
            onClose = { sink.close() },
        )
    }

    private fun disabled(
        reason: String,
        keySource: String,
        customerKeyConfigured: Boolean,
        sensorPresent: Boolean,
    ): ConvivaQoeHandle = ConvivaQoeHandle(
        sink = com.hfrc.ottnavigator.uhdextreme.qoe.api.NoopSink,
        diagnostics = ConvivaDiagnostics(
            enabled = false,
            reason = reason,
            keySource = keySource,
            customerKeyConfigured = customerKeyConfigured,
            sensorClassesPresent = sensorPresent,
        ),
        onClose = {},
    )

    private val LOG: Logger = Logger.getLogger("ConvivaQoe")
}

/**
 * Live Conviva QoE pipeline.
 *
 * @property sink the [QoeSink] to register with the QoE dispatcher; [NoopSink] when disabled.
 * @property diagnostics why it is enabled or disabled (never contains the key).
 */
class ConvivaQoeHandle internal constructor(
    val sink: QoeSink,
    val diagnostics: ConvivaDiagnostics,
    private val onClose: () -> Unit,
) : AutoCloseable {

    private val closed = AtomicBoolean(false)

    /** Releases the sensor (when enabled); idempotent. */
    override fun close() {
        if (closed.compareAndSet(false, true)) onClose()
    }
}
