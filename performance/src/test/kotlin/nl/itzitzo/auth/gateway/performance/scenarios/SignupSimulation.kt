package nl.itzitzo.auth.gateway.performance.scenarios

import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import nl.itzitzo.auth.gateway.performance.helpers.AuthFeeder
import nl.itzitzo.auth.gateway.performance.helpers.BaseSimulation
import nl.itzitzo.auth.gateway.performance.helpers.SessionHelper

class SignupSimulation : BaseSimulation() {
  private val signUpScenario =
    scenario("sign-up-flow")
      .feed(AuthFeeder.credentials())
      .exec(
        http("signup")
          .post("/gateway/sign-up")
          .body(
            StringBody(
              """{"email":"#{email}","password":"#{password}"}""",
            ),
          ).asJson()
          .check(status().`is`(200))
          .check(jsonPath("$.user.userId").saveAs(SessionHelper.USER_ID))
          .check(jsonPath("$.user.email").saveAs(SessionHelper.EMAIL))
          .check(jsonPath("$.redirectUrl").saveAs("verifyUrl")),
      )

  init {
    setUp(signUpScenario.injectOpen(*openInjectionProfile()))
      .protocols(httpProtocol)
      .assertions(*defaultAssertions("signup", 800, 1200).toTypedArray())
  }
}
