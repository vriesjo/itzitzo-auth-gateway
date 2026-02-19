package nl.itzitzo.auth.gateway

import com.vaadin.flow.server.auth.AnonymousAllowed
import com.vaadin.hilla.BrowserCallable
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

  fun signup(userSignupRecord: UserSignupRecord): String {
    userAdapter.signup(
      AuthRequest(
        email = userSignupRecord.email ?: error("Email cannot be null"),
        password = userSignupRecord.password ?: error("Password cannot be null"),
      ),
    )
    return "Success"
  }

  fun login(userSignupRecord: UserSignupRecord): LoginResponse? {
    val response =
      userAdapter.login(
        AuthRequest(
          email = userSignupRecord.email ?: error("Email cannot be null"),
          password = userSignupRecord.password ?: error("Password cannot be null"),
        ),
      )
    return response ?: error("Login failed")
  }
}
