package nl.itzitzo.auth.gateway.infra.inbound.gateway

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import nl.itzitzo.auth.gateway.adapter.inbound.router.GatewayConfig
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.runner.ApplicationContextRunner

class GatewayConfigTest {
  private val contextRunner =
    ApplicationContextRunner().withUserConfiguration(EnableGatewayServices::class.java)

  @Test
  fun `binds the gateway service list`() {
    contextRunner
      .withPropertyValues(
        "gateway.services[0].id=itzitzo",
        "gateway.services[0].base-domains[0]=services.dev.itzitzo.nl",
        "gateway.services[0].base-domains[1]=services.dev.itzitzo.nl:8080",
        "gateway.services[0].target-uri=https://services.dev.itzitzo.nl",
        "gateway.services[1].id=jobs",
        "gateway.services[1].protocol=mcp",
        "gateway.services[1].base-domains[0]=jobs.example",
        "gateway.services[1].target-uri=https://jobs.internal",
      ).run { context ->
        val services = context.getBean(GatewayConfig.GatewayServices::class.java).services

        services.shouldHaveSize(2)
        services[0].id shouldBe "itzitzo"
        services[0].protocol shouldBe "http"
        services[0].baseDomains shouldBe listOf("services.dev.itzitzo.nl", "services.dev.itzitzo.nl:8080")
        services[0].targetUri shouldBe "https://services.dev.itzitzo.nl"
        services[1].id shouldBe "jobs"
        services[1].protocol shouldBe "mcp"
        services[1].baseDomains shouldBe listOf("jobs.example")
        services[1].targetUri shouldBe "https://jobs.internal"
      }
  }

  @EnableConfigurationProperties(GatewayConfig.GatewayServices::class)
  class EnableGatewayServices
}
