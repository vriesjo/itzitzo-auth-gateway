package nl.itzitzo.auth.gateway.application

import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.common.Attributes
import io.opentelemetry.exporter.otlp.http.logs.OtlpHttpLogRecordExporter
import io.opentelemetry.exporter.otlp.http.metrics.OtlpHttpMetricExporter
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender
import io.opentelemetry.sdk.OpenTelemetrySdk
import io.opentelemetry.sdk.logs.SdkLoggerProvider
import io.opentelemetry.sdk.logs.export.BatchLogRecordProcessor
import io.opentelemetry.sdk.metrics.SdkMeterProvider
import io.opentelemetry.sdk.metrics.export.PeriodicMetricReader
import io.opentelemetry.sdk.resources.Resource
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor
import org.springframework.beans.factory.DisposableBean
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import reactor.core.publisher.Hooks
import java.time.Duration

@Configuration
@EnableConfigurationProperties(OtelSettings::class)
class OpenTelemetryConfig {
  @Bean
  fun openTelemetry(settings: OtelSettings): OpenTelemetry {
    if (settings.disabled) {
      val noop = OpenTelemetry.noop()
      OpenTelemetryAppender.install(noop)
      return noop
    }
    val base = settings.endpoint.trimEnd('/')
    val resource =
      Resource.getDefault().merge(
        Resource.create(Attributes.of(AttributeKey.stringKey("service.name"), "itzitzo-auth-gateway")),
      )
    val sdk =
      OpenTelemetrySdk
        .builder()
        .setTracerProvider(
          SdkTracerProvider
            .builder()
            .setResource(resource)
            .addSpanProcessor(
              BatchSpanProcessor
                .builder(OtlpHttpSpanExporter.builder().setEndpoint("$base/v1/traces").build())
                .build(),
            ).build(),
        ).setMeterProvider(
          SdkMeterProvider
            .builder()
            .setResource(resource)
            .registerMetricReader(
              PeriodicMetricReader
                .builder(OtlpHttpMetricExporter.builder().setEndpoint("$base/v1/metrics").build())
                .setInterval(Duration.ofSeconds(5))
                .build(),
            ).build(),
        ).setLoggerProvider(
          SdkLoggerProvider
            .builder()
            .setResource(resource)
            .addLogRecordProcessor(
              BatchLogRecordProcessor
                .builder(OtlpHttpLogRecordExporter.builder().setEndpoint("$base/v1/logs").build())
                .build(),
            ).build(),
        ).build()
    OpenTelemetryAppender.install(sdk)
    OtelContextAccessor.register()
    Hooks.enableAutomaticContextPropagation()
    OtelReactorPropagation.register()
    return sdk
  }

  @Bean
  fun openTelemetryShutdown(openTelemetry: OpenTelemetry): DisposableBean =
    DisposableBean {
      if (openTelemetry is OpenTelemetrySdk) {
        openTelemetry.close()
      }
    }
}

@ConfigurationProperties("otel.sdk")
data class OtelSettings(
  val disabled: Boolean = false,
  val endpoint: String = "http://127.0.0.1:4318",
)
