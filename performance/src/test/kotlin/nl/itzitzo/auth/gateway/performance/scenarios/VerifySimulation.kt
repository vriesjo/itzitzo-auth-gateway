package nl.itzitzo.auth.gateway.performance.scenarios

import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import nl.itzitzo.auth.gateway.performance.helpers.AuthFeeder
import nl.itzitzo.auth.gateway.performance.helpers.BaseSimulation
import nl.itzitzo.auth.gateway.performance.helpers.SessionHelper

class VerifySimulation : BaseSimulation() {
  private val verifyScenario =
    scenario("verify-flow")
      .feed(AuthFeeder.credentials())
      .exec(
        http("signup-setup")
          .post("/gateway/sign-up")
          .body(StringBody("""{"email":"#{email}","password":"#{password}"}"""))
          .asJson()
          .check(status().`is`(200)),
      ).exec(
        http("verify")
          .post("/gateway/verify")
          .body(StringBody("""{"email":"#{email}","password":"#{encodedPassword}"}"""))
          .asJson()
          .check(status().`is`(200)),
      ).exec { session ->
        SessionHelper.requireAttributes(session, "email")
      }

  init {
    setUp(verifyScenario.injectOpen(*openInjectionProfile()))
      .protocols(httpProtocol)
      .assertions(*defaultAssertions("verify", 700, 1000).toTypedArray())
  }
}
