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

  fun createToken(
    userName: String,
    userRoles: Map<String, String>,
  ): String =
    Jwts
      .builder()
//      .setHeaderParam("typ", "JWT")
//      .setHeaderParam("alg", "HMAC")
      .setSubject(userName)
      .setClaims(userRoles)
//      .setExpiration(java.util.Date(System.currentTimeMillis() + validityInMilliseconds))
      .signWith(SignatureAlgorithm.HS256, secretKey)
      .compact()

  fun validateToken(token: String): Boolean =
    try {
      Jwts.parser().setSigningKey(secretKey).parseClaimsJws(token)
      true
    } catch (_: Exception) {
      false
    }
}
