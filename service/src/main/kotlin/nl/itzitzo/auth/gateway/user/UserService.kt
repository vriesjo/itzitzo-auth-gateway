package nl.itzitzo.auth.gateway.user

import nl.itzitzo.auth.gateway.forwarder.beans.SessionParameters
import nl.itzitzo.auth.gateway.forwarder.beans.getSessionParameters
import nl.itzitzo.auth.gateway.jwt.JwtTokenProvider
import nl.itzitzo.auth.gateway.session.SessionService
import nl.itzitzo.auth.gateway.user.beans.UserAuthentication
import nl.itzitzo.auth.gateway.user.beans.UserDeleteFailed
import nl.itzitzo.auth.gateway.user.beans.UserDeleteSuccess
import nl.itzitzo.auth.gateway.user.beans.UserLoginResult
import nl.itzitzo.auth.gateway.user.beans.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.beans.UserLogoutFailed
import nl.itzitzo.auth.gateway.user.beans.UserLogoutResult
import nl.itzitzo.auth.gateway.user.beans.UserLogoutSuccess
import nl.itzitzo.auth.gateway.user.beans.UserNotFound
import nl.itzitzo.auth.gateway.user.beans.UserPasswordInvalid
import nl.itzitzo.auth.gateway.user.beans.UserSignupResult
import nl.itzitzo.auth.gateway.user.beans.UserUnverifiedSignupSuccess
import nl.itzitzo.auth.gateway.user.beans.UserVerifiedSignupFailed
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
    val userByEmail = userRepository.findUserByEmail(email) ?: return UserNotFound

    if (!checkPassword(password, userByEmail.password)) {
      return UserPasswordInvalid
    }

    val accessToken = jwtTokenProvider.createToken(userByEmail.username, mapOf("auth" to "ROLE_USER"))

    return UserLoginSuccess(UserAuthentication(userByEmail.id, accessToken, "refreshToken"))
  }

  fun signup(
    email: String,
    password: String,
  ): UserSignupResult =
    try {
      val userId = userRepository.createUser(email, password)
      UserUnverifiedSignupSuccess(UserAuthentication(userId))
    } catch (_: Exception) {
      UserVerifiedSignupFailed
    }

  fun logout(exchange: ServerWebExchange): UserLogoutResult =
    exchange.getSessionParameters().accessToken?.let { token ->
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
}
