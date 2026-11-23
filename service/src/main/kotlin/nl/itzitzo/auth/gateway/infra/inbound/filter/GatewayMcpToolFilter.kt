package nl.itzitzo.auth.gateway.adapter.inbound.filter

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.modelcontextprotocol.client.McpSyncClient
import io.modelcontextprotocol.spec.McpSchema
import org.springframework.cloud.gateway.filter.GatewayFilter
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.core.io.buffer.DataBufferUtils
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers

/**
 * Calls one MCP tool for the request path and writes the result.
 * It does not continue the gateway chain, so the route URI is not proxied.
 *
 * The body is JSON text on the wire, and nothing in this filter has parsed it yet.
 * Exchange.request.body is a Flux<DataBuffer>: the raw HTTP bytes, possibly split across several buffers.
 * A @RequestBody controller method would turn that into an object through an HttpMessageReader.
 * This is a GatewayFilter, so that step never runs.
 * DataBufferUtils.join collects those buffers into one byte array. arguments then checks that the text
 * is a JSON object and converts it to Map<String, Any>, which is what McpSchema.CallToolRequest takes.
 * An empty body becomes an empty map. A JSON array, a string, or invalid JSON becomes 400.
 */
class GatewayMcpToolFilter(
  private val mcpClient: McpSyncClient,
) : GatewayFilter {
  override fun filter(
    exchange: ServerWebExchange,
    chain: GatewayFilterChain,
  ): Mono<Void> = callTool(exchange)

  // Calls the MCP tool for the request path and writes the result to the response.
  private fun callTool(exchange: ServerWebExchange): Mono<Void> {
    // Only POST is allowed, because the body is a JSON object with the tool arguments.
    if (exchange.request.method != HttpMethod.POST) {
      return complete(exchange, HttpStatus.METHOD_NOT_ALLOWED, null)
    }
    val toolName = toolName(exchange) ?: return complete(exchange, HttpStatus.NOT_FOUND, null)
    // The body is a JSON object with the tool arguments, or empty for no arguments.
    return DataBufferUtils
      .join(exchange.request.body)
      .map { buffer ->
        try {
          val bytes = ByteArray(buffer.readableByteCount())
          buffer.read(bytes)
          bytes
        } finally {
          DataBufferUtils.release(buffer)
        }
      }.defaultIfEmpty(ByteArray(0))
      .flatMap { bytes ->
        val arguments =
          try {
            arguments(bytes)
          } catch (_: Exception) {
            return@flatMap complete(exchange, HttpStatus.BAD_REQUEST, "Tool arguments must be a JSON object")
          }
        Mono
          .fromCallable {
            if (!mcpClient.isInitialized()) {
              mcpClient.initialize()
            }
            mcpClient.callTool(McpSchema.CallToolRequest(toolName, arguments))
          }.subscribeOn(Schedulers.boundedElastic())
          .flatMap { result -> complete(exchange, status(result), body(result)) }
      }
  }

  // Extracts the tool name from the request path. The tool name is the first path segment after "/gateway/tool/".
  // Returns null if the path does not contain a valid tool name.
  private fun toolName(exchange: ServerWebExchange): String? {
    val name =
      exchange.request.path
        .pathWithinApplication()
        .value()
        .trim('/')
    if (name.isEmpty() || name.contains('/')) {
      return null
    }
    return name
  }

  // Converts the request body bytes to a Map<String, Any> representing the tool arguments.
  private fun arguments(bytes: ByteArray): Map<String, Any> {
    if (bytes.isEmpty() || bytes.all { it.isJsonWhitespace() }) {
      return emptyMap()
    }
    val node = json.readTree(bytes)
    if (!node.isObject) {
      throw IllegalArgumentException("Tool arguments must be a JSON object")
    }
    return json.convertValue(node, object : TypeReference<Map<String, Any>>() {})
  }

  // Determines the HTTP status code for the response based on the tool result.
  private fun status(result: McpSchema.CallToolResult): HttpStatus =
    when {
      result.isError == true -> HttpStatus.BAD_GATEWAY
      text(result).isEmpty() -> HttpStatus.NO_CONTENT
      else -> HttpStatus.OK
    }

  // Determines the response body based on the tool result.
  // If the tool result is an error, the body is the text content of the result.
  // If the tool result is not an error and has text content, the body is the text content.
  private fun body(result: McpSchema.CallToolResult): String? {
    val text = text(result)
    return when {
      result.isError == true -> text
      text.isEmpty() -> null
      else -> text
    }
  }

  // Extracts the text content from the tool result, joining multiple text contents with newlines.
  private fun text(result: McpSchema.CallToolResult): String =
    result
      .content()
      .orEmpty()
      .filterIsInstance<McpSchema.TextContent>()
      .joinToString(separator = "\n") { it.text() }

  // Completes the response with the given status and body.
  private fun complete(
    exchange: ServerWebExchange,
    status: HttpStatus,
    body: String?,
  ): Mono<Void> {
    exchange.response.statusCode = status
    if (body == null) {
      return exchange.response.setComplete()
    }
    exchange.response.headers.contentType = MediaType.TEXT_PLAIN
    val buffer = exchange.response.bufferFactory().wrap(body.toByteArray(Charsets.UTF_8))
    return exchange.response.writeWith(Mono.just(buffer))
  }

  // Checks if a byte is a JSON whitespace character (space, newline, carriage return, or tab).
  private fun Byte.isJsonWhitespace(): Boolean =
    this == ' '.code.toByte() || this == '\n'.code.toByte() || this == '\r'.code.toByte() || this == '\t'.code.toByte()

  private companion object {
    val json = jacksonObjectMapper()
  }
}
