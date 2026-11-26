package nl.itzitzo.auth.gateway.application

import io.opentelemetry.api.trace.Span
import io.opentelemetry.context.Context
import org.reactivestreams.Subscription
import reactor.core.CoreSubscriber
import reactor.core.publisher.Hooks
import reactor.core.publisher.Operators

/**
 * Makes the OpenTelemetry context that was current when a Reactor operator subscribed current
 * again when that operator signals. A coroutine resumed from that signal then sees the span.
 */
object OtelReactorPropagation {
  const val HOOK_KEY = "otel.context.propagation"

  fun register() {
    Hooks.resetOnEachOperator(HOOK_KEY)
    Hooks.onEachOperator(
      HOOK_KEY,
      Operators.lift { _, subscriber -> subscriberWithContext(subscriber) },
    )
  }

  fun reset() {
    Hooks.resetOnEachOperator(HOOK_KEY)
  }

  private fun <T> subscriberWithContext(downstream: CoreSubscriber<T>): CoreSubscriber<T> {
    val context = Context.current()
    if (!Span.fromContext(context).spanContext.isValid) {
      return downstream
    }
    return ContextSubscriber(downstream, context)
  }

  private class ContextSubscriber<T>(
    private val downstream: CoreSubscriber<T>,
    private val otelContext: Context,
  ) : CoreSubscriber<T> {
    override fun currentContext() = downstream.currentContext()

    override fun onSubscribe(subscription: Subscription) {
      downstream.onSubscribe(subscription)
    }

    override fun onNext(value: T) {
      otelContext.makeCurrent().use { downstream.onNext(value) }
    }

    override fun onError(error: Throwable) {
      otelContext.makeCurrent().use { downstream.onError(error) }
    }

    override fun onComplete() {
      otelContext.makeCurrent().use { downstream.onComplete() }
    }
  }
}
