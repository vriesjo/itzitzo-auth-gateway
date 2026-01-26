package nl.itzitzo.auth.gateway.jwt

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service

@Service
class JwtTokenProvider {
  @Value("\${security.jwt.token.secret-key:secret-key}")
  private val secretKey: String? = null

  @Value("\${security.jwt.token.expire-length:3600000}")
  private val validityInMilliseconds: Long = 3600000 // 1h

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
    require(!secretKey.isNullOrBlank()) { "JWT secret key must not be null or blank" }
    val now = System.currentTimeMillis()
    val validity = java.util.Date(now + validityInMilliseconds)
    val claims = mapOf("roles" to userRoles)
    return Jwts
      .builder()
      .setSubject(userName)
      .setIssuedAt(java.util.Date(now))
      .setExpiration(validity)
      .addClaims(claims)
      .signWith(SignatureAlgorithm.HS256, secretKey)
      .compact()
  }

  fun validateToken(token: String): Boolean =
    try {
      Jwts.parser().setSigningKey(secretKey).parseClaimsJws(token)
      true
    } catch (_: Exception) {
      false
    }
}
