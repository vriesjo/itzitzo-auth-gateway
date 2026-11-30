package nl.itzitzo.auth.gateway.infra.outbound.persistence

import io.zonky.test.db.AutoConfigureEmbeddedDatabase
import nl.itzitzo.auth.gateway.application.OpenTelemetryConfig
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.model.EmailLikeQuery
import nl.itzitzo.auth.gateway.domain.model.EmailUserQuery
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.infra.UserJooqRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.jooq.JooqTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.jdbc.Sql

private fun assertRepositoryBehavior(userRepository: UserRepository) {
  val suffix = System.nanoTime()
  val emailOne = "adapter-$suffix-one@example.com"
  val emailTwo = "adapter-$suffix-two@example.com"

  val firstId = userRepository.createUser(emailOne, "secret-one")
  val secondId = userRepository.createUser(emailTwo, "secret-two")
  assertTrue(firstId > 0)
  assertTrue(secondId > firstId)

  val createdUser = userRepository.findUser(EmailUserQuery(emailOne))
  assertNotNull(createdUser)
  assertEquals(firstId, createdUser!!.id)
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

@JooqTest(properties = ["user.repository.type=jooq", "otel.sdk.disabled=true"])
@Import(UserJooqRepository::class, OperationTelemetry::class, OpenTelemetryConfig::class)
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
