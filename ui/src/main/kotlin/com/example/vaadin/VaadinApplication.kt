package com.example.vaadin

import com.vaadin.flow.component.page.AppShellConfigurator
import com.vaadin.flow.component.page.Push
import com.vaadin.flow.server.auth.DefaultMenuAccessControl
import com.vaadin.flow.server.auth.MenuAccessControl
import com.vaadin.flow.shared.communication.PushMode
import com.vaadin.flow.shared.ui.Transport
import com.vaadin.flow.theme.Theme
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean

/**
 * The entry point of the Spring Boot application.
 *
 * Use the @PWA annotation make the application installable on phones/tablets.
 */
@Push(PushMode.AUTOMATIC, transport = Transport.LONG_POLLING)
@SpringBootApplication
@Theme(value = "my-theme") // Points to frontend/themes/my-theme
class Application : AppShellConfigurator

fun main(args: Array<String>) {
  runApplication<Application>(*args)
}

@Bean
fun customMenuAccessControl(): MenuAccessControl {
  val menuAccessControl = DefaultMenuAccessControl()
  menuAccessControl.setPopulateClientSideMenu(
    MenuAccessControl.PopulateClientMenu.NEVER,
  )
  return menuAccessControl
}
