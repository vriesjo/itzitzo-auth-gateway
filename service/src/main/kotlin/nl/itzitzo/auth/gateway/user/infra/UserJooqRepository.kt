package nl.itzitzo.auth.gateway.user.infra

import com.example.jooq.generated.tables.Users
import com.example.jooq.generated.tables.records.UsersRecord
import nl.itzitzo.auth.gateway.user.api.model.PaginatedResult
import nl.itzitzo.auth.gateway.user.api.model.UserQuery
import nl.itzitzo.auth.gateway.user.domain.port.UserRepository
import nl.itzitzo.auth.gateway.jwt.hashPassword
import org.jooq.Condition
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

/** * UserJooqRepository is a concrete implementation of the UserRepository interface
 * that uses JOOQ for database interactions.
 *
 * It provides methods to perform CRUD operations on the users table,
 * as well as query-based retrieval and pagination.
 */
@Repository
class UserJooqRepository(
  private val dsl: DSLContext,
) : UserRepository {
  override fun deleteUser(userId: Int): Int =
    dsl
      .deleteFrom(Users.USERS)
      .where(Users.USERS.ID.eq(userId))
      .execute()

  @Transactional
  override fun verifyUser(email: String): Boolean {
    val condition =
      Users.USERS.EMAIL
        .eq(email)
        .and(Users.USERS.VERIFIED.eq(false))

    return dsl
      .update(Users.USERS)
      .set(Users.USERS.VERIFIED, true)
      .where(condition)
      .execute() > 0
  }

  @Transactional
  override fun createUser(
    email: String,
    password: String,
  ): Int =
    dsl
      .insertInto(Users.USERS)
      .set(Users.USERS.USERNAME, email)
      .set(Users.USERS.EMAIL, email)
      .set(Users.USERS.PASSWORD, hashPassword(password))
      .set(Users.USERS.VERIFIED, false)
      .set(Users.USERS.CREATED_AT, LocalDateTime.now())
      .execute()

  override fun findUser(condition: Condition): UsersRecord? =
    dsl
      .select(
        Users.USERS.ID,
        Users.USERS.USERNAME,
        Users.USERS.EMAIL,
        Users.USERS.PASSWORD,
        Users.USERS.VERIFIED,
        Users.USERS.CREATED_AT,
      ).from(Users.USERS)
      .where(condition)
      .fetchOneInto(UsersRecord::class.java)

  override fun findUsersByQuery(
    condition: Condition,
    limit: Int,
    offset: Int,
  ): List<UsersRecord> =
    dsl
      .select(
        Users.USERS.ID,
        Users.USERS.USERNAME,
        Users.USERS.EMAIL,
        Users.USERS.PASSWORD,
        Users.USERS.VERIFIED,
        Users.USERS.CREATED_AT,
      ).from(Users.USERS)
      .where(condition)
      .limit(limit)
      .offset(offset)
      .fetchInto(UsersRecord::class.java)

  override fun findUsersPaginated(
    condition: Condition,
    page: Int,
    pageSize: Int,
  ): PaginatedResult<UsersRecord> {
    val offset = (page - 1) * pageSize
    val totalCount = count(condition)
    val totalPages = if (totalCount == 0) 0 else (totalCount + pageSize - 1) / pageSize

    val items = findUsersByQuery(condition, pageSize, offset)

    return PaginatedResult(
      items = items,
      totalCount = totalCount,
      page = page,
      pageSize = pageSize,
      totalPages = totalPages,
    )
  }

  override fun count(condition: Condition): Int =
    dsl
      .selectCount()
      .from(Users.USERS)
      .where(condition)
      .fetchOneInto(Int::class.java) ?: 0

  // Query-based methods using UserQuery objects
  override fun findUsersByQuery(
    query: UserQuery,
    limit: Int,
    offset: Int,
  ): List<UsersRecord> = findUsersByQuery(query.toCondition(), limit, offset)

  override fun findUsersPaginated(
    query: UserQuery,
    page: Int,
    pageSize: Int,
  ): PaginatedResult<UsersRecord> = findUsersPaginated(query.toCondition(), page, pageSize)

  override fun count(query: UserQuery): Int = count(query.toCondition())
}
