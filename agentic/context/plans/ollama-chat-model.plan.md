<!-- 4c821972-6603-4881-b375-03d997f1e9b2 -->
---
todos:
  - id: "feature-docs"
    content: "After plan approval, update Scenario 13, architecture, and the specification to name Ollama and keep host-matched MCP model-free."
    status: pending
  - id: "swap-starter"
    content: "Replace the OpenAI Spring AI starter with the Ollama starter in build.gradle."
    status: pending
  - id: "yaml-config"
    content: "Point spring.ai.model.chat at Ollama, remove the OpenAI block and the committed key, and leave the MCP client URL unchanged."
    status: pending
  - id: "verify-tests"
    content: "Run the mocked chat controller test and confirm MCP filter tests still do not call a model."
    status: pending
isProject: false
---
# Use a local Ollama model for MCP chat

`POST /gateway/mcp/chat` is the only path that calls a language model. Host-matched MCP forwarding calls `McpSyncClient.callTool` and never reads `spring.ai.openai.api-key`. This change swaps the chat model to Ollama and leaves that forward path alone.

```mermaid
flowchart LR
  chatReq["POST /gateway/mcp/chat"] --> chatClient[ChatClient]
  chatClient --> ollama["Ollama localhost:11434"]
  ollama --> tools[ToolCallbackProvider]
  tools --> mcpClient[McpSyncClient]
  hostReq[Host matched request] --> mcpFilter[GatewayMcpToolFilter]
  mcpFilter --> mcpClient
  mcpClient --> stockio["127.0.0.1:9090/mcp"]
```

## Current behavior

[service/src/main/resources/application.yaml](../../../service/src/main/resources/application.yaml) sets `spring.ai.model.chat` to `openai` and defaults `spring.ai.openai.api-key` to a committed key. [build.gradle](../../../build.gradle) depends on `spring-ai-starter-model-openai` and `spring-ai-starter-mcp-client` at Spring AI 1.1.2.

[McpChatConfig](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/infra/inbound/rest/McpAdminController.kt) builds a `ChatClient` from `ChatClient.Builder` and the MCP `ToolCallbackProvider`. The controller sends the prompt to that client. The model chooses the tool. The gateway does not.

The MCP client is a separate setting: SYNC streamable HTTP to `http://127.0.0.1:9090/mcp`. [Scenario 12](../scenarios.md#scenario-12-call-a-stockio-mcp-tool) uses that client directly. [Scenario 13](../scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool) documents the chat call as OpenAI and says the key is not stored in the repository.

## Target behavior

- `POST /gateway/mcp/chat` still returns the model text when the caller is allowed, and HTTP 401 otherwise. The model still chooses the tool. The model is the local Ollama server at `http://localhost:11434`, model name from `OLLAMA_CHAT_MODEL`, default `llama3.1`.
- The OpenAI starter and the `spring.ai.openai` block are removed. No API key is required or stored in the repository.
- `spring.ai.mcp.client` stays enabled and still points at `http://127.0.0.1:9090/mcp`. Host-matched tool calls do not contact Ollama.
- `McpChatConfig` stays a `ChatClient` plus the same `ToolCallbackProvider`. The Ollama starter supplies `ChatClient.Builder`.

## Bounded context

The service chat-model dependency and the `spring.ai` chat settings in [application.yaml](../../../service/src/main/resources/application.yaml). [McpChatController](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/infra/inbound/rest/McpAdminController.kt), the MCP client URL, and `GatewayMcpToolFilter` stay in place. Docs to update after approval: [Scenario 13](../scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool), the chat row in [../architecture.md](../architecture.md), and the MCP chat feature entry in [../specifications.md](../specifications.md).

## Steps

1. After this plan is approved, update Scenario 13, the architecture chat notes, and the specification so they name Ollama and state that host-matched MCP calls do not use a model. Stop for feature approval before application code, unless implementation of this plan is already approved.
2. In [build.gradle](../../../build.gradle), replace `spring-ai-starter-model-openai` with `spring-ai-starter-model-ollama`. Keep `spring-ai-starter-mcp-client` and BOM 1.1.2.
3. In [application.yaml](../../../service/src/main/resources/application.yaml), set `spring.ai.model.chat` to `ollama`, set `spring.ai.ollama.base-url` to `${OLLAMA_BASE_URL:http://localhost:11434}`, and set `spring.ai.ollama.chat.options.model` to `${OLLAMA_CHAT_MODEL:llama3.1}`. Delete the `spring.ai.openai` block, including the committed key default.
4. Leave `McpChatConfig` and the MCP client connection unchanged. Confirm the existing chat and MCP filter tests still mock the client and do not call OpenAI or Ollama.
5. Rotate the OpenAI key that was committed. Removing it from the file does not remove it from git history.

## Verification

- `./gradlew :service:ktlintCheck :service:test --tests nl.itzitzo.auth.gateway.infra.inbound.rest.McpChatControllerTest` passes without a running model.
- With `ollama serve`, `ollama pull llama3.1`, and Stockio on port 9090, `POST /gateway/mcp/chat` returns model text and the model can call a Stockio tool through the existing MCP client.
- A host-matched MCP call still reaches `127.0.0.1:9090` when Ollama is stopped.

## Risks

- A model without tool support answers in text and never calls Stockio. `llama3.1` and `qwen2.5` support tools. Another pulled model needs the same capability, set through `OLLAMA_CHAT_MODEL`.
- Chat fails while Ollama is down. Host-matched MCP forwarding still runs.
- Leaving the OpenAI starter on the classpath makes startup ask for an API key again. The starter is removed, not left beside Ollama.
- The committed key remains in git history after the yaml change. Rotate it.
