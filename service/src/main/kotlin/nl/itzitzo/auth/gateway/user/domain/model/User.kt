package nl.itzitzo.auth.gateway.user.domain.model

import java.time.LocalDateTime

data class User(
  val id: Int,
  val username: String,
  val email: String,
  val password: String,
  val verified: Boolean?,
  val createdAt: LocalDateTime?,
)
