package nl.itzitzo.auth.gateway.config

import com.vaadin.flow.spring.security.VaadinWebSecurity
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.web.util.matcher.AntPathRequestMatcher

@Configuration
@EnableWebSecurity
class SecurityConfig : VaadinWebSecurity() {
  override fun configure(http: HttpSecurity) {
    // 1. SPECIFIC RULES FIRST: Add your custom permits BEFORE the super call
    http.authorizeHttpRequests { auth ->
      auth
        .requestMatchers(
          AntPathRequestMatcher("/"),
          AntPathRequestMatcher("/UserSignup"),
          AntPathRequestMatcher("/UserLogin"),
          AntPathRequestMatcher("/UserVerify"),
          AntPathRequestMatcher("/connect/**"),
          AntPathRequestMatcher("/VAADIN/**"),
          AntPathRequestMatcher("/vaadinServlet/**"),
          AntPathRequestMatcher("/dev-login"),
        ).permitAll()
    }

    // 2. VAADIN DEFAULTS SECOND: This sets up Hilla/Flow internals and anyRequest().authenticated()
    super.configure(http)

    // 3. UI CONFIGURATION LAST
    setLoginView(http, "/UserLogin")
  }

//  override fun configure(http: HttpSecurity) {
//    // 1. Let Vaadin handle its own internal routes (this is the big one!)
//    super.configure(http)
//
//    // 2. If you still get 403, manually permit the Flow internal paths
//    http.authorizeHttpRequests { auth ->
//      auth
//        .requestMatchers(
//          AntPathRequestMatcher("/VAADIN/**"),
//          AntPathRequestMatcher("/vaadinServlet/**"),
//        ).permitAll()
//    }
//
//    setLoginView(http, "/login")
//  }
}
