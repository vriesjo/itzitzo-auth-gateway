package nl.itzitzo.auth.gateway.user.domain.port

import com.example.jooq.generated.tables.records.UsersRecord
import nl.itzitzo.auth.gateway.user.api.model.PaginatedResult
import nl.itzitzo.auth.gateway.user.api.model.UserQuery
import org.jooq.Condition

/** * UserRepository is an interface that defines the contract for user-related database operations.
 * It includes methods for creating, deleting, verifying, and querying users based on various conditions and queries.
 */
interface UserRepository {
  fun deleteUser(userId: Int): Int

  fun verifyUser(email: String): Boolean

  fun createUser(
    email: String,
    password: String,
  ): Int

  fun findUser(condition: Condition): UsersRecord?

  fun findUsersByQuery(
    condition: Condition,
    limit: Int = 20,
    offset: Int = 0,
  ): List<UsersRecord>

  fun findUsersPaginated(
    condition: Condition,
    page: Int = 1,
    pageSize: Int = 20,
  ): PaginatedResult<UsersRecord>

  fun count(condition: Condition): Int

  fun findUsersByQuery(
    query: UserQuery,
    limit: Int = 20,
    offset: Int = 0,
  ): List<UsersRecord>

  fun findUsersPaginated(
    query: UserQuery,
    page: Int = 1,
    pageSize: Int = 20,
  ): PaginatedResult<UsersRecord>

  fun count(query: UserQuery): Int
}
