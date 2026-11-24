package nl.itzitzo.auth.gateway.adapter.inbound.filter

import net.logstash.logback.argument.StructuredArguments
import nl.itzitzo.auth.gateway.util.Logging
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.stereotype.Component
import org.springframework.web.server.CoWebFilter
import org.springframework.web.server.CoWebFilterChain
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono

/**
 * A WebFilter that logs incoming requests and outgoing responses.
 * It logs the HTTP method, request path, response status code, duration of the request,
 * remote addresses, cookies, and request/response headers.
 * This filter is useful for monitoring and debugging purposes.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class WebLogFilter :
  CoWebFilter(),
  Logging {
  override suspend fun filter(
    exchange: ServerWebExchange,
    chain: CoWebFilterChain,
  ) {
    val startTime = System.nanoTime()
    try {
      chain.filter(exchange)
    } finally {
      val req = exchange.request
      val res = exchange.response
      val remoteAddresses = remoteAddress(req)
      val durationMillis = System.nanoTime() - startTime
      val cookies = cookies(exchange)
      logger().info(
        "${req.method} ${req.path} " +
          "status=${res.statusCode?.value()} " +
          "duration=${durationMillis}ms " +
          "remoteAddresses=$remoteAddresses",
        StructuredArguments.kv("method", req.method.name()),
        StructuredArguments.kv("path", req.path.toString()),
        StructuredArguments.kv("query", req.uri.rawQuery),
        StructuredArguments.kv("status", res.statusCode?.value()),
        StructuredArguments.kv("durationMillis", durationMillis),
        StructuredArguments.kv("remoteAddresses", remoteAddresses),
        StructuredArguments.kv("cookies", cookies),
        StructuredArguments.kv("request_headers", req.headers),
        StructuredArguments.kv("response_headers", res.headers),
      )
    }
  }

  private fun remoteAddress(request: ServerHttpRequest): Any {
    val xForwardedFor = request.headers.get("X-Forwarded-For")
    return if (xForwardedFor.isNullOrEmpty()) {
      request.remoteAddress?.address?.hostAddress ?: "unknown"
    } else {
      xForwardedFor.joinToString()
    }
  }

  private fun cookies(exchange: ServerWebExchange): String =
    exchange.request.cookies
      .map { "${it.key} = ${it.value}" }
      .joinToString()
}
