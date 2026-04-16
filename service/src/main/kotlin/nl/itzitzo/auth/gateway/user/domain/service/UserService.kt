package nl.itzitzo.auth.gateway.user.domain.service

import com.example.jooq.generated.tables.Users
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.filter.gateway.SessionParameters
import nl.itzitzo.auth.gateway.jwt.JwtTokenProvider
import nl.itzitzo.auth.gateway.session.service.SessionService
import nl.itzitzo.auth.gateway.user.api.model.EmailUserQuery
import nl.itzitzo.auth.gateway.user.api.model.UserQuery
import nl.itzitzo.auth.gateway.user.api.model.VerifiedUserQuery
import nl.itzitzo.auth.gateway.user.domain.UserAuthentication
import nl.itzitzo.auth.gateway.user.domain.UserDeleteFailed
import nl.itzitzo.auth.gateway.user.domain.UserDeleteSuccess
import nl.itzitzo.auth.gateway.user.domain.UserLoginResult
import nl.itzitzo.auth.gateway.user.domain.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.domain.UserLogoutFailed
import nl.itzitzo.auth.gateway.user.domain.UserLogoutResult
import nl.itzitzo.auth.gateway.user.domain.UserLogoutSuccess
import nl.itzitzo.auth.gateway.user.domain.UserNotFound
import nl.itzitzo.auth.gateway.user.domain.UserNotVerified
import nl.itzitzo.auth.gateway.user.domain.UserPasswordInvalid
import nl.itzitzo.auth.gateway.user.domain.UserSignupResult
import nl.itzitzo.auth.gateway.user.domain.UserUnVerifiedSignupFailed
import nl.itzitzo.auth.gateway.user.domain.UserUnverifiedSignupSuccess
import nl.itzitzo.auth.gateway.user.domain.UserVerifyFailed
import nl.itzitzo.auth.gateway.user.domain.UserVerifyResult
import nl.itzitzo.auth.gateway.user.domain.UserVerifySuccess
import nl.itzitzo.auth.gateway.user.domain.port.UserRepository
import nl.itzitzo.auth.gateway.utils.checkPassword
import org.springframework.stereotype.Service
import org.springframework.web.server.ServerWebExchange

@Service
class UserService(
  private val userRepository: UserRepository,
  private val sessionService: SessionService,
  private val jwtTokenProvider: JwtTokenProvider,
) {
  fun login(
    email: String,
    password: String,
  ): UserLoginResult {
    val userByEmail = userRepository.findUser(Users.USERS.EMAIL.eq(email)) ?: return UserNotFound

    if (!checkPassword(password, userByEmail.password)) {
      return UserPasswordInvalid
    }

    if (userByEmail.verified == false) {
      return UserNotVerified // Might consider for security reasons, we don't want to reveal that the user exists but is not verified
    }

    val accessToken = jwtTokenProvider.createToken(userByEmail.username, mapOf("auth" to "ROLE_USER"))

    return UserLoginSuccess(
      UserAuthentication(
        userId = userByEmail.id,
        accessToken = accessToken,
        email = email,
        refreshToken = "refreshToken", // TODO: implement refresh token logic
      ),
    )
  }

  fun signup(
    email: String,
    password: String,
  ): UserSignupResult =
    try {
      val userId = userRepository.createUser(email, password)
      UserUnverifiedSignupSuccess(UserAuthentication(userId = userId, email = email))
    } catch (_: Exception) {
      UserUnVerifiedSignupFailed
    }

  fun verify(
    email: String,
    password: String,
  ): UserVerifyResult {
    val user = userRepository.findUser(Users.USERS.EMAIL.eq(email)) ?: return UserVerifyFailed

    if (!checkPassword(password, user.password)) {
      return UserVerifyFailed
    }

    return try {
      if (userRepository.verifyUser(email)) {
        UserVerifySuccess
      } else {
        UserVerifyFailed
      }
    } catch (_: Exception) {
      UserVerifyFailed
    }
  }

  fun logout(exchange: ServerWebExchange): UserLogoutResult =
    SessionParameters.Companion.getSessionParameters(exchange).accessToken?.let { token ->
      if (jwtTokenProvider.validateToken(token)) {
        UserLogoutFailed
      } else {
        sessionService.deleteSessionCookie(exchange)
        // remove token from store or blacklist it
        UserLogoutSuccess
      }
    }
      ?: UserLogoutFailed

  fun delete(sessionParameters: SessionParameters) {
    sessionParameters.userId
      ?.let { id ->
        userRepository.deleteUser(id)
        // also remove token from store or blacklist it
        UserDeleteFailed
      }
      ?: UserDeleteSuccess
  }

  fun findUsersByQuery(query: UserQuery): List<UserResponse> =
    when (query) {
      is VerifiedUserQuery -> {
        userRepository.findUsersByQuery(query).map { record ->
          UserResponse(
            userId = record.id,
            email = record.email,
            verified = record.verified,
          )
        }
      }

      is EmailUserQuery -> {
        userRepository.findUsersByQuery(query).map { record ->
          UserResponse(
            userId = record.id,
            email = record.email,
            verified = record.verified,
          )
        }
      }

      else -> {
        userRepository.findUsersByQuery(query).map { record ->
          UserResponse(
            userId = record.id,
            email = record.email,
            verified = record.verified,
          )
        }
      }
    }

  fun count(query: UserQuery): Int = userRepository.count(query)

  fun getUserSummary(): UserSummaryResponse =
    UserSummaryResponse(
      activeUsers = userRepository.count(VerifiedUserQuery(true)),
      expiredSignups = userRepository.count(VerifiedUserQuery(false)),
    )
}
