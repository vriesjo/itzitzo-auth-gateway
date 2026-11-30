package nl.itzitzo.auth.gateway.adapter

import com.fasterxml.jackson.databind.ObjectMapper
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.config.UserClientProperties
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class UserAdapterTest {
  private lateinit var mockWebServer: MockWebServer
  private lateinit var userAdapter: UserAdapter
  private val objectMapper = ObjectMapper()

  @BeforeEach
  fun setUp() {
    mockWebServer = MockWebServer()
    mockWebServer.start()

    val properties =
      UserClientProperties().copy(
        baseUrl = mockWebServer.url("/").toString().removeSuffix("/"),
      )

    userAdapter = UserAdapter(properties)
  }

  @AfterEach
  fun tearDown() {
    mockWebServer.shutdown()
  }

  @Test
  fun `getUsers should return list of users`() {
    mockWebServer.enqueue(jsonResponse(userListBody))

    val result = userAdapter.getUsers(true)

    assertEquals(2, result.size)
    assertEquals(1, result[0].userId)
    assertEquals("user1@example.com", result[0].email)
    assertEquals(true, result[0].verified)
    val request = mockWebServer.takeRequest()
    assertEquals("GET", request.method)
    assertEquals("/gateway/users?isVerified=true", request.path)
  }

  @Test
  fun `getUserSummary should return user summary`() {
    mockWebServer.enqueue(
      jsonResponse(
        """
        {
          "activeUsers": 10,
          "expiredSignups": 5
        }
        """.trimIndent(),
      ),
    )

    val result = userAdapter.getUserSummary()

    assertNotNull(result)
    assertEquals(10, result.activeUsers)
    assertEquals(5, result.expiredSignups)
    val request = mockWebServer.takeRequest()
    assertEquals("GET", request.method)
    assertEquals("/gateway/user/summary", request.path)
  }

  @Test
  fun `login should post a Base64 password and keep the session cookie`() {
    mockWebServer.enqueue(
      jsonResponse(
        """
        {
          "httpStatus": 200,
          "user": {
            "userId": 1,
            "email": "test@example.com",
            "verified": true
          },
          "csrfToken": "csrf-token",
          "sessionCookieExpiresAt": "2026-10-01T14:00:00.000+0000"
        }
        """.trimIndent(),
      ).addHeader("Set-Cookie", "cookie-session=session-id; Path=/; HttpOnly; Secure; SameSite=Lax"),
    )

    val result = userAdapter.login(AuthRequest("test@example.com", "password"))

    assertNotNull(result)
    assertEquals(200, result.response?.httpStatus)
    assertEquals(1, result.response?.user?.userId)
    assertEquals("csrf-token", result.response?.csrfToken)
    assertEquals("session-id", result.sessionCookie)
    val request = mockWebServer.takeRequest()
    assertEquals("POST", request.method)
    assertEquals("/gateway/login", request.path)
    assertEquals("test@example.com", request.jsonField("email"))
    assertEquals(Base64.getEncoder().encodeToString("password".toByteArray(Charsets.UTF_8)), request.jsonField("password"))
  }

  @Test
  fun `signup should post the raw password and return redirectUrl`() {
    mockWebServer.enqueue(
      jsonResponse(
        """
        {
          "httpStatus": 200,
          "redirectUrl": "/gateway/verify?token=raw-token",
          "user": {
            "userId": 1,
            "email": "test@example.com",
            "verified": false
          }
        }
        """.trimIndent(),
      ),
    )

    val result = userAdapter.signup(AuthRequest("test@example.com", "password"))

    assertNotNull(result)
    assertEquals(200, result.httpStatus)
    assertEquals("/gateway/verify?token=raw-token", result.redirectUrl)
    val request = mockWebServer.takeRequest()
    assertEquals("POST", request.method)
    assertEquals("/gateway/sign-up", request.path)
    assertEquals("password", request.jsonField("password"))
  }

  @Test
  fun `verify should complete asynchronously`() =
    runBlocking {
      mockWebServer.enqueue(
        jsonResponse("""{"status":"verified","message":"Account verified. Please log in.","redirectUrl":"/gateway/login"}"""),
      )

      val result = userAdapter.verify("raw-token")

      assertEquals("/gateway/login", result?.redirectUrl)
      val request = mockWebServer.takeRequest()
      assertEquals("GET", request.method)
      assertEquals("/gateway/verify?token=raw-token", request.path)
    }

  @Test
  fun `logout should send the session cookie and csrf token`() {
    mockWebServer.enqueue(MockResponse().setResponseCode(200))

    userAdapter.logout("session-id", "csrf-token")

    val request = mockWebServer.takeRequest()
    assertEquals("POST", request.method)
    assertEquals("/gateway/logout", request.path)
    assertEquals("cookie-session=session-id", request.getHeader("Cookie"))
    assertEquals("csrf-token", request.getHeader("X-CSRF-Token"))
  }

  @Test
  fun `deleteUser should complete successfully`() {
    mockWebServer.enqueue(MockResponse().setResponseCode(200))

    userAdapter.deleteUser()

    val request = mockWebServer.takeRequest()
    assertEquals("POST", request.method)
    assertEquals("/gateway/user", request.path)
  }

  private fun jsonResponse(body: String): MockResponse =
    MockResponse()
      .setResponseCode(200)
      .setHeader("Content-Type", "application/json")
      .setBody(body)

  private fun RecordedRequest.jsonField(name: String): String = objectMapper.readTree(body.snapshot().utf8()).get(name).asText()

  private companion object {
    val userListBody =
      """
      [
        {
          "userId": "1",
          "email": "user1@example.com",
          "verified": true
        },
        {
          "userId": "2",
          "email": "user2@example.com",
          "verified": false
        }
      ]
      """.trimIndent()
  }
}
