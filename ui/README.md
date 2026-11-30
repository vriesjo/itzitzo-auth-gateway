
# About

Together with the API Gateway Microservice comes the User Interface (UI).
This UI is a simple frontend application build with Vaadin framework.

**Vaadin Hilla** provides the public sign-up, verification, login, and logout screens. Those screens call the gateway through `UserEndpoint`.

# Boot

The UI can be booted with the following command:

```bash
  ./gradlew :ui:bootrun
```
Access the application at: `http://localhost:7070`



