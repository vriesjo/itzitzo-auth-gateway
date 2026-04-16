package nl.itzitzo.auth.gateway.user.domain

sealed class UserLoginResult(
  val status: Int,
)

sealed class UserLogoutResult(
  val status: Int,
)

sealed class UserSignupResult(
  val status: Int,
)

sealed class UserDeleteResult(
  val status: Int,
)

sealed class UserVerifyResult(
  val status: Int,
)

class UserUnverifiedSignupSuccess(
  val authentication: UserAuthentication,
) : UserSignupResult(201)

object UserUnVerifiedSignupFailed : UserSignupResult(400)

object UserLogoutFailed : UserLogoutResult(400)

object UserLogoutSuccess : UserLogoutResult(200)

object UserDeleteFailed : UserDeleteResult(400)

object UserDeleteSuccess : UserDeleteResult(200)

object UserVerifySuccess : UserVerifyResult(200)

object UserVerifyFailed : UserVerifyResult(401)

class UserLoginSuccess(
  val authentication: UserAuthentication,
) : UserLoginResult(200)

object  UserNotFound : UserLoginResult(404)

object UserPasswordInvalid : UserLoginResult(401)

object UserNotVerified : UserLoginResult(403)

data class UserAuthentication(
  val userId: Int,
  val email: String,
  val accessToken: String? = null,
  val refreshToken: String? = null,
)
