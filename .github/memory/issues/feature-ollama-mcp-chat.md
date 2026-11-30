# Feature: Use a local Ollama model for MCP chat

## Status

Done

## Priority

P2

## Context

`POST /gateway/mcp/chat` asked OpenAI to choose an MCP tool. The key was stored as a default in `application.yaml`. Host-matched MCP calls already use `McpSyncClient` and do not need a model. The approved plan is [ollama-chat-model.plan.md](../../../.cursor/plans/ollama-chat-model.plan.md).

## Bounded context

The service chat-model dependency and the `spring.ai` chat settings. `McpChatConfig`, the MCP client URL, and `GatewayMcpToolFilter` stay in place.

## Application contract

`POST /gateway/mcp/chat` still accepts `{ "prompt": "..." }` and returns the model text when the caller is allowed, or HTTP 401 otherwise. The model is Ollama at `OLLAMA_BASE_URL` (default `http://localhost:11434`), model `OLLAMA_CHAT_MODEL` (default `llama3.1`).

`spring.ai.mcp.client` stays the SYNC streamable-HTTP client at `http://127.0.0.1:9090/mcp`.

## Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Ollama answers chat | `POST /gateway/mcp/chat` uses the local Ollama model. The model chooses the MCP tool. See [Scenario 13](../../../docs/scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool). |
| FR-02 | No OpenAI key | The OpenAI starter and `spring.ai.openai` are removed. No API key is stored in the repository. |
| FR-03 | Direct MCP forwarding stays model-free | A host-matched tool call uses `McpSyncClient` and does not contact Ollama. See [Scenario 12](../../../docs/scenarios.md#scenario-12-call-a-stockio-mcp-tool). |

## Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Tests stay offline | The chat controller test and the MCP filter tests mock their clients. They do not call Ollama or a live MCP server. |

## Plan

1. Replace `spring-ai-starter-model-openai` with `spring-ai-starter-model-ollama`.
2. Point `spring.ai.model.chat` at Ollama and delete the OpenAI key default.
3. Leave `McpChatConfig` and the MCP client URL unchanged.

## Scenarios

### Scenario 13: Ask the model to use an MCP tool

**Given** the gateway has created a `ChatClient` with the MCP `ToolCallbackProvider`

**And** the chat model is local Ollama

**When** a client sends `POST /gateway/mcp/chat` with a prompt and is allowed to call it

**Then** the gateway returns the model text

**And** the model, not the gateway, chooses which MCP tool to call

**And** a host-matched MCP call does not contact Ollama

## Acceptance criteria

- `POST /gateway/mcp/chat` uses `OLLAMA_BASE_URL` and `OLLAMA_CHAT_MODEL`.
- `application.yaml` has no `spring.ai.openai` block and no API key.
- The MCP client URL remains `http://127.0.0.1:9090/mcp`.
- `McpChatControllerTest` passes without a running Ollama server.
