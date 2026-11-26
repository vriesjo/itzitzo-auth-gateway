package nl.itzitzo.auth.gateway.application

import io.micrometer.context.ContextRegistry
import io.micrometer.context.ThreadLocalAccessor
import io.opentelemetry.context.Context
import io.opentelemetry.context.Scope

/**
 * Restores the current OpenTelemetry [Context] around Reactor signals.
 *
 * [setValue] replaces the scope on this thread. Micrometer's default [restore] calls [setValue]
 * with the previous context, which closes that scope and makes the previous context current.
 */
class OtelContextAccessor : ThreadLocalAccessor<Context> {
  private val scope = ThreadLocal<Scope>()

  override fun key(): Any = KEY

  override fun getValue(): Context = Context.current()

  override fun setValue(value: Context) {
    scope.get()?.close()
    scope.set(value.makeCurrent())
  }

  override fun reset() {
    scope.get()?.close()
    scope.remove()
  }

  companion object {
    const val KEY = "otel.context"

    fun register() {
      val registry = ContextRegistry.getInstance()
      if (registry.threadLocalAccessors.none { it.key() == KEY }) {
        registry.registerThreadLocalAccessor(OtelContextAccessor())
      }
    }
  }
}
