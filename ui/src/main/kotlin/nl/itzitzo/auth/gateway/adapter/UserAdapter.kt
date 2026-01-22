package nl.itzitzo.auth.gateway.adapter

import nl.itzitzo.auth.gateway.ErrorResponse
import nl.itzitzo.auth.gateway.LoginRequest
import nl.itzitzo.auth.gateway.LoginResponse
import nl.itzitzo.auth.gateway.SignupRequest
import nl.itzitzo.auth.gateway.UserResponse
import nl.itzitzo.auth.gateway.UserSummaryResponse
import nl.itzitzo.auth.gateway.config.UserClientProperties
import org.springframework.core.ParameterizedTypeReference
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient

@Component
class UserAdapter(
  userClientProperties: UserClientProperties,
) {
  private val webClient: WebClient =
    WebClient
      .builder()
      .baseUrl(userClientProperties.baseUrl)
      .defaultHeader("Content-Type", "application/json")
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

  fun login(loginRequest: LoginRequest): LoginResponse? {
    val response =
      webClient
        .post()
        .uri("/gateway/login")
        .bodyValue(loginRequest)
        .retrieve()
        .bodyToMono(LoginResponse::class.java)
        .block()

    return response
  }

  fun signup(signupRequest: SignupRequest): ErrorResponse? {
    val response =
      webClient
        .post()
        .uri("/gateway/sign-up")
        .bodyValue(signupRequest)
        .retrieve()
        .bodyToMono(ErrorResponse::class.java)
        .block()

    return response
  }

  fun logout() {
    webClient
      .post()
      .uri("/gateway/logout")
      .retrieve()
      .bodyToMono(Void::class.java)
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
}
