package nl.itzitzo.auth.gateway.infra.inbound.filter

import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.micrometer.context.ContextRegistry
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.sdk.OpenTelemetrySdk
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor
import kotlinx.coroutines.reactor.awaitSingle
import nl.itzitzo.auth.gateway.adapter.inbound.filter.RequestTelemetryFilter
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.application.OtelContextAccessor
import nl.itzitzo.auth.gateway.application.OtelReactorPropagation
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.CoWebFilter
import org.springframework.web.server.CoWebFilterChain
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Hooks
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import java.time.Duration

class RequestTelemetryFilterTest {
  @AfterEach
  fun resetPropagation() {
    ContextRegistry.getInstance().removeThreadLocalAccessor(OtelContextAccessor.KEY)
    Hooks.disableAutomaticContextPropagation()
    OtelReactorPropagation.reset()
  }

  @Test
  fun `a downstream span after a thread hop is a child of the server span`() {
    OtelContextAccessor.register()
    Hooks.enableAutomaticContextPropagation()
    OtelReactorPropagation.register()
    val spans = InMemorySpanExporter.create()
    val sdk =
      OpenTelemetrySdk
        .builder()
        .setTracerProvider(
          SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(spans)).build(),
        ).build()
    val telemetry = OperationTelemetry(sdk)
    val filter = RequestTelemetryFilter(sdk)
    val exchange =
      MockServerWebExchange.from(
        MockServerHttpRequest.get("/gateway/login?token=secret").build(),
      )
    exchange.response.statusCode = HttpStatus.OK
    val downstream = HopFilter(telemetry)
    val chain = WebFilterChain { downstream.filter(it, WebFilterChain { Mono.empty() }) }

    try {
      StepVerifier
        .create(filter.filter(exchange, chain))
        .expectComplete()
        .verify(Duration.ofSeconds(5))

      val server = spans.finishedSpanItems.first { it.name == "GET /gateway/login" }
      val child = spans.finishedSpanItems.first { it.name == "after-hop" }
      server.kind shouldBe SpanKind.SERVER
      server.parentSpanId shouldBe "0000000000000000"
      child.parentSpanId shouldBe server.spanId
      child.traceId shouldBe server.traceId
      server.attributes.get(AttributeKey.stringKey("url.path")) shouldBe "/gateway/login"
      val attributeValues = server.attributes.asMap().values
      attributeValues.none { "$it".contains("secret") } shouldBe true
      server.attributes.get(AttributeKey.longKey("http.response.status_code")) shouldBe 200L
      child.spanId shouldNotBe server.spanId
    } finally {
      sdk.close()
    }
  }

  private class HopFilter(
    private val telemetry: OperationTelemetry,
  ) : CoWebFilter() {
    override suspend fun filter(
      exchange: ServerWebExchange,
      chain: CoWebFilterChain,
    ) {
      Mono.delay(Duration.ofMillis(20)).awaitSingle()
      telemetry.span("after-hop") { }
      chain.filter(exchange)
    }
  }
}
