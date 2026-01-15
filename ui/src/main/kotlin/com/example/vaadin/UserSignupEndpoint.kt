package com.example.vaadin

import com.vaadin.flow.component.notification.Notification
import com.vaadin.flow.component.notification.Notification.Position
import com.vaadin.flow.server.auth.AnonymousAllowed
import com.vaadin.hilla.BrowserCallable
import com.vaadin.hilla.Endpoint

@BrowserCallable
@AnonymousAllowed
class UserSignupEndpoint {
  fun signup(
    email: String?,
    password: String?,
  ) {
    if (email.isNullOrBlank() || password.isNullOrBlank()) {
      Notification.show("Please provide email and password", 3000, Position.MIDDLE)
      return
    }

    try {
      // TODO: Replace this simulated call with real backend interaction (e.g., WebClient or RestTemplate)
      val cleanedEmail = email.trim()
      // simulate success
      Notification.show("Signed up successfully: $cleanedEmail", 3000, Position.MIDDLE)
    } catch (e: Exception) {
      Notification.show("Signup failed: ${e.message}", 5000, Position.MIDDLE)
    }
  }
}
