package nl.itzitzo.auth.gateway.domain.port

import nl.itzitzo.auth.gateway.domain.model.PaginatedResult
import nl.itzitzo.auth.gateway.domain.model.User
import nl.itzitzo.auth.gateway.domain.model.UserQuery

interface UserRepository {
  fun deleteUser(userId: Int): Int

  fun verifyUser(email: String): Boolean

  fun createUser(
    email: String,
    password: String,
  ): Int

  fun findUser(query: UserQuery): User?

  fun findUsersByQuery(
    query: UserQuery,
    limit: Int = 20,
    offset: Int = 0,
  ): List<User>

  fun findUsersPaginated(
    query: UserQuery,
    page: Int = 1,
    pageSize: Int = 20,
  ): PaginatedResult<User>

  fun count(query: UserQuery): Int
}
