package nl.itzitzo.auth.gateway

import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

data class UserSignupRecord(
  @field:NotEmpty
  val email: String,
  @field:NotEmpty(message = "Password cannot be empty")
  @field:Size(min = 8, message = "Password must be at least 8 characters long")
  val password: String,
)
