package nl.itzitzo.auth.gateway.jwt

import io.jsonwebtoken.Jwts
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils

class JwtTokenProviderTest {
  @Test
  fun `createToken should generate a valid JWT with expected claims`() {
    val provider = JwtTokenProvider()
    // Set secretKey and validityInMilliseconds via reflection since they are private
    ReflectionTestUtils.setField(provider, "secretKey", "test-secret-key")
    ReflectionTestUtils.setField(provider, "validityInMilliseconds", 3600000L)

    val userName = "testuser"
    val userRoles = mapOf("auth" to "ROLE_USER")
    val token = provider.createToken(userName, userRoles)

    assertNotNull(token)
    token.shouldNotBeNull()

    val claims =
      Jwts
        .parser()
        .setSigningKey("test-secret-key")
        .parseClaimsJws(token)
        .body

    claims.subject shouldBe userName
    claims.containsKey("roles") shouldBe true
    val roles = claims["roles"] as Map<*, *>
    userRoles shouldBe roles
    claims.issuedAt.shouldNotBeNull()
    claims.expiration.shouldNotBeNull()
    claims.expiration.after(claims.issuedAt) shouldBe true
  }
}
