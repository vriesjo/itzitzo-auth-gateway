package nl.itzitzo.auth.gateway.user

import io.zonky.test.db.AutoConfigureEmbeddedDatabase
import nl.itzitzo.auth.gateway.user.api.model.EmailLikeQuery
import nl.itzitzo.auth.gateway.user.api.model.EmailUserQuery
import nl.itzitzo.auth.gateway.user.domain.port.UserRepository
import nl.itzitzo.auth.gateway.user.infra.UserHibernateRepository
import nl.itzitzo.auth.gateway.user.infra.UserJooqRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.jooq.JooqTest
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.jdbc.Sql

private fun assertRepositoryBehavior(userRepository: UserRepository) {
  val suffix = System.nanoTime()
  val emailOne = "adapter-$suffix-one@example.com"
  val emailTwo = "adapter-$suffix-two@example.com"

  assertEquals(1, userRepository.createUser(emailOne, "secret-one"))
  assertEquals(1, userRepository.createUser(emailTwo, "secret-two"))

  val createdUser = userRepository.findUser(EmailUserQuery(emailOne))
  assertNotNull(createdUser)
  assertFalse(createdUser!!.verified ?: false)

  assertTrue(userRepository.verifyUser(emailOne))
  assertFalse(userRepository.verifyUser(emailOne))

  val verifiedUser = userRepository.findUser(EmailUserQuery(emailOne))
  assertTrue(verifiedUser!!.verified ?: false)

  val emailPattern = "adapter-$suffix-"
  assertEquals(2, userRepository.count(EmailLikeQuery(emailPattern)))
  assertEquals(2, userRepository.findUsersByQuery(EmailLikeQuery(emailPattern)).size)

  val paginated = userRepository.findUsersPaginated(EmailLikeQuery(emailPattern), page = 1, pageSize = 1)
  assertEquals(2, paginated.totalCount)
  assertEquals(2, paginated.totalPages)
  assertEquals(1, paginated.items.size)

  val userToDelete = userRepository.findUser(EmailUserQuery(emailTwo))
  assertNotNull(userToDelete)
  assertEquals(1, userRepository.deleteUser(userToDelete!!.id))
  assertEquals(1, userRepository.count(EmailLikeQuery(emailPattern)))
}

@JooqTest(properties = ["user.repository.type=jooq"])
@Import(UserJooqRepository::class)
@AutoConfigureEmbeddedDatabase
@Sql(scripts = ["classpath:db/migration/V1__create_users.sql"])
class UserRepositoryJooqIntegrationTest {
  @Autowired
  private lateinit var userRepository: UserJooqRepository

  @Test
  fun `jooq adapter behavior matches user repository contract`() {
    assertRepositoryBehavior(userRepository)
  }
}

@DataJpaTest(properties = ["user.repository.type=hibernate"])
@Import(UserHibernateRepository::class)
@AutoConfigureEmbeddedDatabase
@Sql(scripts = ["classpath:db/migration/V1__create_users.sql"])
class UserRepositoryHibernateIntegrationTest {
  @Autowired
  private lateinit var userRepository: UserHibernateRepository

  @Test
  fun `hibernate adapter behavior matches user repository contract`() {
    assertRepositoryBehavior(userRepository)
  }
}
