package nl.itzitzo.auth.gateway.user.api.model

import com.example.jooq.generated.tables.Users
import org.jooq.Condition
import java.time.LocalDateTime

/** * This sealed class represents different types of user queries that can be used to filter users in the database.
 * Each subclass implements the `toCondition` method to convert the query into a JOOQ Condition that can be used in database queries.
 */

sealed interface UserQuery {
  fun toCondition(): Condition
}

data class VerifiedUserQuery(
  val isVerified: Boolean,
) : UserQuery {
  override fun toCondition(): Condition = Users.USERS.VERIFIED.eq(isVerified)
}

data class EmailUserQuery(
  val email: String,
) : UserQuery {
  override fun toCondition(): Condition = Users.USERS.EMAIL.eq(email)
}

data class UserIdQuery(
  val userId: Int,
) : UserQuery {
  override fun toCondition(): Condition = Users.USERS.ID.eq(userId)
}

data class CreatedAfterQuery(
  val date: LocalDateTime,
) : UserQuery {
  override fun toCondition(): Condition = Users.USERS.CREATED_AT.greaterThan(date)
}

data class EmailLikeQuery(
  val emailPattern: String,
) : UserQuery {
  override fun toCondition(): Condition = Users.USERS.EMAIL.like("%$emailPattern%")
}

// Composite query for combining multiple conditions
data class CompositeQuery(
  val queries: List<UserQuery>,
  val operator: QueryOperator = QueryOperator.AND,
) : UserQuery {
  override fun toCondition(): Condition {
    val conditions = queries.map { it.toCondition() }
    return when (operator) {
      QueryOperator.AND -> conditions.reduce { acc, condition -> acc.and(condition) }
      QueryOperator.OR -> conditions.reduce { acc, condition -> acc.or(condition) }
    }
  }
}

enum class QueryOperator {
  AND,
  OR,
}
