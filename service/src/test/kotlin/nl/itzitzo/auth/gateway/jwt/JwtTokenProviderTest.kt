package nl.itzitzo.auth.gateway.jwt

import io.jsonwebtoken.Jwts
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import nl.itzitzo.auth.gateway.jwt.JwtTokenProvider.TokenType
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.util.Base64

class JwtTokenProviderTest {
  @Test
  fun `createToken should generate a valid JWT with expected claims`() {
    val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val provider =
      JwtTokenProvider(
        Base64.getEncoder().encodeToString(
          keyPair.private.encoded,
        ),
        Base64.getEncoder().encodeToString(keyPair.public.encoded),
        24L,
        10L,
      )

    val userName = "testuser"
    val userRoles = mapOf("auth" to "ROLE_USER")
    val token = provider.createToken(userName, userRoles, TokenType.ACCESS)

    assertNotNull(token)
    token.shouldNotBeNull()

    val claims =
      Jwts
        .parser()
        .setSigningKey(keyPair.public)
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

  @Test
  fun `validateToken should validate RS256 token with configured public key`() {
    val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val provider =
      JwtTokenProvider(
        Base64.getEncoder().encodeToString(keyPair.private.encoded),
        Base64.getEncoder().encodeToString(keyPair.public.encoded),
        24L,
        10L,
      )

    val token = provider.createToken("testuser", mapOf("auth" to "ROLE_USER"), TokenType.ACCESS)

    provider.validateToken(token) shouldBe true
  }
}
