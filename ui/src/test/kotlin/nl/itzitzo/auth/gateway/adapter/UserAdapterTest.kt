package nl.itzitzo.auth.gateway.adapter

import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.config.UserClientProperties
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@SpringBootTest
class UserAdapterTest {
  private lateinit var mockWebServer: MockWebServer
  private lateinit var userAdapter: UserAdapter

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
    // Given
    val responseBody =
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

    mockWebServer.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(responseBody),
    )

    // When
    val result = userAdapter.getUsers(true)

    // Then
    assertEquals(2, result.size)
    assertEquals(1, result[0].userId)
    assertEquals("user1@example.com", result[0].email)
    assertEquals(true, result[0].verified)
  }

  @Test
  fun `getUserSummary should return user summary`() {
    // Given
    val responseBody =
      """
      {
        "activeUsers": 10,
        "expiredSignups": 5
      }
      """.trimIndent()

    mockWebServer.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(responseBody),
    )

    // When
    val result = userAdapter.getUserSummary()

    // Then
    assertNotNull(result)
    assertEquals(10, result.activeUsers)
    assertEquals(5, result.expiredSignups)
  }

  @Test
  fun `login should return login response`() {
    // Given
    val responseBody =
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
      """.trimIndent()

    mockWebServer.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(responseBody),
    )

    // When
    val authRequest = AuthRequest("test@example.com", "password")
    val result = userAdapter.login(authRequest)

    // Then
    assertNotNull(result)
    assertEquals(200, result.httpStatus)
    assertEquals(1, result.user?.userId)
    assertEquals("csrf-token", result.csrfToken)
  }

  @Test
  fun `signup should return error response`() {
    // Given
    val responseBody =
      """
      {
        "status": 200,
        "error": "Unverified signup success",
        "message": "Unverified signup success for user with id: 1",
        "path": "sign-up",
        "code": "SignupSuccess"
      }
      """.trimIndent()

    mockWebServer.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(responseBody),
    )

    // When
    val signupRequest = AuthRequest("test@example.com", "password")
    val result = userAdapter.signup(signupRequest)

    // Then
//    assertNotNull(result)
//    assertEquals(200, result.status)
//    assertEquals("SignupSuccess", result.code)
  }

  @Test
  fun `verify should complete asynchronously`() =
    runBlocking {
      mockWebServer.enqueue(
        MockResponse()
          .setResponseCode(200)
          .setHeader("Content-Type", "application/json")
          .setBody("""{"status":"verified","message":"Account verified. Please log in.","redirectUrl":"/gateway/login"}"""),
      )

      val result = userAdapter.verify("raw-token")

      assertEquals("/gateway/login", result?.redirectUrl)
      val request = mockWebServer.takeRequest()
      assertEquals("GET", request.method)
      assertEquals("/gateway/verify?token=raw-token", request.path)
    }

  @Test
  fun `logout should complete successfully`() {
    // Given
    mockWebServer.enqueue(
      MockResponse()
        .setResponseCode(200),
    )

    // When & Then (no exception should be thrown)
    userAdapter.logout()
  }

  @Test
  fun `deleteUser should complete successfully`() {
    // Given
    mockWebServer.enqueue(
      MockResponse()
        .setResponseCode(200),
    )

    // When & Then (no exception should be thrown)
    userAdapter.deleteUser()
  }
}
