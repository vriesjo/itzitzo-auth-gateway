package nl.itzitzo.auth.gateway.infra.inbound.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.authentication.ReactiveAuthenticationManager
import org.springframework.security.config.Customizer
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity
import org.springframework.security.config.web.server.ServerHttpSecurity
import org.springframework.security.web.server.SecurityWebFilterChain
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers

@Configuration
@EnableWebFluxSecurity
class PublicKeyBasicSecurityConfig {
  @Bean
  fun publicKeyBasicAuthenticator(settings: PublicKeyBasicSettings): ReactiveAuthenticationManager = PublicKeyBasicAuthenticator(settings)

  @Bean
  fun publicKeySecurityWebFilterChain(
    http: ServerHttpSecurity,
    authenticator: ReactiveAuthenticationManager,
  ): SecurityWebFilterChain =
    http
      .securityMatcher(ServerWebExchangeMatchers.pathMatchers(HttpMethod.GET, "/gateway/session/public-key"))
      .authenticationManager(authenticator)
      .anonymous { it.disable() }
      .csrf { it.disable() }
      .httpBasic(Customizer.withDefaults())
      .authorizeExchange { exchanges -> exchanges.anyExchange().authenticated() }
      .build()
}
