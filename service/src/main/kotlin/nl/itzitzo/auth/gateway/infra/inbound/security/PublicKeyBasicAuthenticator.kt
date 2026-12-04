package nl.itzitzo.auth.gateway.infra.inbound.security

import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.ReactiveAuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.authority.SimpleGrantedAuthority
import reactor.core.publisher.Mono
import java.security.MessageDigest

class PublicKeyBasicAuthenticator(
  private val settings: PublicKeyBasicSettings,
) : ReactiveAuthenticationManager {
  override fun authenticate(authentication: Authentication): Mono<Authentication> {
    val presentedName = authentication.name ?: ""
    val presentedSecret = authentication.credentials as? String ?: ""
    val nameMatches = constantTimeEquals(presentedName, settings.username)
    val secretMatches = constantTimeEquals(presentedSecret, settings.password)
    if (nameMatches and secretMatches) {
      return Mono.just(
        UsernamePasswordAuthenticationToken(
          settings.username,
          null,
          listOf(SimpleGrantedAuthority(AUTHORITY)),
        ),
      )
    }
    return Mono.error(BadCredentialsException("Bad credentials"))
  }

  private companion object {
    const val AUTHORITY = "ROLE_PUBLIC_KEY"
  }
}

internal fun constantTimeEquals(
  left: String,
  right: String,
): Boolean {
  val leftDigest = MessageDigest.getInstance("SHA-256").digest(left.toByteArray(Charsets.UTF_8))
  val rightDigest = MessageDigest.getInstance("SHA-256").digest(right.toByteArray(Charsets.UTF_8))
  return MessageDigest.isEqual(leftDigest, rightDigest)
}
