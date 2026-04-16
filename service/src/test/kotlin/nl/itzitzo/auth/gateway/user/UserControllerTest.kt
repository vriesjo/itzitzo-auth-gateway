package nl.itzitzo.auth.gateway.user

import io.mockk.every
import io.mockk.mockk
import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.user.api.UserController
import nl.itzitzo.auth.gateway.user.domain.service.UserService
import nl.itzitzo.auth.gateway.user.domain.UserVerifyFailed
import nl.itzitzo.auth.gateway.user.domain.UserVerifySuccess
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class UserControllerTest {
  private val userService: UserService = mockk()
  private val userController = UserController(userService)

  @Test
  fun `verify returns 200 when verification succeeds`() {
    every { userService.verify(any(), any()) } returns UserVerifySuccess

    val response = userController.verify(AuthRequest("user@example.com", "password"))

    assertEquals(HttpStatus.OK, response.statusCode)
  }

  @Test
  fun `verify returns 401 when verification fails`() {
    every { userService.verify(any(), any()) } returns UserVerifyFailed

    val response = userController.verify(AuthRequest("user@example.com", "password"))

    assertEquals(HttpStatus.UNAUTHORIZED, response.statusCode)
  }
}
