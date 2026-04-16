package nl.itzitzo.auth.gateway.user.api

import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.LoginResponse
import nl.itzitzo.auth.gateway.SignupResponse
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters
import nl.itzitzo.auth.gateway.user.domain.service.UserService
import nl.itzitzo.auth.gateway.user.domain.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.domain.UserNotFound
import nl.itzitzo.auth.gateway.user.domain.UserNotVerified
import nl.itzitzo.auth.gateway.user.domain.UserPasswordInvalid
import nl.itzitzo.auth.gateway.user.domain.UserUnVerifiedSignupFailed
import nl.itzitzo.auth.gateway.user.domain.UserUnverifiedSignupSuccess
import nl.itzitzo.auth.gateway.user.domain.UserVerifySuccess
import nl.itzitzo.auth.gateway.user.api.model.VerifiedUserQuery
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
    @RequestBody authRequest: AuthRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<LoginResponse> {
    val sessionParameters = SessionParameters.Companion.getSessionParameters(exchange)

    val result = userService.login(authRequest.email, decodeBase64(authRequest.password))
    val status = if (result is UserLoginSuccess) 200 else 401
    when (result) {
      is UserLoginSuccess -> sessionParameters.updateSession(result)
      is UserNotFound -> sessionParameters.updateSession()
      is UserPasswordInvalid -> sessionParameters.updateSession()
      is UserNotVerified -> sessionParameters.updateSession()
    }

    sessionParameters.setSessionParametersAttribute(exchange)

    return ResponseEntity
      .status(status)
      .body(
        LoginResponse(
          status,
          SessionParameters.Companion.getSessionParameters(exchange).createSessionDetails(),
        ),
      )
  }

  @PostMapping("gateway/sign-up")
  fun signUp(
    @RequestBody signupRequest: AuthRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<SignupResponse> =
    when (val result = userService.signup(signupRequest.email, signupRequest.password)) {
      is UserUnverifiedSignupSuccess -> {
        val sessionParameters = SessionParameters.Companion.getSessionParameters(exchange)
        sessionParameters.updateSession(result)
        sessionParameters.setSessionParametersAttribute(exchange)
        ResponseEntity.ok().body(
          SignupResponse(
            httpStatus = HttpStatus.OK.value(),
            user =
              UserResponse(
                userId = result.authentication.userId,
                email = result.authentication.email,
              ),
          ),
        )
      }

      is UserUnVerifiedSignupFailed -> {
        ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
          SignupResponse(httpStatus = HttpStatus.UNAUTHORIZED.value()),
        )
      }
    }

  @PostMapping("gateway/verify")
  fun verify(
    @RequestBody verifyRequest: AuthRequest,
  ): ResponseEntity<Void> =
    when (userService.verify(verifyRequest.email, decodeBase64(verifyRequest.password))) {
      UserVerifySuccess -> ResponseEntity.ok().build()
      else -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
    }

  @PostMapping("gateway/logout")
  fun logout(exchange: ServerWebExchange) {
    userService.logout(exchange)
  }

  @PostMapping("gateway/user")
  fun delete(exchange: ServerWebExchange) {
    userService.delete(SessionParameters.Companion.getSessionParameters(exchange))
  }
}
