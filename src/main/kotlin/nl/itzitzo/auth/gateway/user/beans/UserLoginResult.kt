package nl.itzitzo.auth.gateway.user.beans

sealed class UserLoginResult(
  val status: Int,
)

sealed class UserSignupResult(
  val status: Int,
)

class UserUnverifiedSignupSuccess(
  val authentication: UserAuthentication,
) : UserSignupResult(201)

class UserVerifiedSignupFailed : UserSignupResult(400)

class UserLoginSuccess(
  val authentication: UserAuthentication,
) : UserLoginResult(200)

object UserNotFound : UserLoginResult(404)

object UserPasswordInvalid : UserLoginResult(401)

data class UserAuthentication(
  val userId: Int,
  val accessToken: String? = null,
  val refreshToken: String? = null,
)
