package com.example.vaadin

import com.vaadin.hilla.Endpoint

@Endpoint
class GreetingEndpoint {
  fun hello(): String = "Hello from Hilla endpoint!"
}
