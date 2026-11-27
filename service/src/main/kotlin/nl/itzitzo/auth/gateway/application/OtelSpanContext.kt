package nl.itzitzo.auth.gateway.application

import io.opentelemetry.api.trace.Span
import io.opentelemetry.context.Context
import io.opentelemetry.context.Scope
import kotlinx.coroutines.ThreadContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Puts the span on the coroutine context and on the thread that runs each continuation.
 *
 * OpenTelemetry's Kotlin extension is built with a newer Kotlin metadata version than this project,
 * so the same thread-local handoff lives here.
 */
fun Span.asContextElement(): CoroutineContext = OtelSpanElement(Context.current().with(this))

private class OtelSpanElement(
  private val otelContext: Context,
) : ThreadContextElement<Scope> {
  override val key: CoroutineContext.Key<OtelSpanElement> = Key

  override fun updateThreadContext(context: CoroutineContext): Scope = otelContext.makeCurrent()

  override fun restoreThreadContext(
    context: CoroutineContext,
    oldState: Scope,
  ) {
    oldState.close()
  }

  private companion object Key : CoroutineContext.Key<OtelSpanElement>
}
