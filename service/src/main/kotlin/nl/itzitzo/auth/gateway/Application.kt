package nl.itzitzo.auth.gateway

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import org.slf4j.Logger
import org.slf4j.LoggerFactory.getLogger
import org.springframework.boot.Banner
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder
import org.springframework.web.reactive.config.EnableWebFlux
import java.sql.Connection
import java.util.concurrent.Executors
import javax.sql.DataSource

/**
 * The main application class for the Auth Gateway service.
 * It sets up the Spring Boot application:
 * - configures JSON serialization,
 * - defines a logger interface for consistent logging,
 * - and configures a HikariCP DataSource for database connections.
 * The application also supports dynamic profile activation based on command-line arguments, JVM properties, or environment
 */
@SpringBootApplication
@Configuration
@ConfigurationPropertiesScan
@EnableWebFlux
class Application {
  companion object {
    @JvmStatic
    fun main(args: Array<String>) {
      println("DEBUG: Args received in main: " + args.joinToString())

      val app = SpringApplication(Application::class.java)
      app.setBannerMode(Banner.Mode.OFF)
      val profile = loadVariables(args)

      if (profile != null) {
        app.setAdditionalProfiles(profile)
      }

      app.run(*args)
    }

    private fun loadVariables(args: Array<String>): String? {
      // 1. Check command-line argument
      val argProfile =
        args
          .find { it.startsWith("--spring.profiles.active=") }
          ?.substringAfter("=")
      // 2. Check JVM property
      val jvmProfile = System.getProperty("spring.profiles.active")
      // 3. Check environment variable
      val envProfile = System.getenv("SPRING_PROFILES_ACTIVE")

      val profile = argProfile ?: jvmProfile ?: envProfile
      return profile
    }
  }

  @Bean
  fun jsonCustomizer(): Jackson2ObjectMapperBuilderCustomizer? =
    Jackson2ObjectMapperBuilderCustomizer { builder: Jackson2ObjectMapperBuilder ->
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

  @Bean
  @Primary
  fun hikariDataSource(datasourceProperties: DatasourceProperties): DataSource {
    val config = HikariConfig()
    config.jdbcUrl = datasourceProperties.url
    config.username = datasourceProperties.username
    config.password = datasourceProperties.password
    config.driverClassName = datasourceProperties.driverClassName

    // HikariCP performance tuning
    config.maximumPoolSize = datasourceProperties.maximumPoolSize
    config.minimumIdle = datasourceProperties.minimumIdle
    config.connectionTimeout = datasourceProperties.connectionTimeout
    config.idleTimeout = datasourceProperties.idleTimeout
    config.maxLifetime = datasourceProperties.maxLifetime
    config.leakDetectionThreshold = datasourceProperties.leakDetectionThreshold

    // Connection validation
    config.isAutoCommit = false
    config.connectionTestQuery = "SELECT 1"
    config.transactionIsolation = Connection.TRANSACTION_READ_COMMITTED.toString()

    // Pool name for monitoring
    config.poolName = "HikariPool-AuthGateway"

    return HikariDataSource(config)
  }

  @Bean(name = ["vtDispatcher"], destroyMethod = "close")
  fun virtualThreadDispatcher(): CoroutineDispatcher = Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

  /**
   * READ_UNCOMMITTED,Can read data that hasn't been committed yet. Highest performance.
   * READ_COMMITTED,Only reads data that is already committed. Prevents dirty Reads, Default for Postgres/Oracle. Fast performance.
   * REPEATABLE_READ, If you read a row twice, the data won't change. Prevents non-repeatable Reads, Default for MySQL. Medium performance.
   * SERIALIZABLE,Transactions run as if they were one after another. All (including Phantoms),Lowest performance.
   */
  enum class TransactionIsolation {
    READ_UNCOMMITTED,
    READ_COMMITTED,
    REPEATABLE_READ,
    SERIALIZABLE,
  }

  @ConfigurationProperties(prefix = "spring.datasource")
  data class DatasourceProperties(
    val url: String,
    val username: String,
    val password: String,
    val driverClassName: String,
    val maximumPoolSize: Int = 20,
    val minimumIdle: Int = 5,
    val connectionTimeout: Long = 20000,
    val idleTimeout: Long = 300000,
    val timeout: Long = 30000,
    val maxLifetime: Long = 1200000,
    val leakDetectionThreshold: Long = 60000,
    val poolName: String = "HikariPool-AuthGateway",
  )

  interface Logging {
    fun <T : Logging> T.logger(): Logger = getLogger(javaClass)
  }
}
