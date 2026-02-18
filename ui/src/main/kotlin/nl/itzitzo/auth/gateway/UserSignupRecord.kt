package nl.itzitzo.auth.gateway

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class UserSignupRecord(
  @field:NotBlank(message = "Email cannot be empty")
//  @field:Email(message = "Email should be valid")
  val email: String?,
  @field:NotBlank(message = "Password cannot be empty")
  @field:Size(min = 8, message = "Password must be at least 8 characters long")
  val password: String?,
)
