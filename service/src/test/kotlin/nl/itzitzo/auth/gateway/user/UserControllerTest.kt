package nl.itzitzo.auth.gateway.user

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.user.api.UserController
import nl.itzitzo.auth.gateway.user.domain.UserVerifyResult
import nl.itzitzo.auth.gateway.user.domain.service.UserService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class UserControllerTest {
  private val userService: UserService = mockk()
  private val userController = UserController(userService)

  @Test
  fun `verify returns 200 when verification succeeds`() {
    coEvery { userService.verify(any(), any()) } returns UserVerifyResult.UserVerifySuccess

    val response = runBlocking { userController.verify(AuthRequest("user@example.com", "password")) }

    assertEquals(HttpStatus.OK, response.statusCode)
  }

  @Test
  fun `verify returns 401 when verification fails`() {
    coEvery { userService.verify(any(), any()) } returns UserVerifyResult.UserVerifyFailed

    val response = runBlocking { userController.verify(AuthRequest("user@example.com", "password")) }

    assertEquals(HttpStatus.UNAUTHORIZED, response.statusCode)
  }
}
