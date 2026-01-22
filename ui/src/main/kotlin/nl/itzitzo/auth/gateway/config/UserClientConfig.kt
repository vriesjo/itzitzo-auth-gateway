package nl.itzitzo.auth.gateway.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@EnableConfigurationProperties(UserClientProperties::class)
class UserClientConfig

@ConfigurationProperties(prefix = "user.service")
data class UserClientProperties(
  val baseUrl: String = "http://localhost:8080",
)
