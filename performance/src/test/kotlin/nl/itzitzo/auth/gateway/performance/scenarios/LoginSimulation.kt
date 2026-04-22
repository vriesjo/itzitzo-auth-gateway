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
          .check(status().`is`(200)),
      ).exec(
        http("verify-setup")
          .post("/gateway/verify")
          .body(StringBody("""{"email":"#{email}","password":"#{encodedPassword}"}"""))
          .asJson()
          .check(status().`is`(200)),
      ).exec(
        http("login")
          .post("/gateway/login")
          .body(StringBody("""{"email":"#{email}","password":"#{encodedPassword}"}"""))
          .asJson()
          .check(status().`is`(200))
          .check(jsonPath("$.sessionDetails.accessToken").saveAs(SessionHelper.ACCESS_TOKEN))
          .check(jsonPath("$.sessionDetails.sessionKey").saveAs(SessionHelper.SESSION_KEY)),
      ).exec { session ->
        SessionHelper.requireAttributes(session, SessionHelper.ACCESS_TOKEN, SessionHelper.SESSION_KEY)
      }

  init {
    setUp(loginScenario.injectOpen(*openInjectionProfile()))
      .protocols(httpProtocol)
      .assertions(*defaultAssertions("login", 600, 900).toTypedArray())
  }
}
