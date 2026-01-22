package nl.itzitzo.auth.gateway.user

import nl.itzitzo.auth.gateway.ErrorResponse
import nl.itzitzo.auth.gateway.LoginRequest
import nl.itzitzo.auth.gateway.LoginResponse
import nl.itzitzo.auth.gateway.SignupRequest
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.forwarder.beans.getSessionParameters
import nl.itzitzo.auth.gateway.forwarder.beans.setSessionParameters
import nl.itzitzo.auth.gateway.user.beans.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.beans.UserNotFound
import nl.itzitzo.auth.gateway.user.beans.UserPasswordInvalid
import nl.itzitzo.auth.gateway.user.beans.UserUnverifiedSignupSuccess
import nl.itzitzo.auth.gateway.user.beans.UserVerifiedSignupFailed
import nl.itzitzo.auth.gateway.user.query.VerifiedUserQuery
import nl.itzitzo.auth.gateway.utils.decodeBase64
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ServerWebExchange

@RestController
class UserController(
  val userService: UserService,
) {
  @GetMapping("gateway/users")
  fun getUsers(
    @RequestParam isVerified: Boolean,
  ): List<UserResponse> = userService.findUsersByQuery(VerifiedUserQuery(isVerified))

  @GetMapping("gateway/user/summary")
  fun getUserSummary(): ResponseEntity<UserSummaryResponse?> =
    ResponseEntity
      .status(HttpStatus.OK)
      .body(userService.getUserSummary())

  @PostMapping("gateway/login")
  fun login(
    @RequestBody loginRequest: LoginRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<LoginResponse> {
    val sessionParameters = exchange.getSessionParameters()

    val result = userService.login(loginRequest.email, decodeBase64(loginRequest.password))
    val status = if (result is UserLoginSuccess) 200 else 401
    when (result) {
      is UserLoginSuccess -> sessionParameters.updateSession(result)
      is UserNotFound -> sessionParameters.updateSession()
      UserPasswordInvalid -> sessionParameters.updateSession()
    }

    exchange.setSessionParameters(sessionParameters)

    return ResponseEntity
      .status(status)
      .body(
        LoginResponse(
          status,
          exchange.getSessionParameters().createSessionDetails(),
        ),
      )
  }

  @PostMapping("gateway/sign-up")
  fun signUp(
    @RequestBody signupRequest: SignupRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<ErrorResponse> =
    when (val result = userService.signup(signupRequest.email, signupRequest.password)) {
      is UserUnverifiedSignupSuccess -> {
        val sessionParameters = exchange.getSessionParameters()
        sessionParameters.updateSession(result)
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

  @PostMapping("gateway/logout")
  fun logout(exchange: ServerWebExchange) {
    userService.logout(exchange)
  }

  @PostMapping("gateway/user")
  fun delete(exchange: ServerWebExchange) {
    userService.delete(exchange.getSessionParameters())
  }
}
