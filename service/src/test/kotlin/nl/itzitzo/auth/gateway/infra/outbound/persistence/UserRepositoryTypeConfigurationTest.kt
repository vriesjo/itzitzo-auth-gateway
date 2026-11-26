package nl.itzitzo.auth.gateway.infra.outbound.persistence

import io.mockk.mockk
import nl.itzitzo.auth.gateway.application.OpenTelemetryConfig
import nl.itzitzo.auth.gateway.application.OperationTelemetry
import nl.itzitzo.auth.gateway.domain.port.UserRepository
import nl.itzitzo.auth.gateway.infra.UserJooqRepository
import nl.itzitzo.auth.gateway.infra.UserRepositoryConfig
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
        UserRepositoryConfig::class.java,
        UserJooqRepository::class.java,
        OperationTelemetry::class.java,
        OpenTelemetryConfig::class.java,
        TestBeans::class.java,
      ).withPropertyValues("otel.sdk.disabled=true")

  @Test
  fun `defaults to jooq repository`() {
    contextRunner.run { context ->
      val repositories = context.getBeansOfType(UserRepository::class.java).values
      assertThat(repositories).hasSize(1)
      assertThat(repositories.first()).isInstanceOf(UserJooqRepository::class.java)
    }
  }

  @Test
  fun `accepts hibernate without registering the jooq repository`() {
    contextRunner.withPropertyValues("user.repository.type=hibernate").run { context ->
      assertThat(context.startupFailure).isNull()
      assertThat(context.getBeansOfType(UserRepository::class.java)).isEmpty()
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
  }
}
