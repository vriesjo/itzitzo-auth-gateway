package nl.itzitzo.auth.gateway.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.sdk.OpenTelemetrySdk
import io.opentelemetry.sdk.metrics.SdkMeterProvider
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricReader
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class OperationTelemetryTest {
  @Test
  fun `a child span keeps its parent and a failure is an error`() {
    val spans = InMemorySpanExporter.create()
    val metrics = InMemoryMetricReader.create()
    val sdk =
      OpenTelemetrySdk
        .builder()
        .setTracerProvider(
          SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(spans)).build(),
        ).setMeterProvider(
          SdkMeterProvider.builder().registerMetricReader(metrics).build(),
        ).build()
    val telemetry = OperationTelemetry(sdk)

    runBlocking {
      telemetry.span("parent") {
        telemetry.span("child") { "ok" }
      }
      shouldThrow<IllegalStateException> {
        telemetry.span("failed") { error("nope") }
      }
    }

    val parent = spans.finishedSpanItems.first { it.name == "parent" }
    val child = spans.finishedSpanItems.first { it.name == "child" }
    val failed = spans.finishedSpanItems.first { it.name == "failed" }
    child.parentSpanId shouldBe parent.spanId
    failed.status.statusCode shouldBe StatusCode.ERROR
    val histogram = metrics.collectAllMetrics().first { it.name == "gateway.operation.duration" }
    histogram.histogramData.points.sumOf { it.count } shouldBe 3

    sdk.close()
  }
}
