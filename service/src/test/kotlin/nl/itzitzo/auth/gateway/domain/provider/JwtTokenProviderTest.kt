package nl.itzitzo.auth.gateway.domain.provider

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import nl.itzitzo.auth.gateway.application.JwtTokenSettings
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.util.Base64
import java.util.Date

class JwtTokenProviderTest {
  @Test
  fun `createToken should generate a valid JWT with expected claims`() {
    val keyPair = rsaKeyPair()
    val provider = provider(keyPair)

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
    claims["sid"] shouldBe null
  }

  @Test
  fun `createToken stores sid and sessionId reads it back`() {
    val keyPair = rsaKeyPair()
    val provider = provider(keyPair)
    val token =
      provider.createToken(
        "testuser",
        mapOf("auth" to "ROLE_USER"),
        JwtTokenProvider.TokenType.ACCESS,
        "cookie-session:abc",
      )

    provider.sessionId(token) shouldBe "cookie-session:abc"
  }

  @Test
  fun `sessionId returns null when the token is invalid or sid is absent`() {
    val keyPair = rsaKeyPair()
    val provider = provider(keyPair)
    val token = provider.createToken("testuser", mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.ACCESS)

    provider.sessionId(token) shouldBe null
    provider.sessionId("not-a-jwt") shouldBe null
  }

  @Test
  fun `validateToken should validate RS256 token with configured public key`() {
    val keyPair = rsaKeyPair()
    val provider = provider(keyPair)
    val token = provider.createToken("testuser", mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.ACCESS)

    provider.validateToken(token) shouldBe true
  }

  @Test
  fun `validateToken rejects an expired token`() {
    val keyPair = rsaKeyPair()
    val provider = provider(keyPair)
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
    val provider = provider(rsaKeyPair())
    val token = provider.createToken("testuser", mapOf("auth" to "ROLE_USER"), JwtTokenProvider.TokenType.ACCESS)
    val parts = token.split(".")
    val signature = "A".repeat(parts[2].length).let { if (it == parts[2]) "B".repeat(parts[2].length) else it }

    provider.validateToken("${parts[0]}.${parts[1]}.$signature") shouldBe false
  }

  @Test
  fun `createToken rejects a private key that is not PKCS8`() {
    val keyPair = rsaKeyPair()
    val provider =
      provider(
        privateKey = Base64.getEncoder().encodeToString("not-a-key".toByteArray()),
        publicKey = Base64.getEncoder().encodeToString(keyPair.public.encoded),
      )

    val exception =
      shouldThrow<IllegalArgumentException> {
        provider.createToken("testuser", emptyMap(), JwtTokenProvider.TokenType.ACCESS)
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
      provider(
        privateKey = Base64.getEncoder().encodeToString(keyPair.private.encoded),
        publicKey = Base64.getEncoder().encodeToString("not-a-key".toByteArray()),
      )

    Jwts
      .parser()
      .setSigningKey(keyPair.public)
      .parseClaimsJws(token)
      .body.subject shouldBe "testuser"
    provider.validateToken(token) shouldBe false
  }

  @Test
  fun `getWrappedPublicKey returns the configured key as PEM`() {
    val publicKey = "A".repeat(140)
    val provider = provider(publicKey = publicKey)

    provider.getWrappedPublicKey() shouldBe
      "-----BEGIN PUBLIC KEY-----\n${publicKey.chunked(64).joinToString("\n")}\n-----END PUBLIC KEY-----"
  }

  @Test
  fun `construction rejects a blank key`() {
    shouldThrow<IllegalArgumentException> {
      provider(privateKey = " ")
    }.message shouldBe "JWT private key must not be blank."

    shouldThrow<IllegalArgumentException> {
      provider(publicKey = " ")
    }.message shouldBe "JWT public key must not be blank."
  }

  private fun provider(
    keyPair: KeyPair = rsaKeyPair(),
    privateKey: String = Base64.getEncoder().encodeToString(keyPair.private.encoded),
    publicKey: String = Base64.getEncoder().encodeToString(keyPair.public.encoded),
  ): JwtTokenProvider =
    JwtTokenProvider(
      JwtTokenSettings(
        privateKeyBase64 = privateKey,
        publicKeyBase64 = publicKey,
        validityAccessTokenInHours = 24,
        validityRefreshTokenInDays = 10,
      ),
    )

  private fun rsaKeyPair(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
}
