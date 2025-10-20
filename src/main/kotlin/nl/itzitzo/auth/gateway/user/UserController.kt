package nl.itzitzo.auth.gateway.user

import nl.itzitzo.auth.gateway.exception.ErrorResponse
import nl.itzitzo.auth.gateway.forwarder.beans.SessionParameters
import nl.itzitzo.auth.gateway.forwarder.beans.getSessionParameters
import nl.itzitzo.auth.gateway.forwarder.beans.setSessionParameters
import nl.itzitzo.auth.gateway.user.beans.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.beans.UserUnverifiedSignupSuccess
import nl.itzitzo.auth.gateway.user.beans.UserVerifiedSignupFailed
import nl.itzitzo.auth.gateway.user.dto.LoginRequest
import nl.itzitzo.auth.gateway.user.dto.LoginResponse
import nl.itzitzo.auth.gateway.user.dto.SessionDetails
import nl.itzitzo.auth.gateway.user.dto.SignupRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ServerWebExchange

@RestController
class UserController(
  val userService: UserService,
) {
  @PostMapping("gateway/login")
  fun login(
    @RequestBody loginRequest: LoginRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<LoginResponse> {
    val result = userService.login(loginRequest.email, loginRequest.password)
    val status = if (result is UserLoginSuccess) 200 else 401
    val sessionParameters = exchange.getSessionParameters()

    if (result is UserLoginSuccess) {
      sessionParameters.updateAccessToken(result.authentication.accessToken)
      exchange.setSessionParameters(sessionParameters)
    }

    return ResponseEntity
      .status(status)
      .body(
        LoginResponse(
          status,
          createSessionDetails(exchange.getSessionParameters()),
        ),
      )
  }

  private fun createSessionDetails(sessionParameters: SessionParameters) =
    SessionDetails(
      userId = "",
      authenticated = true,
      accessToken = sessionParameters.accessToken,
      csrfToken = sessionParameters.csrfToken,
      sessionCookieExpiresAt = sessionParameters.cookieExpiresAt,
    )

  @PostMapping("gateway/sign-up")
  fun signUp(
    @RequestBody signupRequest: SignupRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<ErrorResponse> =
    when (val result = userService.signup(signupRequest.email, signupRequest.password)) {
      is UserUnverifiedSignupSuccess -> {
        val sessionParameters = exchange.getSessionParameters()
        sessionParameters.updateUserId(result.authentication.userId)
        exchange.setSessionParameters(sessionParameters)
        ResponseEntity.ok().body(
          ErrorResponse(
            message = "Unverified signup success for user with id: ${result.authentication.userId}",
            status = HttpStatus.OK.value(),
            error = "Unverified signup success",
            path = "sign-up",
            code = "SignupSuccess",
          ),
        )
      }

      is UserVerifiedSignupFailed -> {
        ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
          ErrorResponse(
            message = "Unverified signup failed for email: ${signupRequest.email}",
            status = HttpStatus.OK.value(),
            error = "Unverified signup failed",
            path = "sign-up",
            code = "SignupFailed",
          ),
        )
      }
    }
}
