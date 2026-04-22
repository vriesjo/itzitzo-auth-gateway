package nl.itzitzo.auth.gateway.jwt

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * This service is responsible for creating and validating JWT tokens.
 * It uses RSA keys for signing and verifying the tokens, which provides a secure way to ensure that tokens are not tampered with.
 *
 * The private key is used to sign the JWT tokens, while the public key is used to verify the signatures of incoming tokens.
 * Both keys are expected to be provided as Base64-encoded strings in the application's configuration properties.
 *
 * The `createToken` method generates a JWT token containing the user's name and roles, with an expiration time based on the configured validity length.
 * The `validateToken` method checks if a given token is valid by verifying its signature using the public key.
 */
@Service
class JwtTokenProvider(
  @Value("\${security.jwt.token.private-key-base64}") private val privateKeyBase64: String,
  @Value("\${security.jwt.token.public-key-base64}") private val publicKeyBase64: String,
  @Value("\${security.jwt.token.expire-length:3600000}") private val validityInMilliseconds: Long,
) {
  private val privateKey: PrivateKey by lazy { parsePrivateKey(privateKeyBase64) }
  private val publicKey: PublicKey by lazy { parsePublicKey(publicKeyBase64) }

  fun createToken(
    userName: String,
    userRoles: Map<String, String>,
  ): String {
    val now = System.currentTimeMillis()
    val validity = java.util.Date(now + validityInMilliseconds)
    val claims = mapOf("roles" to userRoles)
    return Jwts
      .builder()
      .setSubject(userName)
      .setIssuedAt(java.util.Date(now))
      .setExpiration(validity)
      .addClaims(claims)
      .signWith(SignatureAlgorithm.RS256, privateKey)
      .compact()
  }

  fun validateToken(token: String): Boolean =
    try {
      val keyBytes =
        Base64
          .getDecoder()
          .decode(publicKeyBase64)
      val keySpec = X509EncodedKeySpec(keyBytes)
      val keyFactory = KeyFactory.getInstance("RSA")
      val publicKey = keyFactory.generatePublic(keySpec)

      Jwts
        .parser()
        .setSigningKey(publicKey)
        .parseClaimsJws(token) // throws if invalid
      true
    } catch (_: Exception) {
      false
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
}
