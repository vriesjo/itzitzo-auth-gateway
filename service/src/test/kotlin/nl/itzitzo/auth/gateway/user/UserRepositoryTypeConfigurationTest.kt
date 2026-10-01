package nl.itzitzo.auth.gateway.user

import io.mockk.mockk
import jakarta.persistence.EntityManagerFactory
import nl.itzitzo.auth.gateway.user.domain.port.UserRepository
import nl.itzitzo.auth.gateway.user.infra.UserHibernateRepository
import nl.itzitzo.auth.gateway.user.infra.UserJooqRepository
import nl.itzitzo.auth.gateway.user.infra.UserRepositoryTypeConfiguration
import org.assertj.core.api.Assertions.assertThat
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

class UserRepositoryTypeConfigurationTest {
  private val contextRunner =
    ApplicationContextRunner()
      .withUserConfiguration(
        UserRepositoryTypeConfiguration::class.java,
        UserJooqRepository::class.java,
        UserHibernateRepository::class.java,
        TestBeans::class.java,
      )

  @Test
  fun `defaults to jooq repository`() {
    contextRunner.run { context ->
      val repositories = context.getBeansOfType(UserRepository::class.java).values
      assertThat(repositories).hasSize(1)
      assertThat(repositories.first()).isInstanceOf(UserJooqRepository::class.java)
    }
  }

  @Test
  fun `supports explicit hibernate repository selection`() {
    contextRunner.withPropertyValues("user.repository.type=hibernate").run { context ->
      val repositories = context.getBeansOfType(UserRepository::class.java).values
      assertThat(repositories).hasSize(1)
      assertThat(repositories.first()).isInstanceOf(UserHibernateRepository::class.java)
    }
  }

  @Test
  fun `invalid repository type fails clearly`() {
    contextRunner.withPropertyValues("user.repository.type=invalid").run { context ->
      assertThat(context.startupFailure).isNotNull
      assertThat(context.startupFailure).hasMessageContaining(
        "Unsupported user.repository.type 'invalid'. Supported values: jooq, hibernate",
      )
    }
  }

  @Configuration
  class TestBeans {
    @Bean
    fun dslContext(): DSLContext = mockk(relaxed = true)

    @Bean
    fun entityManagerFactory(): EntityManagerFactory = mockk(relaxed = true)
  }
}
