package nl.itzitzo.auth.gateway.application

import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.common.Attributes
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.StatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.springframework.stereotype.Component

/**
 * Manual spans and operation metrics for a controller, service, or repository call.
 *
 * Attributes are the operation name and whether the call failed. Callers do not put tokens,
 * passwords, emails, or session ids on the span.
 */
@Component
class OperationTelemetry(
  openTelemetry: OpenTelemetry,
) {
  private val tracer = openTelemetry.getTracer("nl.itzitzo.auth.gateway")
  private val meter = openTelemetry.getMeter("nl.itzitzo.auth.gateway")
  private val duration = meter.histogramBuilder("gateway.operation.duration").setUnit("ms").build()
  private val count = meter.counterBuilder("gateway.operation.count").build()

  /**
   * Wraps a suspend function in a span and records its duration and success/failure.
   *
   * @param name the operation name, e.g. "login" or "getUser"
   * @param block the suspend function to execute
   * @return the result of the block
   */
  suspend fun <T> span(
    name: String,
    block: suspend () -> T,
  ): T {
    val span = tracer.spanBuilder(name).startSpan()
    val started = System.nanoTime()
    var failed = false
    try {
      return withContext(span.asContextElement()) { block() }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      failed = true
      span.recordException(error)
      span.setStatus(StatusCode.ERROR)
      throw error
    } finally {
      finish(span, name, started, failed)
    }
  }

  fun <T> spanBlocking(
    name: String,
    block: () -> T,
  ): T {
    val span = tracer.spanBuilder(name).startSpan()
    val started = System.nanoTime()
    var failed = false
    try {
      return span.makeCurrent().use { block() }
    } catch (error: Exception) {
      failed = true
      span.recordException(error)
      span.setStatus(StatusCode.ERROR)
      throw error
    } finally {
      finish(span, name, started, failed)
    }
  }

  private fun finish(
    span: Span,
    name: String,
    started: Long,
    failed: Boolean,
  ) {
    val attributes = Attributes.of(OPERATION, name, ERROR, failed)
    span.setAllAttributes(attributes)
    val millis = (System.nanoTime() - started) / NANOS_PER_MILLI
    duration.record(millis, attributes)
    count.add(1, attributes)
    span.end()
  }

  private companion object {
    val OPERATION: AttributeKey<String> = AttributeKey.stringKey("operation")
    val ERROR: AttributeKey<Boolean> = AttributeKey.booleanKey("error")
    const val NANOS_PER_MILLI = 1_000_000.0
  }
}
