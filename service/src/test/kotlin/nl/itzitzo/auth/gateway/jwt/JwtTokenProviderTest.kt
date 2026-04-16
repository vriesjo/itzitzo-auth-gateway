package nl.itzitzo.auth.gateway.jwt

import io.jsonwebtoken.Jwts
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils
import java.security.KeyPairGenerator
import java.util.Base64

class JwtTokenProviderTest {
  @Test
  fun `createToken should generate a valid JWT with expected claims`() {
    val provider = JwtTokenProvider()
    val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    ReflectionTestUtils.setField(provider, "privateKeyBase64", Base64.getEncoder().encodeToString(keyPair.private.encoded))
    ReflectionTestUtils.setField(provider, "publicKeyBase64", Base64.getEncoder().encodeToString(keyPair.public.encoded))
    ReflectionTestUtils.setField(provider, "validityInMilliseconds", 3600000L)

    val userName = "testuser"
    val userRoles = mapOf("auth" to "ROLE_USER")
    val token = provider.createToken(userName, userRoles)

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
    val provider = JwtTokenProvider()
    val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    ReflectionTestUtils.setField(provider, "privateKeyBase64", Base64.getEncoder().encodeToString(keyPair.private.encoded))
    ReflectionTestUtils.setField(provider, "publicKeyBase64", Base64.getEncoder().encodeToString(keyPair.public.encoded))
    ReflectionTestUtils.setField(provider, "validityInMilliseconds", 3600000L)

    val token = provider.createToken("testuser", mapOf("auth" to "ROLE_USER"))

    provider.validateToken(token) shouldBe true
  }
}
