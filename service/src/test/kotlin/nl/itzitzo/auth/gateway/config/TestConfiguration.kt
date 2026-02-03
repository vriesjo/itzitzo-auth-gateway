package nl.itzitzo.auth.gateway.config

import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@TestConfiguration
@EnableAutoConfiguration
class TestConfiguration {
  @RestController
  class MockController {
    @GetMapping("/api/test/routed-path")
    fun routedPath(): String = "Response from Mock Backend"
  }
}
