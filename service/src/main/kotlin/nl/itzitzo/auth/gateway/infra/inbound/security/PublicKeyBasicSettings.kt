package nl.itzitzo.auth.gateway.infra.inbound.security

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("public-key-basic")
class PublicKeyBasicSettings(
  val username: String,
  val password: String,
) {
  init {
    require(username.isNotBlank()) { "PUBLIC_KEY_BASIC_USER must be set" }
    require(password.isNotBlank()) { "PUBLIC_KEY_BASIC_PASSWORD must be set" }
  }

  override fun toString(): String = "PublicKeyBasicSettings"
}
