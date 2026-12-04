<!-- 04ab3195-12f2-476f-979b-39b368e9b88b -->
---
todos:
  - id: "deps-acc-config"
    content: "Add Spring AI 1.1.2 BOM and the SYNC MCP and OpenAI starters. Configure the stockio streamable-http client and protocol: mcp only in application-acc.yaml."
    status: pending
  - id: "mcp-route-filter"
    content: "Add protocol to GatewayServiceConfig. MCP routes use McpToolGatewayFilter and no://op; HTTP routes keep GatewayForwardFilter."
    status: pending
  - id: "chat-endpoint"
    content: "Add the ChatClient bean with the MCP ToolCallbackProvider and POST /gateway/mcp/chat, requiring a session access token."
    status: pending
  - id: "tests-docs"
    content: "Cover route selection, callTool mapping, and the chat endpoint with MockK and Kotest. Update scenario 10, architecture, and the specification."
    status: pending
isProject: false
---
# Forward acc routes to the Stockio MCP server

The acc host route stays in [GatewayRoutes.kt](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/adapter/inbound/router/GatewayRoutes.kt), but `protocol: mcp` no longer proxies HTTP. [application-acc.yaml](../../../service/src/main/resources/application-acc.yaml) today still points `itzitzo` at `https://services.dev.itzitzo.nl`. Dev (`localhost:9091/feeds`) and prd (`10.1.102.157:8081/feeds`) stay HTTP proxies.

ChatClient cannot be told to call `allocation_and_stock_projection`. The host route uses `McpSyncClient.callTool`. ChatClient is only for a prompt endpoint, with the MCP `ToolCallbackProvider` registered so the model may select a tool.

```mermaid
flowchart LR
  hostReq["Host services.acc.itzitzo.nl"] --> mcpFilter[McpToolGatewayFilter]
  mcpFilter --> callTool["McpSyncClient.callTool"]
  callTool --> stockio["127.0.0.1:9090/mcp"]
  chatReq["POST /gateway/mcp/chat"] --> chat[ChatClient]
  chat --> stockio
```

## Dependencies and acc configuration

Import `org.springframework.ai:spring-ai-bom:1.1.2` in the service dependency management in [build.gradle](../../../build.gradle). Add:

- `org.springframework.ai:spring-ai-starter-mcp-client`
- `org.springframework.ai:spring-ai-starter-model-openai`

Use the standard SYNC starter the request names, not `spring-ai-starter-mcp-client-webflux`. The gateway is WebFlux, so the blocking `callTool` and `ChatClient.call()` run on `Schedulers.boundedElastic()`.

Put the MCP and OpenAI settings only in [application-acc.yaml](../../../service/src/main/resources/application-acc.yaml), so test and dev do not open a client at startup:

```yaml
spring:
  ai:
    openai:
      api-key: ${SPRING_AI_OPENAI_API_KEY:}
    mcp:
      client:
        type: SYNC
        request-timeout: 2m
        streamable-http:
          connections:
            stockio:
              url: http://127.0.0.1:9090
              endpoint: /mcp
gateway:
  services:
    - id: itzitzo
      protocol: mcp
      baseDomains:
        - services.acc.itzitzo.nl
        - services.acc.itzitzo.nl:8080
      targetUri: http://127.0.0.1:9090
```

`request-timeout: 2m` is the client timeout for a slow allocation call. Acc startup initializes the SYNC client, so the process fails if `127.0.0.1:9090` is down. No API key is committed. The chat bean is created only when `ChatClient.Builder` and `ToolCallbackProvider` exist.

## Host route calls one tool

Add `protocol` to `GatewayConfig.GatewayServiceConfig`, default `http`.

- `http`: current `GatewayForwardFilter` and `uri(targetUri)`.
- `mcp`: new `McpToolGatewayFilter`, and route URI `no://op`. The filter does not call `chain.filter`, so Spring Cloud Gateway does not proxy `targetUri`. `targetUri` remains the documented server origin.

`McpToolGatewayFilter` takes the single `McpSyncClient` from `List<McpSyncClient>`. Acc route construction fails clearly when that list is not exactly one client.

Request contract on the matched host:

- `POST /{toolName}` where `{toolName}` is one path segment, for example `/allocation_and_stock_projection`.
- Body is a JSON object and becomes the tool arguments. An empty body is an empty object. A non-object body is HTTP 400.
- Anything other than POST, or a path that is not one segment, is HTTP 405 or 404.
- The shared MCP session does not receive the gateway access token. Session presence is not required, matching today's proxy.

Response from `CallToolResult`:

- `isError` true: HTTP 502 and the text content.
- No content: HTTP 204. This is `allocation_and_stock_projection`.
- Text content: HTTP 200 and that text. `generate_excel_report` returns the Stockio filesystem path as text, not a file.

## Chat endpoint

`POST /gateway/mcp/chat` with `{ "prompt": "..." }` in a new controller under `adapter/inbound/api`. It returns the model's text. The bean matches the requested shape, using `toolCallbacks` if this Spring AI version's `defaultToolCallbacks` does not accept a `ToolCallbackProvider` directly:

```kotlin
@Bean
fun chatClient(builder: ChatClient.Builder, tools: ToolCallbackProvider): ChatClient =
  builder.defaultToolCallbacks(tools).build()
```

The endpoint reads `SessionParameters` and returns HTTP 401 when the access token is missing, because the call spends model tokens. The model still chooses the tool. A prompt does not guarantee `allocation_and_stock_projection`.

## Tests and docs

MockK and Kotest, no live MCP or OpenAI:

- Route builder: `protocol: mcp` installs `McpToolGatewayFilter` and `no://op`; `http` stays the proxy.
- Filter: tool name from the path, object body forwarded to `callTool`, 204, 200 text, 502, 400, and the gateway chain is not invoked.
- Chat controller: 401 without an access token, and the prompt is passed through when a token exists.

Update [../scenarios.md](../scenarios.md) Scenario 10 so HTTP proxy and the acc MCP tool call are separate flows, plus a chat scenario. Update the downstream section of [../architecture.md](../architecture.md) and add a feature entry to [../specifications.md](../specifications.md). Leave dev and prd proxy behavior unchanged.