package nl.itzitzo.auth.gateway.performance.helpers

import io.gatling.javaapi.core.Assertion
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.details
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.rampUsers
import io.gatling.javaapi.core.OpenInjectionStep
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpProtocolBuilder
import java.time.Duration

open class BaseSimulation : Simulation() {
  protected val users: Int = intProperty("gatling.users", "GATLING_USERS", 20)
  protected val rampSeconds: Long = longProperty("gatling.ramp", "GATLING_RAMP", 10L)
  protected val rps: Double = doubleProperty("gatling.rps", "GATLING_RPS", 10.0)
  protected val durationSeconds: Long = longProperty("gatling.duration", "GATLING_DURATION", 30L)

  protected val httpProtocol: HttpProtocolBuilder =
    http
      .baseUrl(stringProperty("gatling.baseUrl", "GATLING_BASE_URL", "http://localhost:8080"))
      .acceptHeader("application/json")
      .contentTypeHeader("application/json")
      .userAgentHeader("Gatling-Kotlin-AuthGateway")

  protected fun openInjectionProfile(): Array<OpenInjectionStep> =
    arrayOf(
      rampUsers(users).during(Duration.ofSeconds(rampSeconds)),
      constantUsersPerSec(rps).during(Duration.ofSeconds(durationSeconds)),
    )

  protected fun defaultAssertions(
    requestName: String,
    p95DefaultMs: Int,
    p99DefaultMs: Int,
  ): List<Assertion> {
    val p95Ms = intProperty("gatling.sla.$requestName.p95.ms", "GATLING_SLA_${requestName.uppercase()}_P95_MS", p95DefaultMs)
    val p99Ms = intProperty("gatling.sla.$requestName.p99.ms", "GATLING_SLA_${requestName.uppercase()}_P99_MS", p99DefaultMs)
    val failureRate =
      doubleProperty(
        "gatling.sla.$requestName.failureRate.percent",
        "GATLING_SLA_${requestName.uppercase()}_FAILURE_RATE_PERCENT",
        1.0,
      )

    return listOf(
      details(requestName).responseTime().percentile(95.0).lte(p95Ms),
      details(requestName).responseTime().percentile(99.0).lte(p99Ms),
      global().failedRequests().percent().lt(failureRate),
    )
  }

  private fun stringProperty(
    systemName: String,
    envName: String,
    defaultValue: String,
  ): String =
    System.getProperty(systemName)?.takeIf { it.isNotBlank() }
      ?: System.getenv(envName)?.takeIf { it.isNotBlank() }
      ?: defaultValue

  private fun intProperty(
    systemName: String,
    envName: String,
    defaultValue: Int,
  ): Int =
    stringProperty(systemName, envName, defaultValue.toString()).toIntOrNull()
      ?: defaultValue

  private fun longProperty(
    systemName: String,
    envName: String,
    defaultValue: Long,
  ): Long =
    stringProperty(systemName, envName, defaultValue.toString()).toLongOrNull()
      ?: defaultValue

  private fun doubleProperty(
    systemName: String,
    envName: String,
    defaultValue: Double,
  ): Double =
    stringProperty(systemName, envName, defaultValue.toString()).toDoubleOrNull()
      ?: defaultValue
}
