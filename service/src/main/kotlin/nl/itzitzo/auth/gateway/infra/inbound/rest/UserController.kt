package nl.itzitzo.auth.gateway.infra.inbound

import io.github.oshai.kotlinlogging.KotlinLogging
import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.LoginResponse
import nl.itzitzo.auth.gateway.SignupResponse
import nl.itzitzo.auth.gateway.TokenResponse
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.VerifyResponse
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
  private val logger = KotlinLogging.logger {}

  @GetMapping("gateway/users")
  suspend fun getUsers(
    @RequestParam isVerified: Boolean,
  ): List<UserResponse> =
    telemetry.span("UserController.getUsers") {
      val users = userService.findUsersByQuery(VerifiedUserQuery(isVerified))
      logger.debug { "Returned ${users.size} users verified=$isVerified" }
      users
    }

  @GetMapping("gateway/user/summary")
  suspend fun getUserSummary(): ResponseEntity<UserSummaryResponse?> =
    telemetry.span("UserController.getUserSummary") {
      logger.debug { "Returned user summary" }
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
      val result = userService.login(authRequest.email, decodeBase64(authRequest.password), exchange)
      when (result) {
        is UserLoginResult.UserLoginSuccess -> {
          logger.info { "Login succeeded" }
          val session = getSessionParametersAttribute(exchange)
          ResponseEntity.ok(
            LoginResponse(
              httpStatus = HttpStatus.OK.value(),
              user =
                UserResponse(
                  userId = result.authentication.userId,
                  email = result.authentication.email,
                  verified = true,
                ),
              csrfToken = session.csrfToken,
              sessionCookieExpiresAt = session.cookieExpiresAt,
            ),
          )
        }

        else -> {
          logger.warn { "Login rejected: ${result::class.simpleName}" }
          ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(LoginResponse(httpStatus = HttpStatus.UNAUTHORIZED.value()))
        }
      }
    }

  @PostMapping("gateway/token")
  suspend fun token(
    @RequestBody authRequest: AuthRequest,
  ): ResponseEntity<TokenResponse> =
    telemetry.span("UserController.token") {
      when (val result = userService.issueAccessToken(authRequest.email, decodeBase64(authRequest.password))) {
        is UserLoginResult.UserLoginSuccess -> {
          logger.info { "Access token request succeeded" }
          ResponseEntity.ok(
            TokenResponse(
              httpStatus = HttpStatus.OK.value(),
              userId = result.authentication.userId,
              authenticated = true,
              accessToken = result.authentication.accessToken,
            ),
          )
        }

        else -> {
          logger.warn { "Access token request rejected: ${result::class.simpleName}" }
          ResponseEntity
            .status(HttpStatus.UNAUTHORIZED)
            .body(TokenResponse(httpStatus = HttpStatus.UNAUTHORIZED.value()))
        }
      }
    }

  @PostMapping("gateway/sign-up")
  suspend fun signUp(
    @RequestBody signupRequest: AuthRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<SignupResponse> =
    telemetry.span("UserController.signUp") {
      when (val result = userService.signup(signupRequest.email, signupRequest.password)) {
        is UserSignupResult.UserUnverifiedSignupSuccess -> {
          logger.info { "Signup succeeded" }
          ResponseEntity.ok().body(
            SignupResponse(
              httpStatus = HttpStatus.OK.value(),
              redirectUrl = result.redirectUrl,
              user =
                UserResponse(
                  userId = result.authentication.userId,
                  email = result.authentication.email,
                  verified = false,
                ),
            ),
          )
        }

        is UserSignupResult.UserUnVerifiedSignupFailed -> {
          logger.warn { "Signup rejected" }
          ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
            SignupResponse(httpStatus = HttpStatus.UNAUTHORIZED.value()),
          )
        }
      }
    }

  @GetMapping("gateway/verify")
  suspend fun verify(
    @RequestParam token: String,
  ): ResponseEntity<VerifyResponse> =
    telemetry.span("UserController.verify") {
      when (userService.verify(token)) {
        UserVerifyResult.UserVerifySuccess -> {
          logger.info { "Verification succeeded" }
          ResponseEntity.ok(
            VerifyResponse(
              status = "verified",
              message = "Account verified. Please log in.",
              redirectUrl = "/gateway/login",
            ),
          )
        }

        else -> {
          logger.warn { "Verification rejected" }
          ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        }
      }
    }

  @PostMapping("gateway/logout")
  fun logout(exchange: ServerWebExchange) {
    telemetry.spanBlocking("UserController.logout") {
      userService.logout(exchange)
      logger.info { "Logout completed" }
    }
  }

  @PostMapping("gateway/user")
  suspend fun delete(exchange: ServerWebExchange) {
    telemetry.span("UserController.delete") {
      userService.delete(getSessionParametersAttribute(exchange))
      logger.info { "User delete completed" }
    }
  }
}
