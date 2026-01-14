package com.example.vaadin

import com.vaadin.flow.server.auth.AnonymousAllowed
import com.vaadin.hilla.BrowserCallable

@BrowserCallable
@AnonymousAllowed
class HelloService {
  fun sayHello(name: String?): String =
    if (name.isNullOrBlank()) {
      "Hello, mysterious stranger from Kotlin!"
    } else {
      "Hello, $name! Kotlin + Hilla is a perfect match."
    }
}
