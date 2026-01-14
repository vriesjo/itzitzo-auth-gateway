package com.example.vaadin.config

import com.vaadin.flow.spring.security.VaadinWebSecurity
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.web.util.matcher.AntPathRequestMatcher

//@Configuration
//@EnableWebSecurity
class SecurityConfig : VaadinWebSecurity() {
  override fun configure(http: HttpSecurity) {
    // This MUST be the first line in the method
    super.configure(http)

    http.authorizeHttpRequests { auth ->
      // Manually ensure these are open for the Proximity Probe
      auth.requestMatchers(AntPathRequestMatcher("/dev-login")).permitAll()
      auth.requestMatchers(AntPathRequestMatcher("/vaadin-dev/**")).permitAll()
    }

    setLoginView(http, "/login")
  }
}
