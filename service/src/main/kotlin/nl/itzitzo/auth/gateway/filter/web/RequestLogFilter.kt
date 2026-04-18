package nl.itzitzo.auth.gateway.filter.web

import net.logstash.logback.argument.StructuredArguments
import nl.itzitzo.auth.gateway.Application
import nl.itzitzo.auth.gateway.Application.Logging
import nl.itzitzo.auth.gateway.config.GatewayConstant.FIRST
import org.springframework.core.annotation.Order
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono

/**
 * A WebFilter that logs incoming HTTP requests and their corresponding responses.
 * It captures details such as the HTTP method, request path, response status,
 * duration of the request, remote addresses, cookies, and headers.
 * The log entries are structured for better analysis and debugging.
 */
@Component
@Order(FIRST)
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
