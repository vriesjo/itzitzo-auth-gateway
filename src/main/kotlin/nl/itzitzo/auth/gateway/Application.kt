package nl.itzitzo.auth.gateway

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Contact
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.servers.Server
import org.springframework.boot.Banner
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder
import org.springframework.web.reactive.config.EnableWebFlux

@SpringBootApplication
@Configuration
@ConfigurationPropertiesScan
@EnableWebFlux
class Application {
  companion object {
    @JvmStatic
    fun main(args: Array<String>) {
      runApplication<Application>(*args) {
        setBannerMode(Banner.Mode.OFF)
      }
    }
  }

  @Bean
  fun jsonCustomizer(): Jackson2ObjectMapperBuilderCustomizer? {
    return Jackson2ObjectMapperBuilderCustomizer { builder: Jackson2ObjectMapperBuilder ->
      builder
        .featuresToDisable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .featuresToDisable(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES)
        .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        .featuresToDisable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        .modulesToInstall(
          JavaTimeModule(),
          ParameterNamesModule(),
          Jdk8Module(),
          KotlinModule.Builder().build(),
        )
    }
  }

  @Bean
  fun openAPI(): OpenAPI {
    return OpenAPI()
      .addServersItem(Server().url("/"))
      .info(
        Info().title("ITZITZO-AUTH-GATEWAY API")
          .description("Exposes user login functionality")
          .version("v1")
          .contact(Contact().name("itzitzo team")),
      )
  }
}
