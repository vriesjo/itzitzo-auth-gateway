package com.example.vaadin

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.orderedlayout.VerticalLayout
import com.vaadin.flow.component.textfield.TextField
import com.vaadin.flow.router.Menu
import com.vaadin.flow.router.Route
import com.vaadin.flow.server.auth.AnonymousAllowed

@Menu
@Route("sign-up")
@AnonymousAllowed
class SignupFlow : VerticalLayout() {
  init {
    add(H1("Sign-up to the API Gateway"))
    add("It only takes two minutes to set up your account.")
    val email = TextField("Email")
    val password = TextField("Password")
    val signup = Button("Sign-up")
    signup.addClickListener {
      SignupEndpoint.signup(email.value, password.value)
    }
    val formLayout =
      VerticalLayout(
        email,
        password,
        signup,
      )
    add(formLayout)
  }
}
