package com.example.vaadin

import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.orderedlayout.VerticalLayout
import com.vaadin.flow.router.Route
import com.vaadin.flow.server.auth.AnonymousAllowed

@Route("flow-page") // Accessible at http://localhost:7070/flow-page
@AnonymousAllowed
class MainView : VerticalLayout() {
  init {
    add(H1("This is a Vaadin Flow View!"))
    add("Built entirely in Kotlin on the server side.")
  }
}
