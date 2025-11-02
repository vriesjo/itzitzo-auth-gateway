package nl.itzitzo.auth.gateway.user

import nl.itzitzo.auth.gateway.jwt.JwtTokenProvider
import nl.itzitzo.auth.gateway.user.beans.UserAuthentication
import nl.itzitzo.auth.gateway.user.beans.UserLoginResult
import nl.itzitzo.auth.gateway.user.beans.UserLoginSuccess
import nl.itzitzo.auth.gateway.user.beans.UserNotFound
import nl.itzitzo.auth.gateway.user.beans.UserPasswordInvalid
import nl.itzitzo.auth.gateway.user.beans.UserSignupResult
import nl.itzitzo.auth.gateway.user.beans.UserUnverifiedSignupSuccess
import nl.itzitzo.auth.gateway.user.beans.UserVerifiedSignupFailed
import nl.itzitzo.auth.gateway.utils.checkPassword
import org.springframework.stereotype.Service

@Service
class UserService(
  private val userRepository: UserRepository,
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
    } catch (e: Exception) {
      UserVerifiedSignupFailed()
    }
}
