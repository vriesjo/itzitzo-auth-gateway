
# About

Together with the API Gateway Microservice comes the User Interface (UI).
This UI is a simple frontend application build with Vaadin framework.

Vaadin these days supports two architectures for building web applications:
- **Vaadin flow** is used to support the boost productivity and test user routes 
and build forms to support the onboarding flow and not having to worry about JSON Serialization and REST endpoints.

- **Vaadin Hilla** is used to support the public sign-up, verification and login flows.

# Boot

The UI can be booted with the following command:

```bash
  ./gradlew :ui:bootrun
```
Access the application at: `http://localhost:7070`



