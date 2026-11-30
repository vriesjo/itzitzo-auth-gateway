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

  fun login(authRequest: AuthRequest): LoginResponse? {
    val response =
      webClient
        .post()
        .uri("/gateway/login")
        .bodyValue(authRequest)
        .exchangeToMono { response ->
          if (response.statusCode().is2xxSuccessful()) {
            response.bodyToMono(LoginResponse::class.java)
          } else {
            response.bodyToMono(ErrorResponse::class.java)
          }
        }.block()

    return when (response) {
      is LoginResponse -> response
      is ErrorResponse -> LoginResponse(response.httpStatus)
      else -> null
    }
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
