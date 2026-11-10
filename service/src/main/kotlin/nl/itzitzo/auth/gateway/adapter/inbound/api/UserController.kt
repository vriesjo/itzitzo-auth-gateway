package nl.itzitzo.auth.gateway.adapter.inbound.api

import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.LoginResponse
import nl.itzitzo.auth.gateway.SignupResponse
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.adapter.inbound.decodeBase64
import nl.itzitzo.auth.gateway.adapter.inbound.filter.retrieveSessionParameters
import nl.itzitzo.auth.gateway.adapter.inbound.filter.storeSessionParametersAsAttribute
import nl.itzitzo.auth.gateway.domain.VerifiedUserQuery
import nl.itzitzo.auth.gateway.domain.converter.createSessionDetails
import nl.itzitzo.auth.gateway.domain.model.UserLoginResult
import nl.itzitzo.auth.gateway.domain.model.UserSignupResult
import nl.itzitzo.auth.gateway.domain.model.UserVerifyResult
import nl.itzitzo.auth.gateway.domain.service.UserService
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
) {
  @GetMapping("gateway/users")
  suspend fun getUsers(
    @RequestParam isVerified: Boolean,
  ): List<UserResponse> = userService.findUsersByQuery(VerifiedUserQuery(isVerified))

  @GetMapping("gateway/user/summary")
  suspend fun getUserSummary(): ResponseEntity<UserSummaryResponse?> =
    ResponseEntity
      .status(HttpStatus.OK)
      .body(userService.getUserSummary())

  @PostMapping("gateway/login")
  suspend fun login(
    @RequestBody authRequest: AuthRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<LoginResponse> {
    val sessionParameters = retrieveSessionParameters(exchange)

    val result = userService.login(authRequest.email, decodeBase64(authRequest.password), sessionParameters)
    val status = if (result is UserLoginResult.UserLoginSuccess) 200 else 401
    when (result) {
      is UserLoginResult.UserLoginSuccess -> {
        sessionParameters.updateSession(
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

    sessionParameters.storeSessionParametersAsAttribute(exchange)

    return ResponseEntity
      .status(status)
      .body(
        LoginResponse(
          status,
          retrieveSessionParameters(exchange).createSessionDetails(),
        ),
      )
  }

  @PostMapping("gateway/sign-up")
  suspend fun signUp(
    @RequestBody signupRequest: AuthRequest,
    exchange: ServerWebExchange,
  ): ResponseEntity<SignupResponse> =
    when (val result = userService.signup(signupRequest.email, signupRequest.password)) {
      is UserSignupResult.UserUnverifiedSignupSuccess -> {
        val sessionParameters = retrieveSessionParameters(exchange)
        sessionParameters.updateSession(
          result.authentication.userId,
          result.authentication.accessToken,
          result.authentication.refreshToken,
        )
        sessionParameters.storeSessionParametersAsAttribute(exchange)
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

  @PostMapping("gateway/verify")
  suspend fun verify(
    @RequestBody verifyRequest: AuthRequest,
  ): ResponseEntity<Void> =
    when (userService.verify(verifyRequest.email, decodeBase64(verifyRequest.password))) {
      UserVerifyResult.UserVerifySuccess -> ResponseEntity.ok().build()
      else -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
    }

  @PostMapping("gateway/logout")
  fun logout(exchange: ServerWebExchange) {
    userService.logout(exchange)
  }

  @PostMapping("gateway/user")
  suspend fun delete(exchange: ServerWebExchange) {
    userService.delete(retrieveSessionParameters(exchange))
  }
}
