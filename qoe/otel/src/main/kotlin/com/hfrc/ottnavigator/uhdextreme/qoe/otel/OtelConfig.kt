package com.hfrc.ottnavigator.uhdextreme.qoe.otel

/**
 * Configuration of the OpenTelemetry QoE exporter.
 *
 * The OTLP endpoint and headers are supplied by the caller (the app wiring task); no credential
 * is compiled into this module. The defaults are deliberately conservative for a 2 GB streaming
 * stick: small batches, a short schedule delay and a bounded queue that drops the oldest span
 * instead of blocking the QoE dispatcher.
 *
 * @property endpoint OTLP/HTTP traces endpoint, for example `http://10.0.0.2:4318/v1/traces`.
 * @property headers extra HTTP headers (for example an API key); never logged.
 * @property serviceName `service.name` resource attribute.
 * @property batchSize maximum spans per exported batch.
 * @property scheduleDelayMs maximum time a span waits in the queue before a batch is exported.
 * @property exporterTimeoutMs HTTP connect/read timeout and the batch processor's export budget.
 * @property queueCapacity bounded span queue; when full the oldest span is dropped.
 * @property successfulSessionSampleRatio fraction of *successful* sessions sampled (0.1 = 10%);
 *   error sessions are always sampled at 100% regardless of this value.
 * @property maxBufferedEventsPerSession bound of the per-session event buffer used by the
 *   sampling wrapper; the oldest event is dropped when the bound is exceeded.
 */
data class OtelConfig(
    val endpoint: String,
    val headers: Map<String, String> = emptyMap(),
    val serviceName: String = "ottnavigator-uhdextreme",
    val batchSize: Int = 64,
    val scheduleDelayMs: Long = 5_000L,
    val exporterTimeoutMs: Long = 10_000L,
    val queueCapacity: Int = 2_048,
    val successfulSessionSampleRatio: Double = 0.1,
    val maxBufferedEventsPerSession: Int = 512,
) {
    init {
        require(endpoint.startsWith("http://") || endpoint.startsWith("https://")) {
            "OTLP endpoint must be an absolute http(s) URL, got '" + endpoint + "'"
        }
        require(serviceName.isNotBlank()) { "serviceName must not be blank" }
        require(batchSize in 1..1_024) { "batchSize must be in 1..1024, got $batchSize" }
        require(scheduleDelayMs > 0L) { "scheduleDelayMs must be positive, got $scheduleDelayMs" }
        require(exporterTimeoutMs > 0L) { "exporterTimeoutMs must be positive, got $exporterTimeoutMs" }
        require(queueCapacity > 0) { "queueCapacity must be positive, got $queueCapacity" }
        require(successfulSessionSampleRatio in 0.0..1.0) {
            "successfulSessionSampleRatio must be in 0.0..1.0, got $successfulSessionSampleRatio"
        }
        require(maxBufferedEventsPerSession > 0) {
            "maxBufferedEventsPerSession must be positive, got $maxBufferedEventsPerSession"
        }
    }
}
