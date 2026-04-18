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

@Service
class JwtTokenProvider {
  @Value("\${security.jwt.token.private-key-base64:}")
  private val privateKeyBase64: String? = null

  @Value("\${security.jwt.token.public-key-base64:}")
  private val publicKeyBase64: String? = null

  @Value("\${security.jwt.token.expire-length:3600000}")
  private val validityInMilliseconds: Long = 3600000 // 1h

  private val privateKey: PrivateKey by lazy {
    require(!privateKeyBase64.isNullOrBlank()) { "JWT private key must not be null or blank" }
    parsePrivateKey(privateKeyBase64)
  }
  private val publicKey: PublicKey by lazy {
    require(!publicKeyBase64.isNullOrBlank()) { "JWT public key must not be null or blank" }
    parsePublicKey(publicKeyBase64)
  }

  /**
   * Create JWT token for given user name and roles.
   * @param userName the user name
   * @param userRoles the user roles
   * @return the JWT token
   */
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
        java.util.Base64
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

  private fun parsePrivateKey(privateKey: String): PrivateKey =
    try {
      KeyFactory
        .getInstance("RSA")
        .generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKey)))
    } catch (exception: Exception) {
      throw IllegalArgumentException("Invalid JWT private key format; expected Base64-encoded PKCS#8 RSA key", exception)
    }

  private fun parsePublicKey(publicKey: String): PublicKey =
    try {
      KeyFactory
        .getInstance("RSA")
        .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)))
    } catch (exception: Exception) {
      throw IllegalArgumentException("Invalid JWT public key format; expected Base64-encoded X.509 RSA key", exception)
    }
}
