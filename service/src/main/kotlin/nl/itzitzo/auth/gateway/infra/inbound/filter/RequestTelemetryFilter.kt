package nl.itzitzo.auth.gateway.adapter.inbound.filter

import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator
import io.opentelemetry.context.Context
import io.opentelemetry.context.propagation.TextMapGetter
import net.logstash.logback.argument.StructuredArguments
import nl.itzitzo.auth.gateway.util.Logging
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono

/**
 * Opens one server span for the exchange, leaves it current while the rest of the chain runs,
 * and writes the access log when the chain finishes.
 *
 * The span name is the method and application path. Span attributes are the method, path, and
 * response status. The access log also records duration, remote address, cookies, and headers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestTelemetryFilter(
  openTelemetry: OpenTelemetry,
) : WebFilter,
  Logging {
  private val tracer = openTelemetry.getTracer("nl.itzitzo.auth.gateway")

  override fun filter(
    exchange: ServerWebExchange,
    chain: WebFilterChain,
  ): Mono<Void> {
    val method = exchange.request.method.name()
    val path =
      exchange.request.path
        .pathWithinApplication()
        .value()
    val parent =
      W3CTraceContextPropagator
        .getInstance()
        .extract(Context.root(), exchange.request, REQUEST_HEADERS)
    val span =
      tracer
        .spanBuilder("$method $path")
        .setParent(parent)
        .setSpanKind(SpanKind.SERVER)
        .setAttribute(HTTP_REQUEST_METHOD, method)
        .setAttribute(URL_PATH, path)
        .startSpan()
    val otelContext = parent.with(span)
    val started = System.nanoTime()
    return Mono.using(
      { otelContext.makeCurrent() },
      {
        chain
          .filter(exchange)
          .doOnSuccess {
            recordResponse(span, exchange)
            logExchange(exchange, started)
          }.doOnError { error ->
            span.recordException(error)
            span.setStatus(StatusCode.ERROR)
            logExchange(exchange, started)
          }.doOnCancel { logExchange(exchange, started) }
          .contextCapture()
      },
      { scope ->
        scope.close()
        span.end()
      },
    )
  }

  private fun recordResponse(
    span: Span,
    exchange: ServerWebExchange,
  ) {
    val status = exchange.response.statusCode?.value() ?: return
    span.setAttribute(HTTP_RESPONSE_STATUS, status.toLong())
    if (status >= 500) {
      span.setStatus(StatusCode.ERROR)
    }
  }

  private fun logExchange(
    exchange: ServerWebExchange,
    started: Long,
  ) {
    val request = exchange.request
    val response = exchange.response
    val remoteAddresses = remoteAddress(request)
    val durationMillis = (System.nanoTime() - started) / NANOS_PER_MILLI
    logger().info(
      "${request.method} ${request.path} " +
        "status=${response.statusCode?.value()} " +
        "duration=${durationMillis}ms " +
        "remoteAddresses=$remoteAddresses",
      StructuredArguments.kv("method", request.method.name()),
      StructuredArguments.kv("path", request.path.toString()),
      StructuredArguments.kv("query", request.uri.rawQuery),
      StructuredArguments.kv("status", response.statusCode?.value()),
      StructuredArguments.kv("durationMillis", durationMillis),
      StructuredArguments.kv("remoteAddresses", remoteAddresses),
      StructuredArguments.kv("cookies", cookies(exchange)),
      StructuredArguments.kv("request_headers", headersWithoutAuthorization(request)),
      StructuredArguments.kv("response_headers", response.headers),
    )
  }

  private fun headersWithoutAuthorization(request: ServerHttpRequest): HttpHeaders {
    val headers = HttpHeaders()
    headers.addAll(request.headers)
    headers.remove(HttpHeaders.AUTHORIZATION)
    return headers
  }

  private fun remoteAddress(request: ServerHttpRequest): String {
    val forwarded = request.headers.get("X-Forwarded-For")
    return if (forwarded.isNullOrEmpty()) {
      request.remoteAddress?.address?.hostAddress ?: "unknown"
    } else {
      forwarded.joinToString()
    }
  }

  private fun cookies(exchange: ServerWebExchange): String =
    exchange.request.cookies
      .map { "${it.key} = ${it.value}" }
      .joinToString()

  private companion object {
    val HTTP_REQUEST_METHOD: AttributeKey<String> = AttributeKey.stringKey("http.request.method")
    val URL_PATH: AttributeKey<String> = AttributeKey.stringKey("url.path")
    val HTTP_RESPONSE_STATUS: AttributeKey<Long> = AttributeKey.longKey("http.response.status_code")
    const val NANOS_PER_MILLI = 1_000_000L

    val REQUEST_HEADERS =
      object : TextMapGetter<ServerHttpRequest> {
        override fun keys(carrier: ServerHttpRequest): Iterable<String> = carrier.headers.keys

        override fun get(
          carrier: ServerHttpRequest?,
          key: String,
        ): String? = carrier?.headers?.getFirst(key)
      }
  }
}
