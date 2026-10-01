package nl.itzitzo.auth.gateway.user.api.model

import java.time.LocalDateTime

sealed interface UserQuery

data class VerifiedUserQuery(
  val isVerified: Boolean,
) : UserQuery

data class EmailUserQuery(
  val email: String,
) : UserQuery

data class UserIdQuery(
  val userId: Int,
) : UserQuery

data class CreatedAfterQuery(
  val date: LocalDateTime,
) : UserQuery

data class EmailLikeQuery(
  val emailPattern: String,
) : UserQuery

data class CompositeQuery(
  val queries: List<UserQuery>,
  val operator: QueryOperator = QueryOperator.AND,
) : UserQuery

enum class QueryOperator {
  AND,
  OR,
}
