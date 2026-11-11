package nl.itzitzo.auth.gateway.domain.application

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.util.Base64
import java.util.Date
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test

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
    val token = provider.createToken(userName, userRoles, JwtTokenProvider.TokenType.ACCESS)

      Assertions.assertNotNull(token)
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

    val token = provider.createToken("testuser", mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.ACCESS)

    provider.validateToken(token) shouldBe true
  }

  @Test
  fun `validateToken rejects an expired token`() {
    val (provider, keyPair) = provider()
    val expired =
      Jwts
        .builder()
        .setSubject("testuser")
        .setIssuedAt(Date(System.currentTimeMillis() - 60_000))
        .setExpiration(Date(System.currentTimeMillis() - 1_000))
        .signWith(SignatureAlgorithm.RS256, keyPair.private)
        .compact()

    provider.validateToken(expired) shouldBe false
  }

  @Test
  fun `validateToken rejects a tampered token`() {
    val (provider, _) = provider()
    val token = provider.createToken("testuser", mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.ACCESS)
    val parts = token.split(".")
    val signature = "A".repeat(parts[2].length).let { if (it == parts[2]) "B".repeat(parts[2].length) else it }

    provider.validateToken("${parts[0]}.${parts[1]}.$signature") shouldBe false
  }

  @Test
  fun `createToken rejects a private key that is not PKCS8`() {
    val (_, keyPair) = provider()
    val publicKey = Base64.getEncoder().encodeToString(keyPair.public.encoded)

    val exception =
        shouldThrow<IllegalArgumentException> {
            JwtTokenProvider(Base64.getEncoder().encodeToString("not-a-key".toByteArray()), publicKey, 1L, 1L)
                .createToken("testuser", emptyMap(), JwtTokenProvider.TokenType.ACCESS)
        }

    exception.message shouldBe "Invalid JWT private key format; expected Base64-encoded PKCS#8 RSA key"
  }

  @Test
  fun `validateToken rejects a token when the configured public key is not X509`() {
    val keyPair = rsaKeyPair()
    val token =
      Jwts
        .builder()
        .setSubject("testuser")
        .setExpiration(Date(System.currentTimeMillis() + 60_000))
        .signWith(SignatureAlgorithm.RS256, keyPair.private)
        .compact()
    val provider =
        JwtTokenProvider(
            Base64.getEncoder().encodeToString(keyPair.private.encoded),
            Base64.getEncoder().encodeToString("not-a-key".toByteArray()),
            1L,
            1L,
        )

    Jwts
      .parser()
      .setSigningKey(keyPair.public)
      .parseClaimsJws(token)
      .body.subject shouldBe "testuser"
    provider.validateToken(token) shouldBe false
  }

  private fun provider(): Pair<JwtTokenProvider, KeyPair> {
    val keyPair = rsaKeyPair()
    return JwtTokenProvider(
        Base64.getEncoder().encodeToString(keyPair.private.encoded),
        Base64.getEncoder().encodeToString(keyPair.public.encoded),
        24L,
        10L,
    ) to keyPair
  }

  private fun rsaKeyPair(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
}
