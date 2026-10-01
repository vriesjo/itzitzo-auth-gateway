package nl.itzitzo.auth.gateway.user.infra

import org.springframework.beans.factory.InitializingBean
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class UserRepositoryTypeConfiguration {
  @Bean
  fun userRepositoryTypeValidator(
    @Value("\${user.repository.type:jooq}") repositoryType: String,
  ): InitializingBean =
    InitializingBean {
      require(repositoryType in setOf("jooq", "hibernate")) {
        "Unsupported user.repository.type '$repositoryType'. Supported values: jooq, hibernate"
      }
    }
}
