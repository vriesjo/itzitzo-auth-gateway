package nl.itzitzo.auth.gateway.adapter

import nl.itzitzo.auth.gateway.AuthRequest
import nl.itzitzo.auth.gateway.ErrorResponse
import nl.itzitzo.auth.gateway.LoginResponse
import nl.itzitzo.auth.gateway.SignupResponse
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.VerifyResponse
import nl.itzitzo.auth.gateway.config.UserClientProperties
import org.springframework.core.ParameterizedTypeReference
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import java.util.Base64

data class LoginCall(
  val response: LoginResponse?,
  val sessionCookie: String?,
)

@Component
class UserAdapter(
  userClientProperties: UserClientProperties,
) {
  private val webClient: WebClient =
    WebClient
      .builder()
      .baseUrl(userClientProperties.baseUrl)
      .defaultHeader(HttpHeaders.CONTENT_TYPE, "application/json")
      .build()

  fun getUsers(isVerified: Boolean): List<UserResponse> {
    val response =
      webClient
        .get()
        .uri { uriBuilder ->
          uriBuilder
            .path("/gateway/users")
            .queryParam("isVerified", isVerified)
            .build()
        }.retrieve()
        .bodyToMono(object : ParameterizedTypeReference<List<UserResponse>>() {})
        .block()

    return response ?: emptyList()
  }

  fun getUserSummary(): UserSummaryResponse {
    val response =
      webClient
        .get()
        .uri("/gateway/user/summary")
        .retrieve()
        .bodyToMono(UserSummaryResponse::class.java)
        .block() ?: UserSummaryResponse(0, 0)

    return response
  }

  fun login(authRequest: AuthRequest): LoginCall? {
    val encoded =
      authRequest.copy(
        password =
          Base64
            .getEncoder()
            .encodeToString(authRequest.password.toByteArray(Charsets.UTF_8)),
      )
    return webClient
      .post()
      .uri("/gateway/login")
      .bodyValue(encoded)
      .exchangeToMono { clientResponse ->
        val sessionCookie = sessionCookie(clientResponse)
        if (clientResponse.statusCode().is2xxSuccessful) {
          clientResponse.bodyToMono(LoginResponse::class.java).map { body ->
            LoginCall(body, sessionCookie)
          }
        } else {
          clientResponse
            .bodyToMono(ErrorResponse::class.java)
            .switchIfEmpty(Mono.just(ErrorResponse(httpStatus = clientResponse.statusCode().value(), message = null)))
            .map { errorBody ->
              LoginCall(LoginResponse(httpStatus = errorBody.httpStatus), sessionCookie)
            }
        }
      }.block()
  }

  fun signup(signupRequest: AuthRequest): SignupResponse? =
    webClient
      .post()
      .uri("/gateway/sign-up")
      .bodyValue(signupRequest)
      .retrieve()
      .bodyToMono(SignupResponse::class.java)
      .block()

  fun verify(token: String): VerifyResponse? =
    webClient
      .get()
      .uri { builder ->
        builder
          .path("/gateway/verify")
          .queryParam("token", token)
          .build()
      }.retrieve()
      .bodyToMono(VerifyResponse::class.java)
      .block()

  fun logout(
    sessionCookie: String,
    csrfToken: String,
  ) {
    webClient
      .post()
      .uri("/gateway/logout")
      .header(HttpHeaders.COOKIE, "${BrowserSessionCookie.NAME}=$sessionCookie")
      .header(CSRF_HEADER, csrfToken)
      .retrieve()
      .toBodilessEntity()
      .block()
  }

  fun deleteUser() {
    webClient
      .post()
      .uri("/gateway/user")
      .retrieve()
      .bodyToMono(Void::class.java)
      .block()
  }

  private fun sessionCookie(response: ClientResponse): String? = response.cookies().getFirst(BrowserSessionCookie.NAME)?.value

  private companion object {
    const val CSRF_HEADER = "X-CSRF-Token"
  }
}
