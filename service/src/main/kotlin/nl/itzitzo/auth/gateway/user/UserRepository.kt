package nl.itzitzo.auth.gateway.user

import com.example.jooq.generated.tables.Users
import com.example.jooq.generated.tables.records.UsersRecord
import nl.itzitzo.auth.gateway.user.query.PaginatedResult
import nl.itzitzo.auth.gateway.user.query.UserQuery
import nl.itzitzo.auth.gateway.utils.hashPassword
import org.jooq.Condition
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Repository
class UserRepository(
  private val dsl: DSLContext,
) {
  fun deleteUser(userId: Int): Int =
    dsl
      .deleteFrom(Users.USERS)
      .where(Users.USERS.ID.eq(userId))
      .execute()

  @Transactional
  fun createUser(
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

  fun findUser(condition: Condition): UsersRecord? =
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

  fun findUsersByQuery(
    condition: Condition,
    limit: Int = 20,
    offset: Int = 0,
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

  fun findUsersPaginated(
    condition: Condition,
    page: Int = 1,
    pageSize: Int = 20,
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

  fun count(condition: Condition): Int =
    dsl
      .selectCount()
      .from(Users.USERS)
      .where(condition)
      .fetchOneInto(Int::class.java) ?: 0

  // Query-based methods using UserQuery objects
  fun findUsersByQuery(
    query: UserQuery,
    limit: Int = 20,
    offset: Int = 0,
  ): List<UsersRecord> = findUsersByQuery(query.toCondition(), limit, offset)

  fun findUsersPaginated(
    query: UserQuery,
    page: Int = 1,
    pageSize: Int = 20,
  ): PaginatedResult<UsersRecord> = findUsersPaginated(query.toCondition(), page, pageSize)

  fun count(query: UserQuery): Int = count(query.toCondition())

  fun findUser(query: UserQuery): UsersRecord? =
    dsl
      .select(
        Users.USERS.ID,
        Users.USERS.USERNAME,
        Users.USERS.EMAIL,
        Users.USERS.PASSWORD,
        Users.USERS.VERIFIED,
        Users.USERS.CREATED_AT,
      ).from(Users.USERS)
      .where(query.toCondition())
      .fetchOneInto(UsersRecord::class.java)
}
