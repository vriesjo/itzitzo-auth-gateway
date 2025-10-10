package nl.itzitzo.auth.gateway.filter

import net.logstash.logback.argument.StructuredArguments.kv
import nl.itzitzo.auth.gateway.utils.Logging
import org.springframework.core.annotation.Order
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono

@Component
@Order(1)
class RequestLogFilter :
  Logging,
  WebFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: WebFilterChain,
  ): Mono<Void?> {
    val startTime = System.nanoTime()
    return chain.filter(exchange).doFinally {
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
        kv("method", req.method.name()),
        kv("path", req.path.toString()),
        kv("query", req.uri.rawQuery),
        kv("status", res.statusCode?.value()),
        kv("durationMillis", durationMillis),
        kv("remoteAddresses", remoteAddresses),
        kv("cookies", cookies),
        kv("request_headers", req.headers),
        kv("response_headers", res.headers),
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
