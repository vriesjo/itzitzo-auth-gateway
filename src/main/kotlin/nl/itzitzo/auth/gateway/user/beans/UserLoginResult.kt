package nl.itzitzo.auth.gateway.user.beans

sealed class UserLoginResult(
  val status: Int,
)

class UserLoginSuccess(
  val authentication: UserAuthentication,
) : UserLoginResult(200)

object UserNotFound : UserLoginResult(404)

object UserPasswordInvalid : UserLoginResult(401)

data class UserAuthentication(
  val userId: Int,
  val accessToken: String,
  val refreshToken: String,
)
