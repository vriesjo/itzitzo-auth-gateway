package nl.itzitzo.auth.gateway.domain.provider

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import nl.itzitzo.auth.gateway.application.JwtTokenSettings
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.ZonedDateTime
import java.util.Base64
import java.util.Date

/**
 * This service is responsible for creating and validating JWT tokens.
 * It uses RSA keys for signing and verifying the tokens, which provides a secure way to ensure that tokens are not tampered with.
 *
 * The private key is used to sign the JWT tokens, while the public key is used to verify the signatures of incoming tokens.
 * Both keys are expected to be provided as Base64-encoded strings in the application's configuration properties.
 *
 * The `createToken` method generates a JWT token containing the user's name and roles, with an expiration time based
 * on the configured validity length (by default 1 hour).
 *
 * The `validateToken` method checks if a given token is valid by verifying its signature using the public key.
 */
class JwtTokenProvider(
  private val jwtTokenSettings: JwtTokenSettings,
) {
  init {
    require(jwtTokenSettings.privateKeyBase64.isNotBlank()) { "JWT private key must not be blank." }
    require(jwtTokenSettings.publicKeyBase64.isNotBlank()) { "JWT public key must not be blank." }
    require(jwtTokenSettings.validityAccessTokenInHours >= 4) { "JWT access token validity must be greater than 4." }
    require(jwtTokenSettings.validityRefreshTokenInDays >= 10) { "JWT refresh token validity must be greater than 10." }
  }

  enum class TokenType {
    ACCESS,
    REFRESH,
  }

  /**
   * The JWT token is created with the subject set to the user's name, the issued time set to the current time, and the expiration time set based on the configured validity length.
   * The claims include the user's roles, which can be used for authorization purposes when validating the token later on.
   * The token is signed using the RS256 algorithm with the provided private key.
   */
  fun createToken(
    userName: String,
    userRoles: Map<String, String>,
    tokenType: TokenType,
    sessionId: String? = null,
  ): String {
    val now = System.currentTimeMillis()
    val expiration =
      when (tokenType) {
        TokenType.ACCESS -> {
          Date.from(
            ZonedDateTime.now().plusHours(jwtTokenSettings.validityAccessTokenInHours).toInstant(),
          )
        }

        TokenType.REFRESH -> {
          Date.from(
            ZonedDateTime.now().plusDays(jwtTokenSettings.validityRefreshTokenInDays).toInstant(),
          )
        }
      }
    val claims =
      buildMap {
        put("roles", userRoles)
        if (!sessionId.isNullOrBlank()) {
          put(SESSION_ID_CLAIM, sessionId)
        }
      }
    return Jwts
      .builder()
      .setSubject(userName)
      .setIssuedAt(Date(now))
      .setExpiration(expiration)
      .addClaims(claims)
      .signWith(SignatureAlgorithm.RS256, parsePrivateKey(jwtTokenSettings.privateKeyBase64))
      .compact()
  }

  /**
   * Returns the `sid` claim after the signature verifies.
   * A blank claim, a missing claim, or an invalid token returns null.
   */
  fun sessionId(token: String): String? =
    try {
      val claims =
        Jwts
          .parser()
          .setSigningKey(parsePublicKey(jwtTokenSettings.publicKeyBase64))
          .parseClaimsJws(token)
          .body
      claims[SESSION_ID_CLAIM] as? String
    } catch (_: Exception) {
      null
    }

  /**
   * Decode the public key from Base64 and create a PublicKey instance
   * This is necessary because Jwts.parser() requires a PublicKey object to verify the token's signature
   * The public key is expected to be in X.509 format, which is standard for RSA public keys
   * If the token is valid, parseClaimsJws will return the claims without throwing an exception
   */
  fun validateToken(token: String): Boolean =
    try {
      val keyBytes =
        Base64
          .getDecoder()
          .decode(jwtTokenSettings.publicKeyBase64)
      val keySpec = X509EncodedKeySpec(keyBytes)
      val keyFactory = KeyFactory.getInstance("RSA")
      val publicKey = keyFactory.generatePublic(keySpec)

      // TODO we can check the claim and the roles to apply some RBAC if needed.

      val claims =
        Jwts
          .parser()
          .setSigningKey(publicKey)
          .parseClaimsJws(token) // throws if invalid
      true
    } catch (_: Exception) {
      false
    }

  // Helper function to wrap the public key in PEM format for external use
  fun getWrappedPublicKey(): String {
    val wrappedBody = jwtTokenSettings.publicKeyBase64.chunked(64).joinToString("\n")
    return "-----BEGIN PUBLIC KEY-----\n$wrappedBody\n-----END PUBLIC KEY-----"
  }

  // Helper functions to parse keys from Base64-encoded strings
  private fun parsePrivateKey(privateKey: String): PrivateKey =
    try {
      KeyFactory
        .getInstance("RSA")
        .generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKey)))
    } catch (exception: Exception) {
      throw IllegalArgumentException(
        "Invalid JWT private key format; expected Base64-encoded PKCS#8 RSA key",
        exception,
      )
    }

  // Helper function to parse the public key from a Base64-encoded string
  private fun parsePublicKey(publicKey: String): PublicKey =
    try {
      KeyFactory
        .getInstance("RSA")
        .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)))
    } catch (exception: Exception) {
      throw IllegalArgumentException("Invalid JWT public key format; expected Base64-encoded X.509 RSA key", exception)
    }

  private companion object {
    const val SESSION_ID_CLAIM = "sid"
  }
}
