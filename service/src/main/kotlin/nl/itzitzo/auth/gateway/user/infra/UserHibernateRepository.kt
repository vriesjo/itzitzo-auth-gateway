package nl.itzitzo.auth.gateway.user.infra

import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import jakarta.persistence.criteria.Predicate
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
import nl.itzitzo.auth.gateway.user.infra.hibernate.UserJpaEntity
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Repository
@ConditionalOnProperty(prefix = "user.repository", name = ["type"], havingValue = "hibernate")
class UserHibernateRepository : UserRepository {
  @PersistenceContext
  private lateinit var entityManager: EntityManager

  override fun deleteUser(userId: Int): Int {
    val query = entityManager.createQuery("DELETE FROM UserJpaEntity u WHERE u.id = :userId")
    query.setParameter("userId", userId)
    return query.executeUpdate()
  }

  @Transactional
  override fun verifyUser(email: String): Boolean {
    val query = entityManager.createQuery("UPDATE UserJpaEntity u SET u.verified = true WHERE u.email = :email AND u.verified = false")
    query.setParameter("email", email)
    val updatedRows = query.executeUpdate()
    entityManager.clear()
    return updatedRows > 0
  }

  @Transactional
  override fun createUser(
    email: String,
    password: String,
  ): Int {
    val entity =
      UserJpaEntity(
        username = email,
        email = email,
        password = hashPassword(password),
        verified = false,
        createdAt = LocalDateTime.now(),
      )
    entityManager.persist(entity)
    entityManager.flush()
    return 1
  }

  override fun findUser(query: UserQuery): User? = findUsersByQuery(query, limit = 1).firstOrNull()

  override fun findUsersByQuery(
    query: UserQuery,
    limit: Int,
    offset: Int,
  ): List<User> {
    val cb = entityManager.criteriaBuilder
    val cq = cb.createQuery(UserJpaEntity::class.java)
    val root = cq.from(UserJpaEntity::class.java)
    cq.select(root).where(query.toPredicate(cb, root))

    return entityManager
      .createQuery(cq)
      .setFirstResult(offset)
      .setMaxResults(limit)
      .resultList
      .map { it.toDomain() }
  }

  override fun findUsersPaginated(
    query: UserQuery,
    page: Int,
    pageSize: Int,
  ): PaginatedResult<User> {
    val offset = (page - 1) * pageSize
    val totalCount = count(query)
    val totalPages = if (totalCount == 0) 0 else (totalCount + pageSize - 1) / pageSize

    return PaginatedResult(
      items = findUsersByQuery(query, pageSize, offset),
      totalCount = totalCount,
      page = page,
      pageSize = pageSize,
      totalPages = totalPages,
    )
  }

  override fun count(query: UserQuery): Int {
    val cb = entityManager.criteriaBuilder
    val cq = cb.createQuery(Long::class.java)
    val root = cq.from(UserJpaEntity::class.java)
    cq.select(cb.count(root)).where(query.toPredicate(cb, root))
    return (entityManager.createQuery(cq).singleResult ?: 0L).toInt()
  }
}

private fun UserJpaEntity.toDomain(): User =
  User(
    id = id ?: 0,
    username = username,
    email = email,
    password = password,
    verified = verified,
    createdAt = createdAt,
  )

private fun UserQuery.toPredicate(
  cb: jakarta.persistence.criteria.CriteriaBuilder,
  root: jakarta.persistence.criteria.Root<UserJpaEntity>,
): Predicate =
  when (this) {
    is VerifiedUserQuery -> {
      cb.equal(root.get<Boolean>("verified"), isVerified)
    }

    is EmailUserQuery -> {
      cb.equal(root.get<String>("email"), email)
    }

    is UserIdQuery -> {
      cb.equal(root.get<Int>("id"), userId)
    }

    is CreatedAfterQuery -> {
      cb.greaterThan(root.get("createdAt"), date)
    }

    is EmailLikeQuery -> {
      cb.like(root.get("email"), "%$emailPattern%")
    }

    is CompositeQuery -> {
      val predicates = queries.map { it.toPredicate(cb, root) }.toTypedArray()
      when (operator) {
        QueryOperator.AND -> cb.and(*predicates)
        QueryOperator.OR -> cb.or(*predicates)
      }
    }
  }
