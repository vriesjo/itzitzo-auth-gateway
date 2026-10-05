package nl.itzitzo.auth.gateway.user.infra

import com.example.jooq.generated.tables.Users
import nl.itzitzo.auth.gateway.jwt.hashPassword
import nl.itzitzo.auth.gateway.user.api.model.CompositeQuery
import nl.itzitzo.auth.gateway.user.api.model.CreatedAfterQuery
import nl.itzitzo.auth.gateway.user.api.model.EmailLikeQuery
import nl.itzitzo.auth.gateway.user.api.model.EmailUserQuery
import nl.itzitzo.auth.gateway.user.api.model.PaginatedResult
import nl.itzitzo.auth.gateway.user.api.model.QueryOperator
import nl.itzitzo.auth.gateway.user.api.model.UserIdQuery
import nl.itzitzo.auth.gateway.user.api.model.UserQuery
import nl.itzitzo.auth.gateway.user.api.model.VerifiedUserQuery
import nl.itzitzo.auth.gateway.user.domain.model.User
import nl.itzitzo.auth.gateway.user.domain.port.UserRepository
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Repository
@ConditionalOnProperty(prefix = "user.repository", name = ["type"], havingValue = "jooq", matchIfMissing = true)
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

  override fun findUser(query: UserQuery): User? = findUsersByQuery(query, limit = 1).firstOrNull()

  override fun findUsersByQuery(
    query: UserQuery,
    limit: Int,
    offset: Int,
  ): List<User> =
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
      .limit(limit)
      .offset(offset)
      .fetch { record ->
        User(
          id = record[Users.USERS.ID] ?: 0,
          username = record[Users.USERS.USERNAME] ?: "",
          email = record[Users.USERS.EMAIL] ?: "",
          password = record[Users.USERS.PASSWORD] ?: "",
          verified = record[Users.USERS.VERIFIED],
          createdAt = record[Users.USERS.CREATED_AT],
        )
      }

  override fun findUsersPaginated(
    query: UserQuery,
    page: Int,
    pageSize: Int,
  ): PaginatedResult<User> {
    val offset = (page - 1) * pageSize
    val totalCount = count(query)
    val totalPages = if (totalCount == 0) 0 else (totalCount + pageSize - 1) / pageSize

    val items = findUsersByQuery(query, pageSize, offset)

    return PaginatedResult(
      items = items,
      totalCount = totalCount,
      page = page,
      pageSize = pageSize,
      totalPages = totalPages,
    )
  }

  override fun count(query: UserQuery): Int =
    dsl
      .selectCount()
      .from(Users.USERS)
      .where(query.toCondition())
      .fetchOneInto(Int::class.java) ?: 0
}

private fun UserQuery.toCondition(): Condition =
  when (this) {
    is VerifiedUserQuery -> {
      Users.USERS.VERIFIED.eq(isVerified)
    }

    is EmailUserQuery -> {
      Users.USERS.EMAIL.eq(email)
    }

    is UserIdQuery -> {
      Users.USERS.ID.eq(userId)
    }

    is CreatedAfterQuery -> {
      Users.USERS.CREATED_AT.greaterThan(date)
    }

    is EmailLikeQuery -> {
      Users.USERS.EMAIL.like("%$emailPattern%")
    }

    is CompositeQuery -> {
      val conditions = queries.map { it.toCondition() }
      if (conditions.isEmpty()) {
        DSL.noCondition()
      } else {
        when (operator) {
          QueryOperator.AND -> conditions.reduce { acc, condition -> acc.and(condition) }
          QueryOperator.OR -> conditions.reduce { acc, condition -> acc.or(condition) }
        }
      }
    }
  }
