package nl.itzitzo.auth.gateway.infra.inbound

import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.LoginResponse
import nl.itzitzo.auth.gateway.SignupResponse
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.application.UserService
import nl.itzitzo.auth.gateway.domain.model.SessionParameters.Companion.getSessionParametersAttribute
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.model.VerifiedUserQuery
import nl.itzitzo.auth.gateway.util.decodeBase64
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ServerWebExchange

/**
 * UserController is a REST controller that handles user-related operations
 * such as login, signup, verification, and retrieval of user information.
 *
 * It interacts with the UserService to perform the necessary business logic
 * and returns appropriate HTTP responses based on the results of those operations.
 */
@RestController
class UserController(
  val userService: UserService,
  private val telemetry: OperationTelemetry,
) {
  @GetMapping("gateway/users")
  suspend fun getUsers(
    @RequestParam isVerified: Boolean,
  ): List<UserResponse> =
    telemetry.span("UserController.getUsers") {
      userService.findUsersByQuery(VerifiedUserQuery(isVerified))
    }

  @GetMapping("gateway/user/summary")
  suspend fun getUserSummary(): ResponseEntity<UserSummaryResponse?> =
    telemetry.span("UserController.getUserSummary") {
      ResponseEntity
        .status(HttpStatus.OK)
        .body(userService.getUserSummary())
    }

  @PostMapping("gateway/login")
  suspend fun login(
    @RequestBody authRequest: AuthRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<LoginResponse> =
    telemetry.span("UserController.login") {
      val sessionParameters = getSessionParametersAttribute(exchange)

      val result = userService.login(authRequest.email, decodeBase64(authRequest.password), sessionParameters)
      val status = if (result is UserLoginResult.UserLoginSuccess) 200 else 401
      when (result) {
        is UserLoginResult.UserLoginSuccess -> {
          sessionParameters.refreshSession(
            result.authentication.userId,
            result.authentication.accessToken,
            result.authentication.refreshToken,
          )
        }

        is UserLoginResult.UserNotFound -> {
          sessionParameters.invalidateSession()
        }

        is UserLoginResult.UserPasswordInvalid -> {
          sessionParameters.invalidateSession()
        }

        is UserLoginResult.UserNotVerified -> {
          sessionParameters.invalidateSession()
        }
      }

      sessionParameters.setSessionParameterAttribute(exchange)

      ResponseEntity
        .status(status)
        .body(
          LoginResponse(
            status,
            getSessionParametersAttribute(exchange).createSessionDetails(),
          ),
        )
    }

  @PostMapping("gateway/sign-up")
  suspend fun signUp(
    @RequestBody signupRequest: AuthRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<SignupResponse> =
    telemetry.span("UserController.signUp") {
      when (val result = userService.signup(signupRequest.email, signupRequest.password)) {
        is UserSignupResult.UserUnverifiedSignupSuccess -> {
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

        is UserSignupResult.UserUnVerifiedSignupFailed -> {
          ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
            SignupResponse(httpStatus = HttpStatus.UNAUTHORIZED.value()),
          )
        }
      }
    }

  @PostMapping("gateway/verify")
  suspend fun verify(
    @RequestBody verifyRequest: AuthRequest,
  ): ResponseEntity<Void> =
    telemetry.span("UserController.verify") {
      when (userService.verify(verifyRequest.email, decodeBase64(verifyRequest.password))) {
        UserVerifyResult.UserVerifySuccess -> ResponseEntity.status(HttpStatus.OK).build()
        UserVerifyResult.UserAlreadyVerified -> ResponseEntity.status(HttpStatus.OK).build()
        else -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
      }
    }

  @PostMapping("gateway/logout")
  fun logout(exchange: ServerWebExchange) {
    telemetry.spanBlocking("UserController.logout") {
      userService.logout(exchange)
    }
  }

  @PostMapping("gateway/user")
  suspend fun delete(exchange: ServerWebExchange) {
    telemetry.span("UserController.delete") {
      userService.delete(getSessionParametersAttribute(exchange))
    }
  }
}
