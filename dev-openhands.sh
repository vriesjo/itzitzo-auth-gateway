#!/usr/bin/env bash

# Force OpenHands to disable thinking/reasoning parameters completely
export LLM_REASONING_EFFORT="none"

# Increase context size so OpenHands can feed whole files to Devstral
export OLLAMA_CONTEXT_LENGTH=16384

# Use native Ollama provider (DO NOT use /v1)
export LLM_PROVIDER="ollama"
export LLM_MODEL="ollama/devstral:latest"
export LLM_BASE_URL="http://localhost:11434"
export LLM_API_KEY="ollama"

# Force LiteLLM inside OpenHands to strip unsupported parameters
export LITELLM_DROP_PARAMS="true"

openhands --override-with-envs
