package nl.itzitzo.auth.gateway

import com.vaadin.flow.server.VaadinRequest
import com.vaadin.flow.server.VaadinResponse
import com.vaadin.flow.server.auth.AnonymousAllowed
import com.vaadin.hilla.BrowserCallable
import nl.itzitzo.auth.gateway.adapter.BrowserSessionCookie
import nl.itzitzo.auth.gateway.adapter.UserAdapter
import org.springframework.stereotype.Service

@BrowserCallable
@AnonymousAllowed
@Service
class UserEndpoint(
  private val userAdapter: UserAdapter,
) {
  fun getUserSummary(): UserSummaryResponse = userAdapter.getUserSummary()

  fun getUsers(): List<UserResponse> = userAdapter.getUsers(false) + userAdapter.getUsers(true)

  fun signup(userSignupRecord: UserSignupRecord): SignupResponse =
    userAdapter.signup(
      AuthRequest(
        email = userSignupRecord.email ?: error("Email cannot be null"),
        password = userSignupRecord.password ?: error("Password cannot be null"),
      ),
    ) ?: error("Signup failed: No response from server")

  fun verify(token: String): VerifyResponse = userAdapter.verify(token) ?: error("Verify failed: No response from server")

  fun login(userSignupRecord: UserSignupRecord): LoginResponse? {
    val call =
      userAdapter.login(
        AuthRequest(
          email = userSignupRecord.email ?: error("Email cannot be null"),
          password = userSignupRecord.password ?: error("Password cannot be null"),
        ),
      ) ?: error("Login failed: No response from server")
    val response = call.response ?: error("Login failed: No response from server")
    if (response.httpStatus != 200) {
      error("Login failed with status ${response.httpStatus}")
    }
    call.sessionCookie?.let { applySessionCookie(it) }
    return response
  }

  fun logout(csrfToken: String) {
    val sessionCookie = currentSessionCookie() ?: error("No browser session")
    userAdapter.logout(sessionCookie, csrfToken)
    applySessionCookie(sessionCookie, clear = true)
  }

  private fun currentSessionCookie(): String? =
    VaadinRequest
      .getCurrent()
      ?.cookies
      ?.firstOrNull { it.name == BrowserSessionCookie.NAME }
      ?.value

  private fun applySessionCookie(
    value: String,
    clear: Boolean = false,
  ) {
    val request = VaadinRequest.getCurrent() ?: error("No Vaadin request")
    val response = VaadinResponse.getCurrent() ?: error("No Vaadin response")
    response.addCookie(BrowserSessionCookie.build(value, request.isSecure, clear))
  }
}
