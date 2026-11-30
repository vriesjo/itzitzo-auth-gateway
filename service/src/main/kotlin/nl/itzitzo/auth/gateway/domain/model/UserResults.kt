package nl.itzitzo.auth.gateway.domain.model

/**
 * Sealed classes representing the results of user-related operations such as login, logout, signup, verification, and deletion.
 *
 * Violates the open-closed principle, but from a controller flow perspective it's easier to handle these different cases,
 * instead of throwing exceptions and catching them in the controller, we can return a result object that contains the status
 * and any relevant data.
 */

sealed class UserLoginResult(
  val status: Int,
) {
  class UserLoginSuccess(
    val authentication: UserAuthentication,
  ) : UserLoginResult(200)

  object UserNotFound : UserLoginResult(404)

  object UserPasswordInvalid : UserLoginResult(401)

  object UserNotVerified : UserLoginResult(403)
}

sealed class VerifyTokenResult(
  val status: Int,
) {
  object VerifyTokenValid : VerifyTokenResult(200)

  object VerifyTokenInvalid : VerifyTokenResult(401)
}

sealed class UserLogoutResult(
  val status: Int,
) {
  object UserLogoutFailed : UserLogoutResult(400)

  object UserLogoutSuccess : UserLogoutResult(200)
}

sealed class UserSignupResult(
  val status: Int,
) {
  object UserUnVerifiedSignupFailed : UserSignupResult(400)

  class UserUnverifiedSignupSuccess(
    val authentication: UserAuthentication,
    val redirectUrl: String,
  ) : UserSignupResult(201)
}

sealed class UserVerifyResult(
  val status: Int,
) {
  object UserVerifySuccess : UserVerifyResult(200)

  object UserAlreadyVerified : UserVerifyResult(200)

  object UserVerifyFailed : UserVerifyResult(401)
}

sealed class UserDeleteResult(
  val status: Int,
) {
  object UserDeleteFailed : UserDeleteResult(400)

  object UserDeleteSuccess : UserDeleteResult(200)
}

data class UserAuthentication(
  val userId: Int,
  val email: String,
  val accessToken: String? = null,
  val refreshToken: String? = null,
)
