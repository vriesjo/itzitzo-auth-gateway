package nl.itzitzo.auth.gateway.performance.scenarios

import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import nl.itzitzo.auth.gateway.performance.helpers.AuthFeeder
import nl.itzitzo.auth.gateway.performance.helpers.BaseSimulation
import nl.itzitzo.auth.gateway.performance.helpers.SessionHelper

class LoginSimulation : BaseSimulation() {
  private val loginScenario =
    scenario("login-flow")
      .feed(AuthFeeder.credentials())
      .exec(
        http("signup-setup")
          .post("/gateway/sign-up")
          .body(StringBody("""{"email":"#{email}","password":"#{password}"}"""))
          .asJson()
          .check(status().`is`(200))
          .check(jsonPath("$.redirectUrl").transform { url -> url.substringAfter("token=") }.saveAs("verifyToken")),
      ).exec(
        http("verify-setup")
          .get("/gateway/verify")
          .queryParam("token", "#{verifyToken}")
          .check(status().`is`(200)),
      ).exec(
        http("login")
          .post("/gateway/login")
          .body(StringBody("""{"email":"#{email}","password":"#{passwordBase64}"}"""))
          .asJson()
          .check(status().`is`(200))
          .check(jsonPath("$.csrfToken").saveAs(SessionHelper.CSRF_TOKEN)),
      ).exec { session ->
        SessionHelper.requireAttributes(session, SessionHelper.CSRF_TOKEN)
      }

  init {
    setUp(loginScenario.injectOpen(*openInjectionProfile()))
      .protocols(httpProtocol)
      .assertions(*defaultAssertions("login", 600, 900).toTypedArray())
  }
}
