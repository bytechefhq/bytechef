---
title: Environment Variables
description: Reference of the environment variables that configure a self-hosted ByteChef server.
---

This page lists the environment variables a self-hosted ByteChef server reads, grouped by area. Each variable maps to a Spring property under the `bytechef.*` prefix unless the table says otherwise.

## Naming rule

Every name is the property path in upper case, with dots **and dashes** replaced by underscores. For example, `bytechef.ai.provider.open-ai.api-key` becomes `BYTECHEF_AI_PROVIDER_OPEN_AI_API_KEY`.

Keep the underscore that stands for a dash. `..._OPENAI_API_KEY` binds to nothing: as an environment variable it is silently ignored, and the same key in a YAML file fails startup, because `bytechef.*` binds with `ignoreUnknownFields = false`.

List properties take a comma-separated value (`BYTECHEF_FEATURE_FLAGS=ff-123,ff-456`) or one indexed variable per item (`BYTECHEF_FEATURE_FLAGS_0=ff-123`).

Defaults are the values in the server's base configuration. Where the `prod` profile used by the published container image overrides a default, the table says so.

## AI Copilot Configuration

> **Coming soon.** The AI Copilot is on the upcoming release track and is not yet available in the latest released version of ByteChef.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_COPILOT_ENABLED` | Enable or disable the AI copilot feature | `true` |
| `BYTECHEF_AI_COPILOT_PROVIDER` | Chat-model provider to prefer for Copilot - accepts the short provider name (e.g. `anthropic`, `openAi`) or the full catalog key (e.g. `ai.provider.anthropic`), case-insensitively; unrecognized values fall back to auto-detection. In CE it overrides auto-detection from the configured provider API keys/endpoints. In EE it is used as the environment default provider when set, provided that provider is enabled and has a configured chat model (`BYTECHEF_AI_PROVIDER_CHAT_<PROVIDER>_OPTIONS_MODEL`); otherwise Copilot falls back to the first enabled chat provider. A per-turn model picked in the Copilot toolbar always overrides this. | - |
| `BYTECHEF_AI_COPILOT_EMBEDDING_PROVIDER` | Embedding provider for the Copilot vector index (OLLAMA, OPENAI) | - |
| `BYTECHEF_AI_COPILOT_EMBEDDING_API_KEY` | API key for the Copilot embedding provider - OpenAI only. With Ollama, the docs index uses `BYTECHEF_AI_PROVIDER_OLLAMA_URL` and the optional `BYTECHEF_AI_PROVIDER_OLLAMA_API_KEY` (sensitive) | - |

## AI Agent Utils Configuration

Settings of the [Agent Utils](/platform/automation/build/workflows/ai/agent/agent-utils) tools.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_AGENT_UTILS_ALLOWED_PRIVATE_HOSTS` | Comma-separated hosts (host names, `*.corp.local` wildcards or `10.0.0.0/8` ranges) the Smart Web Fetch tool, the A2A Agent Tool and the API connector documentation fetch may reach even though they resolve to a private, loopback or link-local address. Every other such host is refused | - |
| `BYTECHEF_AI_AGENT_UTILS_WORKSPACE_BASEDIR` | Directory under which each tenant's agents get their own [workspace](/platform/automation/build/workflows/ai/agent/agent-utils#agent-workspace) for the File System, Glob, Grep, List Directory and Shell tools. When empty, those tools fail at run time | `${user.home}/bytechef/data/ai-agent-workspaces` |
| `BYTECHEF_AI_AGENT_UTILS_WORKSPACE_CLEANUP_INTERVAL` | How often each server removes expired test workspaces and the workspaces of deleted deployments, integration instances, workflows and tenants from its disk | `1h` |
| `BYTECHEF_AI_AGENT_UTILS_WORKSPACE_IDLE_RETENTION` | Remove the workspace of a deployed workflow when nothing in it has changed for this long. When unset, workspaces are kept while their deployment exists | - |
| `BYTECHEF_AI_AGENT_UTILS_WORKSPACE_TEST_RETENTION` | How long the workspaces of editor test runs are kept | `24h` |
| `BYTECHEF_AI_AGENT_UTILS_WORKSPACE_MAX_SIZE` | Largest size of one agent [workspace](/platform/automation/build/workflows/ai/agent/agent-utils#agent-workspace); writes that would go past it are refused. `0` means no limit | `1GB` |
| `BYTECHEF_AI_AGENT_UTILS_FILE_SYSTEM_ENABLED` | Offer the [File System, Glob, Grep and List Directory](/platform/automation/build/workflows/ai/agent/agent-utils#file-system-glob-grep-and-shell) tools to AI agents. They read and write files on the server's disk | `false` |
| `BYTECHEF_AI_AGENT_UTILS_SHELL_ENABLED` | Offer the [Shell Tools](/platform/automation/build/workflows/ai/agent/agent-utils#shell-tools) element to AI agents. Keep it disabled on a server shared by several tenants (see [Multi-tenant installations](/platform/automation/build/workflows/ai/agent/agent-utils#multi-tenant-installations)) | `false` |
| `BYTECHEF_AI_AGENT_UTILS_SHELL_ALLOW_LOCAL` | Allow Shell Tools elements to run commands directly on the server instead of in a Docker container. Local commands are not confined to the agent workspace; allow only on trusted single-tenant installations | `false` |
| `BYTECHEF_AI_AGENT_UTILS_SHELL_DOCKER_COMMAND` | Docker-compatible CLI on the server's `PATH` used to manage the shell containers (`docker`, `podman`) | `docker` |
| `BYTECHEF_AI_AGENT_UTILS_SHELL_DOCKER_IDLE_TIMEOUT` | How long an agent's shell container may stay unused before it is removed | `10m` |
| `BYTECHEF_AI_AGENT_UTILS_SHELL_DOCKER_IMAGE` | Container image for shell commands; it must provide `/bin/bash` and `sleep` | `debian:bookworm-slim` |

## AI Auto Memory Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_AUTO_MEMORY_PROVIDER` | Where AI agent [Auto Memory](/platform/settings/ai/memories#storage-providers) entries are stored (`JDBC`, `FILESYSTEM`, `AWS`). `FILESYSTEM` and `AWS` use the configured file storage; `AWS` requires the Enterprise Edition AWS file-storage module, and selecting a file-backed provider whose storage is not configured fails at startup. The JDBC store is used when unset | `JDBC` |

## AI Brave Configuration

> **Coming soon.** Brave Search configuration is on the upcoming release track and is not yet available in the latest released version of ByteChef.

Admins can also save this key per environment on [Settings → AI → Web Search](/platform/settings/ai/web-search). A key saved there takes precedence, and the key below counts only while `BYTECHEF_AI_BRAVE_ENABLED` is `true`.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_BRAVE_API_KEY` | Brave Search API key (sensitive) | - |
| `BYTECHEF_AI_BRAVE_ENABLED` | Enable or disable Brave Search | `false` |

Brave web search is offered to the AI Copilot and as the AI Agent Utils Brave Web Search tool only when `BYTECHEF_AI_BRAVE_ENABLED` is `true` and `BYTECHEF_AI_BRAVE_API_KEY` is set.

## AI Firecrawl Configuration

Admins can also save this key per environment on [Settings → AI → Web Search](/platform/settings/ai/web-search). A key saved there takes precedence, and the key below counts only while `BYTECHEF_AI_FIRECRAWL_ENABLED` is `true`.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_FIRECRAWL_API_KEY` | Firecrawl API key (sensitive) | - |
| `BYTECHEF_AI_FIRECRAWL_BASE_URL` | Firecrawl API base URL | `https://api.firecrawl.dev/v2` |
| `BYTECHEF_AI_FIRECRAWL_ENABLED` | Enable or disable Firecrawl | `false` |

<!-- Commented out until this ships; tracked in .agents/coming-soon-inventory.md (AI Gateway).
When restoring: automation/deploy/ai-gateway.md linked to #ai-gateway-configuration and lost the
fragment while this heading was hidden - give it back.
## AI Gateway Configuration

> **Coming soon.** The AI Gateway is on the upcoming release track and is not yet available in the latest released version of ByteChef.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_GATEWAY_ENABLED` | Enable or disable the AI Gateway | `false` |
| `BYTECHEF_AI_GATEWAY_OTLP_MAX_SPANS_PER_REQUEST` | Maximum spans accepted in a single OTLP request body. Requests exceeding this return HTTP 413. | `1000` |
| `BYTECHEF_AI_GATEWAY_RATE_LIMITING_ENABLED` | Enable or disable AI Gateway rate limiting | `false` |
| `BYTECHEF_AI_GATEWAY_RATE_LIMITING_PROVIDER` | Rate limiting provider | - |
| `BYTECHEF_AI_GATEWAY_EXTERNAL_SCORES_MAX_BATCH_SIZE` | Maximum scores accepted in a single batch POST. Requests exceeding this return HTTP 413. | `1000` |
-->
## AI Hub Configuration

> **Coming soon.** The AI Hub is on the upcoming release track and is not yet available in the latest released version of ByteChef.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_HUB_ENABLED` | Enable or disable the AI Hub surface (REST/GraphQL controllers, JDBC repositories, service beans); it runs only while the AI copilot is enabled | `true` |

## AI Chat Memory Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_MEMORY_PROVIDER` | Where AI agent chat memory is stored (`IN_MEMORY`, `JDBC`, `REDIS`, `AWS`). `BYTECHEF_DATABASE=h2` defaults this to `IN_MEMORY` because the `spring_ai_chat_memory` table used by the Chat Memory component is created only on PostgreSQL; the session tables of Chat Memory v2 (`ai_session`, `ai_session_event`) are created on both PostgreSQL and H2 | `JDBC` (`IN_MEMORY` on H2) |
| `BYTECHEF_AI_MEMORY_AWS_ACCESS_KEY_ID` | AWS access key ID of the S3 client used when the provider is `aws` (sensitive). Must be set together with `BYTECHEF_AI_MEMORY_AWS_SECRET_ACCESS_KEY`; when both are unset, `BYTECHEF_CLOUD_AWS_ACCESS_KEY_ID`/`BYTECHEF_CLOUD_AWS_SECRET_ACCESS_KEY` are used, and when those are unset too, the AWS default credentials provider chain | - |
| `BYTECHEF_AI_MEMORY_AWS_BUCKET_PREFIX` | Prefix of the per-tenant S3 bucket (`<prefix>-<tenantId>`) that stores chat memory when the provider is `aws`. S3 bucket names are global, so pick a prefix no other AWS account uses | `bytechef-chat-memory` |
| `BYTECHEF_AI_MEMORY_AWS_KEY_PREFIX` | Key prefix prepended to every object Chat Memory v1 and v2 store in S3 when the provider is `aws` | - |
| `BYTECHEF_AI_MEMORY_AWS_REGION` | AWS region of the S3 client used when the provider is `aws`. Falls back to `BYTECHEF_CLOUD_AWS_REGION`, then to the AWS default region provider chain | - |
| `BYTECHEF_AI_MEMORY_AWS_SECRET_ACCESS_KEY` | AWS secret access key of the S3 client used when the provider is `aws` (sensitive). Must be set together with `BYTECHEF_AI_MEMORY_AWS_ACCESS_KEY_ID`; see that variable for the fallback | - |
| `BYTECHEF_AI_MEMORY_AWS_SESSION_BUCKET_PREFIX` | Prefix of the per-tenant S3 bucket that Chat Memory v2 uses when the provider is `aws`. The bucket is named `<prefix>-<tenantId>`; when that is not a valid S3 bucket name, it is sanitized (lowercased, invalid characters replaced with hyphens, shortened if too long) and suffixed with a hash. S3 bucket names are global, so pick a prefix no other AWS account uses | `bytechef-session` |
| `BYTECHEF_AI_MEMORY_REDIS_HOST` | Redis server hostname used when the provider is `redis` | `localhost` |
| `BYTECHEF_AI_MEMORY_REDIS_PORT` | Redis server port used when the provider is `redis` | `6379` |
| `BYTECHEF_AI_MEMORY_REDIS_USERNAME` | Redis ACL username used when the provider is `redis`; requires `BYTECHEF_AI_MEMORY_REDIS_PASSWORD` | - |
| `BYTECHEF_AI_MEMORY_REDIS_PASSWORD` | Redis password used when the provider is `redis` (sensitive) | - |
| `BYTECHEF_AI_MEMORY_REDIS_SESSION_KEY_PREFIX` | Key prefix of Chat Memory v2 when the provider is `redis`; its keys start with `<prefix><tenantId>:` | `bytechef-session:` |
| `BYTECHEF_AI_MEMORY_SESSION_MAX_ARCHIVED_EVENTS` | Maximum number of archived (compacted-away) events Chat Memory v2 keeps per session when the provider is `redis` or `aws`; older archived events are deleted | `1000` |

## AI Knowledge Base Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_KNOWLEDGE_BASE_ENABLED` | Enable or disable knowledge base AI features | `false` |
| `BYTECHEF_AI_KNOWLEDGE_BASE_MAX_SIZE_BYTES` | Maximum total size in bytes of all knowledge base documents in a tenant. Uploads that would exceed it are rejected. `0` means unlimited | `1073741824` (1 GB) |
| `BYTECHEF_AI_KNOWLEDGE_BASE_OCR_PROVIDER` | OCR provider for knowledge base documents (NONE, AZURE, MISTRAL) | `NONE` |
| `BYTECHEF_AI_KNOWLEDGE_BASE_OCR_MISTRAL_API_KEY` | Mistral OCR API key (sensitive) | - |
| `BYTECHEF_AI_KNOWLEDGE_BASE_SUBSCRIPTIONS_DOCUMENT_PROCESS_EVENTS` | Number of subscribers for document process events | `1` |
| `BYTECHEF_AI_KNOWLEDGE_BASE_SUBSCRIPTIONS_DOCUMENT_CHUNK_UPDATE_EVENTS` | Number of subscribers for document chunk update events | `1` |

## AI MCP Server Configuration

> **Coming soon.** The MCP server is on the upcoming release track and is not yet available in the latest released version of ByteChef.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_MCP_SERVER_ENABLED` | Enable or disable the **management** MCP server. The per-server automation and embedded MCP endpoints are not gated by it. | `true` |

## AI Provider API Keys

| Environment Variable                        | Description | Default Value |
|---------------------------------------------|---|---|
| `BYTECHEF_AI_PROVIDER_ANTHROPIC_API_KEY`     | Anthropic API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_AZURE_OPEN_AI_API_KEY`  | Azure OpenAI API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_AZURE_OPEN_AI_ENDPOINT` | Azure OpenAI resource endpoint, e.g. `https://my-resource.openai.azure.com` | - |
| `BYTECHEF_AI_PROVIDER_DEEP_SEEK_API_KEY`     | DeepSeek API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_GROK_API_KEY`          | xAI Grok API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_GROQ_API_KEY`          | Groq API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_MISTRAL_API_KEY`       | Mistral API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_NVIDIA_API_KEY`        | NVIDIA API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_OLLAMA_URL`            | Base URL of the Ollama server. Setting it turns Ollama on; an admin can still switch it off on the AI Providers page | `http://localhost:11434` when Ollama is enabled without one |
| `BYTECHEF_AI_PROVIDER_OLLAMA_API_KEY`        | Optional. Sent as a bearer token, for an Ollama server behind an authenticating proxy or Ollama's hosted API (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_OPEN_AI_API_KEY`        | OpenAI API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_PERPLEXITY_API_KEY`    | Perplexity API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_STABILITY_API_KEY`     | Stability API key (sensitive) | - |
| `BYTECHEF_AI_PROVIDER_VERTEX_GEMINI_API_KEY` | Vertex Gemini API key (sensitive) | - |

## AI Chat Model Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_PROVIDER_CHAT_ANTHROPIC_OPTIONS_MODEL` | Anthropic chat model name | `claude-opus-5-5` |
| `BYTECHEF_AI_PROVIDER_CHAT_ANTHROPIC_OPTIONS_REASONING_EFFORT` | Anthropic reasoning effort for the AI Hub and Copilot chats (`OFF`, `LOW`, `MEDIUM`, `HIGH`, `EXTRA`, `MAX`); unset turns extended thinking off, the same as `OFF`, except on models that always reason (`claude-opus-5-5`, Fable, Mythos) or reason between tool calls (`claude-sonnet-5-5`) | - |
| `BYTECHEF_AI_PROVIDER_CHAT_ANTHROPIC_OPTIONS_TEMPERATURE` | Anthropic chat temperature (0.0-1.0) | `0.5` |
| `BYTECHEF_AI_PROVIDER_CHAT_AZURE_OPEN_AI_OPTIONS_MODEL` | Azure OpenAI chat model name (e.g., `gpt-4o`) | - |
| `BYTECHEF_AI_PROVIDER_CHAT_AZURE_OPEN_AI_OPTIONS_REASONING_EFFORT` | Azure OpenAI reasoning effort for the AI Hub and Copilot chats (`LOW`, `MEDIUM`, `HIGH`, `EXTRA`); unset uses the model's own default | - |
| `BYTECHEF_AI_PROVIDER_CHAT_DEEP_SEEK_OPTIONS_MODEL` | DeepSeek chat model name | `deepseek-chat` |
| `BYTECHEF_AI_PROVIDER_CHAT_GROK_OPTIONS_MODEL` | xAI Grok chat model name | `grok-4.7` |
| `BYTECHEF_AI_PROVIDER_CHAT_GROK_OPTIONS_REASONING_EFFORT` | xAI Grok reasoning effort for the AI Hub and Copilot chats (`LOW`, `MEDIUM`, `HIGH`); unset uses the model's own default | - |
| `BYTECHEF_AI_PROVIDER_CHAT_GROQ_OPTIONS_MODEL` | Groq chat model name | `llama-3.3-70b-versatile` |
| `BYTECHEF_AI_PROVIDER_CHAT_GROQ_OPTIONS_REASONING_EFFORT` | Groq reasoning effort for the AI Hub and Copilot chats (`LOW`, `MEDIUM`, `HIGH`); unset uses the model's own default | - |
| `BYTECHEF_AI_PROVIDER_CHAT_MISTRAL_OPTIONS_MODEL` | Mistral chat model name | `mistral-large-latest` |
| `BYTECHEF_AI_PROVIDER_CHAT_NVIDIA_OPTIONS_MODEL` | NVIDIA chat model name | `meta/llama-3.1-70b-instruct` |
| `BYTECHEF_AI_PROVIDER_CHAT_NVIDIA_OPTIONS_REASONING_EFFORT` | NVIDIA reasoning effort for the AI Hub and Copilot chats (`LOW`, `MEDIUM`, `HIGH`); unset uses the model's own default | - |
| `BYTECHEF_AI_PROVIDER_CHAT_OLLAMA_OPTIONS_MODEL` | Ollama chat model name (e.g., `qwen3:8b`); the model must be pulled on your Ollama instance | First local chat model installed on the Ollama server |
| `BYTECHEF_AI_PROVIDER_CHAT_OLLAMA_OPTIONS_REASONING_EFFORT` | Ollama reasoning effort for the AI Hub and Copilot chats (`OFF`, `LOW`, `MEDIUM`, `HIGH`); unset leaves thinking off | - |
| `BYTECHEF_AI_PROVIDER_CHAT_OPEN_AI_OPTIONS_MODEL` | OpenAI chat model name | `gpt-5.1` |
| `BYTECHEF_AI_PROVIDER_CHAT_OPEN_AI_OPTIONS_TEMPERATURE` | OpenAI chat temperature (0.0-2.0) | `1` |
| `BYTECHEF_AI_PROVIDER_CHAT_OPEN_AI_OPTIONS_REASONING_EFFORT` | OpenAI reasoning effort for the AI Hub and Copilot chats (`LOW`, `MEDIUM`, `HIGH`, `EXTRA`); the old `..._REASONING_EFFECT` still works, and its `NONE` sends no effort, so the model uses its own default | `MEDIUM` |
| `BYTECHEF_AI_PROVIDER_CHAT_OPEN_AI_OPTIONS_VERBOSITY` | OpenAI response verbosity (NONE, LOW, MEDIUM, HIGH) | `LOW` |
| `BYTECHEF_AI_PROVIDER_CHAT_PERPLEXITY_OPTIONS_MODEL` | Perplexity chat model name | `sonar` |
| `BYTECHEF_AI_PROVIDER_CHAT_PERPLEXITY_OPTIONS_REASONING_EFFORT` | Perplexity reasoning effort for the AI Hub and Copilot chats (`LOW`, `MEDIUM`, `HIGH`); unset uses the model's own default | - |
| `BYTECHEF_AI_PROVIDER_CHAT_VERTEX_GEMINI_OPTIONS_MODEL` | Vertex Gemini chat model name | `gemini-3.8-flash` |
| `BYTECHEF_AI_PROVIDER_CHAT_VERTEX_GEMINI_OPTIONS_REASONING_EFFORT` | Vertex Gemini reasoning effort for the AI Hub and Copilot chats (`LOW`, `MEDIUM`, `HIGH`); unset uses the model's own default | - |

Effort is sent only to models the model catalog marks as reasoning models, to models it doesn't list, and to every model
when no catalog is available. On Ollama it is sent only to installed models with the thinking capability. A level the
provider lacks drops to its highest (`MAX` becomes `EXTRA` on OpenAI), and no temperature is sent with a `LOW` to `MAX`
effort. `OFF` turns reasoning off only on Ollama thinking models and on Anthropic models whose thinking can be turned off
(not `claude-opus-5-5`, `claude-sonnet-5-5`, Fable or Mythos). Elsewhere a chat's `OFF` falls back to the configured
effort, so the model picker offers `OFF` only where it works. Users can pick another model and effort per chat.

## AI Embedding Model Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_PROVIDER_EMBEDDING_MISTRAL_OPTIONS_MODEL` | Mistral embedding model name | `mistral-embed` |
| `BYTECHEF_AI_PROVIDER_EMBEDDING_OLLAMA_OPTIONS_MODEL` | Ollama embedding model name (e.g., `nomic-embed-text`); the model must be pulled on your Ollama instance | First embedding model installed on the Ollama server |
| `BYTECHEF_AI_PROVIDER_EMBEDDING_OPEN_AI_OPTIONS_MODEL` | OpenAI embedding model name | `text-embedding-3-small` |

## AI Image Model Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_PROVIDER_IMAGE_OPEN_AI_OPTIONS_MODEL` | OpenAI image model name | `dall-e-3` |

## AI Vectorstore Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AI_VECTORSTORE_PROVIDER` | Vector store provider (PGVECTOR) | `PGVECTOR` |
| `BYTECHEF_AI_VECTORSTORE_PGVECTOR_URL` | JDBC URL for the pgvector PostgreSQL database | - |
| `BYTECHEF_AI_VECTORSTORE_PGVECTOR_DIMENSIONS` | Width of the stored embedding vectors. Must match the embedding model, for example `768` for Ollama's `nomic-embed-text` | `1536` |
| `BYTECHEF_AI_VECTORSTORE_PGVECTOR_USERNAME` | pgvector database username (sensitive) | - |
| `BYTECHEF_AI_VECTORSTORE_PGVECTOR_PASSWORD` | pgvector database password (sensitive) | - |

## Analytics Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_ANALYTICS_ENABLED` | Enable or disable product analytics (PostHog). `false` in the base configuration, but the `prod` profile - which the published container image activates - sets it to `true`, so a self-hosted container has analytics **on** unless you set this explicitly. | `true` in the published image |

## Approval Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_APPROVAL_SIGNED_TOKEN_SECRET` | Base64 secret, at least 32 bytes, that signs approval links and resume ids (sensitive). Unset derives it from the encryption key. In an Enterprise Edition distributed deployment, set the same value on every app that issues or accepts these links (worker, execution, webhook and runtime job apps): the worker, execution and webhook apps have no encryption key to derive it from | - |
| `BYTECHEF_APPROVAL_SIGNED_TOKEN_PREVIOUS_SECRETS` | Comma-separated Base64 secrets still accepted when verifying links after the secret was rotated (sensitive). New links are always signed with the current secret | - |
| `BYTECHEF_APPROVAL_SIGNED_TOKEN_REQUIRED` | Reject unsigned links and fail startup when no signing secret can be resolved. Without it, an app with no secret issues and accepts unsigned links | `false` |
| `BYTECHEF_APPROVAL_SIGNED_TOKEN_DEFAULT_TTL` | Lifetime of a signed link that does not set its own expiry (ISO-8601 duration) | `P30D` |
| `BYTECHEF_APPROVAL_SIGNED_TOKEN_CLOCK_SKEW` | Tolerance added to a link's expiry when it is checked, for clocks that differ between apps (ISO-8601 duration) | `PT60S` |
| `BYTECHEF_WORKFLOW_EXECUTION_APPROVAL_EXPIRY_ENABLED` | Enable the sweep that fails a run shortly after its pending approval expires | `true` |
| `BYTECHEF_AUTOMATION_APPROVAL_TASK_RECONCILIATION_ENABLED` | Mark an open Approval Tasks entry as expired when its approval expires, instead of leaving it open with a dead link | `true` |
| `BYTECHEF_WEBHOOK_DISCORD_PUBLIC_KEY` | Public key of the Discord app whose Interactions Endpoint URL is `<public-url>/discord/interactivity`. It verifies the signature of the button presses and answers sent from Discord messages; set the same key on the Discord connection | - |
| `BYTECHEF_WEBHOOK_WHATSAPP_VERIFY_TOKEN` | Token that Meta sends back when it verifies the WhatsApp interactivity webhook at `<public-url>/whatsapp/interactivity`. Without it, the verification request is refused | - |

## Asset File Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_ASSET_FILE_ENABLED` | Enable or disable Asset Files: the Files page, its APIs, public download links and the Asset File component | `true` |
| `BYTECHEF_ASSET_FILE_MAX_FILE_SIZE_BYTES` | Largest single asset file in bytes. A negative value disables the limit | `26214400` (25 MB) |
| `BYTECHEF_ASSET_FILE_MAX_TEXT_EDIT_BYTES` | Largest asset file in bytes that can be opened for text editing | `1048576` (1 MB) |
| `BYTECHEF_ASSET_FILE_MAX_VERSIONS_PER_FILE` | Number of versions kept per asset file. A negative value keeps all versions | `10` |
| `BYTECHEF_ASSET_FILE_PER_WORKSPACE_TOTAL_BYTES` | Total asset file bytes per workspace and environment. A negative value disables the limit | `1073741824` (1 GB) |
| `BYTECHEF_ASSET_FILE_SHARING_PUBLIC_LINK_ENABLED` | Allow asset files to be shared through public download links | `true` |

## Audit Configuration

Audit events are an Enterprise Edition feature, see [Audit Events](/platform/settings/audit-events).

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AUDIT_ENABLED` | Record audit events. When off, nothing is written and **Settings → Audit Events** explains how to turn recording on; entries recorded earlier are still listed and purged by the retention job | `false` |
| `BYTECHEF_AUDIT_CREDENTIAL_USAGE_INTERVAL` | Minimum time between two `CREDENTIAL_USED` entries for the same credential on each server instance. Zero or a negative value records every request | `1h` |
| `BYTECHEF_AUDIT_MASK_PRINCIPALS` | Mask principals (e.g. `a***@example.com`) when entries are read through the API. The stored entries are unchanged | `false` |
| `BYTECHEF_AUDIT_RECORD_ALLOWED_PERMISSION_CHECKS` | Also record passed permission checks on calls that change something and have no event type of their own | `false` |
| `BYTECHEF_AUDIT_RETENTION_CRON` | When the purge of old entries runs, as a cron expression in the JVM time zone | `0 0 2 * * *` |
| `BYTECHEF_AUDIT_RETENTION_DAYS` | Age in days at which an entry is purged. Zero or a negative value disables the purge | `365` |

<!-- Commented out until this ships; tracked in .agents/coming-soon-inventory.md (Context Store).
When restoring: automation/data/context-store.md linked to #context-store-configuration and lost
the fragment while this heading was hidden - give it back.
## Context Store Configuration

> **Coming soon.** The Context Store is on the upcoming release track and is not yet available in the latest released version of ByteChef.

The Context Store sync engine writes records to Postgres by default (the same database used for the rest of ByteChef). Setting a `CLICKHOUSE_URL` opts the deployment into an alternative ClickHouse backend for record storage; each Context Store source then picks `POSTGRES` or `CLICKHOUSE` at create time. Postgres-backed sources are unaffected by these variables - they continue to use the primary application database.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_CONTEXT_STORE_CLICKHOUSE_URL` | JDBC URL for the optional ClickHouse server (e.g. `jdbc:clickhouse://host:8123/database`). When unset, the ClickHouse backend is unreachable and the UI hides the backend selector. | - |
| `BYTECHEF_CONTEXT_STORE_CLICKHOUSE_USERNAME` | ClickHouse username (sensitive) | - |
| `BYTECHEF_CONTEXT_STORE_CLICKHOUSE_PASSWORD` | ClickHouse password (sensitive) | - |
-->
## Async Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_ASYNC_CONCURRENCY_LIMIT` | Upper bound on concurrent tasks on the default async executor, which carries mail, notifications and other background work. There is no queue: a submitter waits for a permit. Workflow task and trigger execution are bounded separately by the worker variables below | `200` |

## Automation Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AUTOMATION_ENABLED` | Whether Automation is available. When `false`, its pages are hidden, its public API, API Platform endpoints, MCP and A2A servers answer 404, and its triggers, schedules and webhooks no longer start workflows. Nothing is deleted: set it back to `true` to resume. Webhook calls and scheduled runs that fall in the meantime are lost, while polling triggers may pick up what they missed on their next poll. Runs already in progress finish. Management MCP tools that belong only to it are left out. Workflows and trigger subscriptions of Embedded's connected users keep running. Files shared with a public link stay available. The Approval Tasks page stays reachable by its URL. On a distributed deployment, set the same value on every service. Can be `false` only in the Enterprise Edition and while Embedded is enabled | `true` |

## Cache Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_CACHE_PROVIDER` | Cache provider (CAFFEINE, REDIS). `REDIS` is EE only: it keeps the shared state caches in Redis and every other cache in each node's memory. See [Node roles](./node-roles#shared-state-caches). | `CAFFEINE` |

## Cloud Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_CLOUD_PROVIDER` | Cloud provider (AWS, NONE) | `NONE` |
| `BYTECHEF_CLOUD_AWS_ACCESS_KEY_ID` | AWS access key ID (sensitive) | - |
| `BYTECHEF_CLOUD_AWS_SECRET_ACCESS_KEY` | AWS secret access key (sensitive) | - |
| `BYTECHEF_CLOUD_AWS_REGION` | AWS region | - |
| `BYTECHEF_CLOUD_AWS_ACCOUNT_ID` | AWS account ID | - |

## Component Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_COMPONENT_BASH_ENABLED` | Register the deprecated [Bash](/reference/components/bash_v1) component. Its scripts run on the server with the server's environment and files, so enable it only where every workflow author is trusted with the server | `false` |
| `BYTECHEF_COMPONENT_CLAUDE_CODE_ENABLED` | Register the [Claude Code](/reference/components/claude-code_v1) component. Its agent runs with full tool permissions on the server, so enable it only on trusted single-tenant installations | `false` |
| `BYTECHEF_COMPONENT_CLAUDE_CODE_WORKSPACE_BASEDIR` | Directory under which each workflow gets the [working directory](/reference/components/claude-code_v1#how-a-run-works) of its Claude Code runs. The directories are kept between runs. When empty, Chat fails at run time | `${user.home}/bytechef/data/claude-code-workspaces` |
| `BYTECHEF_COMPONENT_CLAUDE_CODE_WORKSPACE_CLEANUP_INTERVAL` | How often each node removes expired Claude Code test workspaces and the workspaces of deleted tenants, deployments, integration instances and workflows | `1h` |
| `BYTECHEF_COMPONENT_CLAUDE_CODE_WORKSPACE_IDLE_RETENTION` | Remove deployed Claude Code workspaces in which nothing changed for this long. When empty, they are kept while their deployment exists | |
| `BYTECHEF_COMPONENT_CLAUDE_CODE_WORKSPACE_MAX_SIZE` | Largest size of one Claude Code workspace. Write, Edit and MultiEdit are refused past it, and only cleanup commands run while a workspace is over it. `0` means no limit | `1GB` |
| `BYTECHEF_COMPONENT_CLAUDE_CODE_WORKSPACE_TEST_RETENTION` | How long the Claude Code workspaces of editor test runs are kept | `24h` |
| `BYTECHEF_COMPONENT_CUSTOM_COMPONENT_JAVA_ENABLED` | Enable Java (jar) custom components, which run on the server JVM with full host access and no sandbox. Disabled by default; enable it only on a trusted single-tenant installation. When disabled, Java custom component uploads are rejected and Java custom components that are already stored are not loaded, so workflows that use them fail; other languages (JavaScript, Python) continue to work. The import dialog then accepts only `.js` and `.py` files. See [Custom Components](/platform/settings/components/custom-components#restricting-java-uploads). | `false` |
| `BYTECHEF_COMPONENT_FILESYSTEM_ENABLED` | Register the [Filesystem](/reference/components/filesystem_v1) component. Its actions read, write and delete files on the server, so enable it only where every workflow author is trusted with the server | `false` |
| `BYTECHEF_COMPONENT_HTTP_ALLOWED_PRIVATE_HOSTS` | Comma-separated hosts that component HTTP requests may reach even though they resolve to an internal address: private, loopback, link-local, CGNAT, multicast or IPv6 unique-local (host names, ignoring case, `*.corp.local` wildcards or `10.0.0.0/8` ranges). When empty, every internal address is blocked. ByteChef does not start when a range is invalid. It applies to all components that use the shared HTTP client, including HTTP Client, File Storage and custom components, to their redirects and proxies, and to the OAuth2 token and refresh requests of connections. MCP Client connections use `BYTECHEF_OAUTH2_DISCOVERY_ALLOWED_PRIVATE_HOSTS` for those requests instead. List every internal service your workflows call, such as `jira.corp.local` or a Docker service name. It does not cover components that open their own connections, such as databases and AI models, so also restrict outgoing traffic at the network level | - |
| `BYTECHEF_COMPONENT_REGISTRY_EXCLUDE` | Comma-separated names of components to exclude from the registry. Letter case is ignored | - |

## Coordinator Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_COORDINATOR_ENABLED` | Enable or disable the coordinator | `true` |

## Coordinator Task Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_COORDINATOR_TASK_SUBSCRIPTIONS_APPLICATION_EVENTS` | Number of application event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TASK_SUBSCRIPTIONS_RESUME_JOB_EVENTS` | Number of resume job event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TASK_SUBSCRIPTIONS_START_JOB_EVENTS` | Number of start job event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TASK_SUBSCRIPTIONS_STOP_JOB_EVENTS` | Number of stop job event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TASK_SUBSCRIPTIONS_TASK_EXECUTION_COMPLETE_EVENTS` | Number of task execution complete event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TASK_SUBSCRIPTIONS_TASK_EXECUTION_ERROR_EVENTS` | Number of task execution error event subscribers | `1` |

## Coordinator Trigger Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_COORDINATOR_TRIGGER_POLLING_CHECK_PERIOD` | Trigger polling interval in minutes | `5` |
| `BYTECHEF_COORDINATOR_TRIGGER_SUBSCRIPTIONS_APPLICATION_EVENTS` | Number of application event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TRIGGER_SUBSCRIPTIONS_TRIGGER_EXECUTION_COMPLETE_EVENTS` | Number of trigger execution complete event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TRIGGER_SUBSCRIPTIONS_TRIGGER_EXECUTION_ERROR_EVENTS` | Number of trigger execution error event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TRIGGER_SUBSCRIPTIONS_TRIGGER_LISTENER_EVENTS` | Number of trigger listener event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TRIGGER_SUBSCRIPTIONS_TRIGGER_POLL_EVENTS` | Number of trigger poll event subscribers | `1` |
| `BYTECHEF_COORDINATOR_TRIGGER_SUBSCRIPTIONS_TRIGGER_WEBHOOK_EVENTS` | Number of trigger webhook event subscribers | `1` |

## Datasource Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_DATABASE` | Set to `h2` to run on an embedded H2 file database under `~/.bytechef`, with no PostgreSQL server. Evaluation and local development only; leave unset for PostgreSQL. | - |
| `BYTECHEF_DATASOURCE_URL` | Database URL | - |
| `BYTECHEF_DATASOURCE_USERNAME` | Database username (sensitive) | - |
| `BYTECHEF_DATASOURCE_PASSWORD` | Database password (sensitive) | - |
| `BYTECHEF_DATASOURCE_MAXIMUM_POOL_SIZE` | Maximum JDBC connections in the pool. Shared by Quartz's 10 job-store threads, workflow task execution and request threads, so it must stay comfortably above Quartz's thread count on its own | `30` |

`BYTECHEF_DATABASE=h2` supplies the datasource itself, so the three `BYTECHEF_DATASOURCE_*`
variables are unnecessary alongside it. See
[Local Docker](/platform/use-bytechef/self-hosted/installation/local-docker) for what H2 does and
does not support.

## Data Storage Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_DATA_STORAGE_PROVIDER` | Data storage provider (AWS, FILESYSTEM, JDBC) | `JDBC` |

## Data Table Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_DATA_TABLE_MAX_SIZE_BYTES` | Maximum total size in bytes of all data tables in a tenant. `0` means unlimited. Coming soon: this setting is not available yet | `52428800` (50 MB) |

## Discovery Service Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_DISCOVERY_SERVICE_PROVIDER` | Discovery service provider (REDIS) | `REDIS` |

## Edition Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_EDITION` | ByteChef edition (CE, EE) | `EE` |

## External Invocation Log Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_EXTERNAL_INVOCATION_LOG_RETENTION_DAYS` | Number of days external invocation records are kept before the retention job deletes them. Enterprise Edition | `90` |

## Embedded Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_EMBEDDED_ALLOWED_PARENT_ORIGINS` | Comma-separated origins (scheme, host and optional port, no path or wildcard, e.g. `https://app.example.com,https://admin.example.com`) of the applications allowed to embed the Automation Hub, Workflow Builder and Integration Marketplace pages. It is sent as `Content-Security-Policy: frame-ancestors` on those pages, and the pages accept their initialization message only from these origins. When empty, any origin can embed the pages and the pages log a warning in the browser console. EE only | - |
| `BYTECHEF_EMBEDDED_APP_EVENT_IDEMPOTENCY_KEY_RETENTION` | How long the `Idempotency-Key` of a fired [App Event](/platform/embedded/build/app-events#the-idempotency-key) is kept after its last use, for example `24h` or `7d`. A number without a unit is in hours. After that, the same key starts the workflows again. It must be greater than zero, or the server does not start. EE only | `24h` |
| `BYTECHEF_EMBEDDED_ENABLED` | Whether Embedded is available. When `false`, its pages are hidden, its API and MCP servers answer 404, and its triggers, schedules and webhooks no longer start workflows, including the workflows and trigger subscriptions of connected users. Nothing is deleted: set it back to `true` to resume. Webhook calls and scheduled runs that fall in the meantime are lost, while polling triggers may pick up what they missed on their next poll. Runs already in progress finish. Management MCP tools that belong only to it are left out. On a distributed deployment, set the same value on every service. Cannot be `false` together with `BYTECHEF_AUTOMATION_ENABLED`. EE only | `true` |

## Environment Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_ENVIRONMENT` | Restrict the instance to a single environment (DEVELOPMENT, STAGING, PRODUCTION) | - |

## Encryption Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_ENCRYPTION_PROVIDER` | Encryption provider (FILESYSTEM, PROPERTY). `FILESYSTEM` generates a key on first start and keeps it in `~/.bytechef/key` (`/root/.bytechef/key` in the Docker image). In a container, bind-mount `~/.bytechef` to the host, or the key is lost when the container is re-created and stored credentials can no longer be decrypted. Use `PROPERTY` for multiple replicas or ephemeral disks. | `FILESYSTEM` |
| `BYTECHEF_ENCRYPTION_PROPERTY_KEY` | Encryption key (sensitive). Required when `BYTECHEF_ENCRYPTION_PROVIDER=PROPERTY`; use the same stable value on every instance. | - |

## Feature Flags

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_FEATURE_FLAGS` | Comma-separated list of enabled feature flags, for example `ff-123,ff-456` | - |

## File Storage Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_FILE_STORAGE_PROVIDER` | File storage provider (AWS, FILESYSTEM, JDBC) | `FILESYSTEM` |
| `BYTECHEF_FILE_STORAGE_FILESYSTEM_BASEDIR` | Base directory for filesystem storage | `${user.home}/bytechef/data/file-storage` |
| `BYTECHEF_FILE_STORAGE_AWS_BUCKET` | AWS S3 bucket name | - |

## Help Hub Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_HELP_HUB_ENABLED` | Enable or disable the help hub | `false` |

## Kafka Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_KAFKA_BOOTSTRAP_SERVERS` | Comma-separated list of Kafka bootstrap servers (`host:port`) | `localhost:9092` |
| `BYTECHEF_KAFKA_CONSUMER_GROUP_ID` | Kafka consumer group identifier | `bytechef` |

## Mail Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_MAIL_AUTH` | Enable mail authentication | `false` |
| `BYTECHEF_MAIL_BASE_URL` | Base URL for mail links | `BYTECHEF_PUBLIC_URL` |
| `BYTECHEF_MAIL_DEBUG` | Enable mail debug | `false` |
| `BYTECHEF_MAIL_FAILURE_NOTIFICATION_THROTTLE_WINDOW` | Minimum time between two job failed emails of the same notification and workflow; `0` sends an email for every failure | `1h` |
| `BYTECHEF_MAIL_FROM` | From email address | `noreply@app.bytechef.io` |
| `BYTECHEF_MAIL_HOST` | Mail server host | `localhost` |
| `BYTECHEF_MAIL_PASSWORD` | Mail password (sensitive) | - |
| `BYTECHEF_MAIL_PORT` | Mail server port | `25` |
| `BYTECHEF_MAIL_PROTOCOL` | Mail protocol | `smtp` |
| `BYTECHEF_MAIL_SSL_ENABLED` | Enable SSL for mail | `false` |
| `BYTECHEF_MAIL_STARTTLS_ENABLE` | Enable STARTTLS | `false` |
| `BYTECHEF_MAIL_STARTTLS_REQUIRED` | Require STARTTLS | `false` |
| `BYTECHEF_MAIL_USERNAME` | Mail username (sensitive) | - |

## MCP Server Catalog Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_MCP_SERVER_CATALOG_ENABLED` | Load the catalog of known MCP servers. The MCP Client connection dialog lists them under **Choose a known server**, and predefined OAuth2 apps for those servers are applied. When disabled, ByteChef sends no catalog requests, the dialog shows no known servers, and MCP Client connections are configured by hand | `true` |

## Message Broker Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_MESSAGE_BROKER_PROVIDER` | Message broker between coordinator and workers (`AMQP`, `AWS`, `JMS`, `KAFKA`, `MEMORY`, `REDIS`). See [Message brokers](./message-brokers) | `MEMORY` |
| `BYTECHEF_MESSAGE_BROKER_AWS_CONTROL_PROVIDER` | With the `AWS` broker, the transport for control messages that must reach every node (`SQS`, `REDIS`). `SQS` uses one shared queue and is correct for a single node only; set `REDIS` when more than one node runs | `SQS` |

## OAuth2 Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_OAUTH2_REDIRECT_URI` | OAuth2 redirect URI | `BYTECHEF_PUBLIC_URL/callback` |
| `BYTECHEF_OAUTH2_PREDEFINED_APPS_<APP_NAME>_CLIENT_ID` | Client ID for predefined OAuth2 app (sensitive) | - |
| `BYTECHEF_OAUTH2_PREDEFINED_APPS_<APP_NAME>_CLIENT_SECRET` | Client secret for predefined OAuth2 app (sensitive) | - |
| `BYTECHEF_OAUTH2_DISCOVERY_ALLOWED_PRIVATE_HOSTS` | Comma-separated hosts (host names, `*.corp.local` wildcards or `10.0.0.0/8` ranges) that MCP Client OAuth2 sign-in and [trusted logins](/platform/embedded/configure/mcp-servers#trusted-logins) of embedded MCP servers may reach although they would otherwise be refused. Automatic OAuth2 discovery, dynamic client registration, and the MCP Client token and refresh requests only call `https` URLs on public addresses; a listed host may also use `http` and resolve to a private, loopback or link-local address. Listed hosts skip both the `https` and the private-address checks, so list only hosts you trust, such as an MCP server or authorization server on your internal network. The former name `BYTECHEF_OAUTH2_DISCOVERY_ALLOWED_HOSTS` still works | - |
| `BYTECHEF_OAUTH2_CLIENT_METADATA_DOCUMENT_MODE` | When MCP Client OAuth2 sign-in may use ByteChef's client ID metadata document (served at `BYTECHEF_PUBLIC_URL/client-metadata.json`) as its client ID, for authorization servers that accept one and don't support dynamic client registration. `auto` uses it when `BYTECHEF_PUBLIC_URL` and the redirect URI are `https` and resolve to public addresses; `enabled` uses it whenever both are `https`, for instances the authorization server can reach although they resolve to private addresses inside your network; `disabled` never uses it and stops serving the document | `auto` |
| `BYTECHEF_OAUTH2_AUTHORIZATION_SERVER_ENABLED` | Enable the built-in OAuth2 authorization server (clients are managed under **Settings > OAuth2 Clients**, Enterprise Edition). When disabled, the authorization server endpoints and the OAuth2 resource-server support on the MCP endpoints are not exposed | `true` |
| `BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_URI` | Issuer identifier (`iss` claim / issuer URI) whose JWTs are trusted on the MCP endpoints. Repeat with `_1_`, `_2_`, … for additional issuers. Setting any issuer variable replaces the default list, which holds only the self issuer | `BYTECHEF_PUBLIC_URL` |
| `BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_TENANT_CLAIM` | JWT claim whose value is the ByteChef tenant id (for the built-in authorization server this is the minted `tenant_id` claim) | `tenant_id` |
| `BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_AUTHORITIES_CLAIM` | JWT claim (e.g. `groups`, `roles`) whose values are mapped to granted authorities. When unset, authorities are resolved from the ByteChef user identified by `sub` | - |
| `BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_AUTHORITIES_0` | Authority granted to every token from this issuer, in addition to any mapped from the authorities claim | - |
| `BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_SELF` | Whether this issuer is the ByteChef built-in authorization server; when `true`, audience validation enforces that a token's `aud` contains the requested MCP endpoint URL | `true` |
| `BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_AUDIENCE` | For an external issuer, the fixed audience value its tokens must carry. When unset, audience validation is skipped for this issuer | - |

## Plan Limits Configuration

> **Coming soon.** Plan-limit enforcement (tiers, rate limiting, concurrency slots, cost caps, and the quota variables below) is on the upcoming release track and is not yet available in the latest released version of ByteChef.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_PLAN_TIER` | Plan tier whose limits apply to the deployment (`SELF_HOSTED`, `FREE`, `PRO`, `TEAM`, `ENTERPRISE`). `SELF_HOSTED` leaves every limit unset - the pre-plan unlimited behavior | `SELF_HOSTED` |
| `BYTECHEF_PLAN_ENFORCEMENT_ENABLED` | Enable plan-limit enforcement (rate limits, concurrency slots, cost cap, quotas). With the `SELF_HOSTED` tier every limit is null, so enforcement is a no-op until a tier is configured | `true` |
| `BYTECHEF_PLAN_ENFORCEMENT_PROVIDER` | Backing store for rate buckets and concurrency counters (`local`, `redis`). `local` keeps per-node in-memory state; `redis` shares state across nodes for strict global limits and fails open on Redis outages | `local` |
| `BYTECHEF_PLAN_LIMITS_INCLUDED_MONTHLY_COST_USD` | Override: execution spend (USD) allowed per calendar month (UTC) before new asynchronous runs are rejected | tier default |
| `BYTECHEF_PLAN_LIMITS_SYNC_REQUESTS_PER_MINUTE` | Override: sustained per-minute rate for synchronous workflow executions (webhook trigger calls plus the MCP and A2A secret-key endpoints) | tier default |
| `BYTECHEF_PLAN_LIMITS_ASYNC_REQUESTS_PER_MINUTE` | Override: sustained per-minute rate for asynchronous workflow submissions | tier default |
| `BYTECHEF_PLAN_LIMITS_API_REQUESTS_PER_MINUTE` | Override: sustained per-minute rate for general public API requests | tier default |
| `BYTECHEF_PLAN_LIMITS_BURST_MULTIPLIER` | Override: token-bucket burst capacity as a multiple of the sustained rate | tier default |
| `BYTECHEF_PLAN_LIMITS_MAX_CONCURRENT_EXECUTIONS` | Override: concurrent execution slots per tenant | tier default |
| `BYTECHEF_PLAN_LIMITS_SYNC_RUN_TIMEOUT` | Override: wall-clock limit for a synchronous run (ISO-8601 duration, e.g. `PT2M`). Caps the webhook sync wait; it can only tighten the built-in default, never extend it | tier default |
| `BYTECHEF_PLAN_LIMITS_ASYNC_RUN_TIMEOUT` | Override: wall-clock limit for an asynchronous run (ISO-8601 duration). Enforced by the job timeout monitor | tier default |
| `BYTECHEF_PLAN_LIMITS_MAX_WORKSPACES` | Override: number of workspaces the tenant may create | tier default |
| `BYTECHEF_PLAN_LIMITS_MAX_STORAGE_BYTES` | Override: total asset-file storage bytes across the tenant | tier default |
| `BYTECHEF_PLAN_LIMITS_LOG_RETENTION_DAYS` | Override: execution history retention window in days; older finished runs are purged by the retention monitor | tier default |
| `BYTECHEF_PLAN_LIMITS_MAX_MEMBERS` | Override: number of member accounts (pending invitations count) | tier default |

Rejections increment the `bytechef_plan_limit_rejection` counter (tag `limit` =
`login`, `sync`, `api`, `preauth`, `resume`, `async`, `concurrency`, `cost`, `timeout`,
`workspace`, `member` or `storage`) when observability is enabled. Rate and cost rejections return HTTP 429
with `Retry-After`; quota rejections (workspaces, members, storage) return HTTP 403 - a capacity
ceiling is not retryable.

## Project Import Configuration

Limits for an imported project archive, a project template from the catalog, and a shared project or workflow template.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_AUTOMATION_PROJECT_IMPORT_MAX_ENTRY_COUNT` | Maximum number of files in the archive. `0` means no limit | `1000` |
| `BYTECHEF_AUTOMATION_PROJECT_IMPORT_MAX_ENTRY_SIZE` | Maximum uncompressed size of one file. `0` means no limit | `10MB` |
| `BYTECHEF_AUTOMATION_PROJECT_IMPORT_MAX_TOTAL_SIZE` | Maximum uncompressed size of all files together. `0` means no limit | `50MB` |

## Public URL Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_PUBLIC_URL` | Public URL of the ByteChef instance. Used to build webhook, OAuth2 redirect and email links, so set it to the address users and external services reach | empty; `http://127.0.0.1:8080` in the published image |

## RabbitMQ Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_RABBITMQ_HOST` | RabbitMQ server hostname | `localhost` |
| `BYTECHEF_RABBITMQ_PORT` | RabbitMQ server port | `5672` |
| `BYTECHEF_RABBITMQ_USERNAME` | RabbitMQ username (sensitive) | `guest` |
| `BYTECHEF_RABBITMQ_PASSWORD` | RabbitMQ password (sensitive) | `guest` |

## Redis Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_REDIS_HOST` | Redis server hostname | `localhost` |
| `BYTECHEF_REDIS_PORT` | Redis server port | `6379` |
| `BYTECHEF_REDIS_PASSWORD` | Redis password (sensitive) | - |
| `BYTECHEF_REDIS_DATABASE` | Redis database index | `0` |
| `BYTECHEF_REDIS_TIMEOUT` | Command timeout in milliseconds | `60000` |

## Resources Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_RESOURCES_WEB` | Web resources location | `file:///opt/bytechef/client/` |

## Script Configuration

Limits of the [script sandbox](/platform/use-bytechef/self-hosted/configuration/script-sandbox) that JavaScript and Python code from the Script component, Script tools, script item processors and AI skill scripts runs in.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_SCRIPT_SANDBOX_ENABLED` | Apply GraalVM's constrained sandbox policy and the CPU and heap limits to strict JavaScript and Python executions. When `false`, scripts still have no host, file, environment, thread or process access, but run without resource limits | `true` |
| `BYTECHEF_SCRIPT_SANDBOX_MAX_CPU_TIME` | CPU time one strict script execution may use before it fails. Counts CPU time, not wall-clock time | `5m` |
| `BYTECHEF_SCRIPT_SANDBOX_MAX_HEAP_MEMORY` | Heap one strict script execution may allocate before it fails. Skipped, with a warning in the server log, on a JVM that cannot enforce it | `512MB` |
| `BYTECHEF_SCRIPT_SANDBOX_MAX_CONCURRENT_EXECUTIONS` | Number of strict executions started from virtual threads that run at once; further ones wait. Must be at least `1` | `16` |

## Security Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_SECURITY_CONTENT_SECURITY_POLICY` | Content Security Policy | `"default-src 'self'; frame-src 'self' https://*.command.ai data:; script-src 'self' 'unsafe-inline' 'unsafe-eval' https://*.command.ai https://*.commandbar.com https://*.i.posthog.com https://cdn.jsdelivr.net https://storage.googleapis.com https://unpkg.com; style-src 'self' 'unsafe-inline' https://*.commandbar.com https://cdn.jsdelivr.net https://*.command.ai https://unpkg.com; img-src 'self' https://*.command.ai data:; font-src 'self' data:; media-src 'self' https://*.command.ai; connect-src 'self' https://*.command.ai https://*.i.posthog.com https://*.commandbar.com; worker-src blob: 'self';"` |
| `BYTECHEF_SECURITY_REMEMBER_ME_KEY` | Remember Me key (sensitive). Generated on first start and kept in `~/.bytechef/remember-me-key` when unset. Set it explicitly across replicas, or a remember-me cookie signed by one is rejected by the others. | generated |
| `BYTECHEF_SECURITY_SOCIAL_LOGIN_ENABLED` | Enable social login | `false` |
| `BYTECHEF_SECURITY_SOCIAL_LOGIN_GOOGLE_CLIENT_ID` | Google OAuth2 client ID (sensitive) | - |
| `BYTECHEF_SECURITY_SOCIAL_LOGIN_GOOGLE_CLIENT_SECRET` | Google OAuth2 client secret (sensitive) | - |
| `BYTECHEF_SECURITY_SOCIAL_LOGIN_GITHUB_CLIENT_ID` | GitHub OAuth2 client ID (sensitive) | - |
| `BYTECHEF_SECURITY_SOCIAL_LOGIN_GITHUB_CLIENT_SECRET` | GitHub OAuth2 client secret (sensitive) | - |
| `BYTECHEF_SECURITY_SSO_ENABLED` | Enable Single Sign-On via an external identity provider (SAML 2.0 / OIDC). Enterprise Edition only; Community Edition supports local login and social login. Coming soon: the **Settings > Identity Providers** page that configures the identity providers is not generally available yet | `false` |
| `BYTECHEF_SECURITY_TWO_FACTOR_AUTHENTICATION_ENABLED` | Enable two-factor authentication | `false` |
| `BYTECHEF_SECURITY_TWO_FACTOR_AUTHENTICATION_LOCKOUT_DURATION` | How long two-factor verification stays locked after too many wrong codes in a row, for example `15m`. A number without a unit means minutes. The server does not start with an empty, zero or negative value while the lockout is on | `15m` |
| `BYTECHEF_SECURITY_TWO_FACTOR_AUTHENTICATION_MAX_FAILED_ATTEMPTS` | Wrong two-factor codes in a row that lock verification. `0` disables the lockout | `5` |
| `BYTECHEF_SECURITY_SYSTEM_USERNAME` | System administrator username | `system_admin` |
| `BYTECHEF_SECURITY_SYSTEM_PASSWORD` | System administrator password (sensitive) | - |

The system administrator account protects the `/actuator/**` endpoints that expose sensitive data. For example, `/actuator/env` returns all environment properties.

## Scheduler Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_SCHEDULER_PROVIDER` | Scheduler provider (AWS, JOBRUNR, QUARTZ) | `QUARTZ` |
| `BYTECHEF_SCHEDULER_JOBRUNR_DASHBOARD_ENABLED` | Start the JobRunr dashboard on coordinator nodes (provider `JOBRUNR` only) | `false` |
| `BYTECHEF_SCHEDULER_JOBRUNR_DASHBOARD_PORT` | Port of the JobRunr dashboard | `8000` |
| `BYTECHEF_SCHEDULER_JOBRUNR_DASHBOARD_USERNAME` | Username for basic authentication on the JobRunr dashboard. No authentication when empty | |
| `BYTECHEF_SCHEDULER_JOBRUNR_DASHBOARD_PASSWORD` | Password for basic authentication on the JobRunr dashboard | |
| `BYTECHEF_SCHEDULER_JOBRUNR_POLL_INTERVAL_IN_SECONDS` | How often JobRunr looks for due jobs, in seconds (minimum 5). A scheduled run starts at most this long after its moment | `15` |
| `BYTECHEF_SCHEDULER_QUARTZ_CLUSTERED` | Run Quartz in clustered mode. Required when more than one coordinator runs (EE) | `false` |
| `BYTECHEF_SCHEDULER_QUARTZ_CLUSTER_CHECKIN_INTERVAL` | How often a clustered Quartz scheduler checks in, in milliseconds | `15000` |

## Script Task Runner Configuration

Settings of the [task runners](/platform/automation/build/workflows/task-runners) that Script and Commands tasks run in. Every runner except GraalVM is disabled until enabled here.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_SCRIPT_RUNNERS_GRAALVM_ENABLED` | Enable the in-process GraalVM runner, which Script JavaScript and Python steps use when they name no runner | `true` |
| `BYTECHEF_SCRIPT_RUNNERS_PROCESS_ENABLED` | Enable the Process runner: tasks run as child processes on the server's host, as the server's OS user | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_DOCKER_ENABLED` | Enable the Docker runner: tasks run in single-use containers | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_DOCKER_PROPERTIES_HOST` | Docker API the Docker runner uses, such as `tcp://docker:2375`. Empty means `DOCKER_HOST`, else the local socket | - |
| `BYTECHEF_SCRIPT_RUNNERS_KUBERNETES_ENABLED` | Enable the Kubernetes runner (Enterprise): tasks run as pods on the cluster their `kubernetes` connection names | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_AWSBATCH_ENABLED` | Enable the AWS Batch runner (Enterprise): tasks run as Batch jobs in the account their `aws` connection names. Write the type without its dash; `AWS_BATCH` is ignored | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_AZUREBATCH_ENABLED` | Enable the Azure Batch runner (Enterprise): tasks run as Batch jobs in the account their `azure` connection names. Write the type without its dash | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_GOOGLEBATCH_ENABLED` | Enable the Google Batch runner (Enterprise): tasks run as Google Batch jobs in the project their `googleCloud` connection names. Write the type without its dash | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_GOOGLECLOUDRUN_ENABLED` | Enable the Google Cloud Run runner (Enterprise): tasks run as Cloud Run jobs in the project their `googleCloud` connection names. Write the type without its dashes | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_AWSEC2_ENABLED` | Enable the AWS EC2 runner (Enterprise): tasks run on EC2 instances in the account their `aws` connection names. Write the type without its dashes | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_AWSLAMBDAMICROVM_ENABLED` | Enable the AWS Lambda MicroVM runner (Enterprise): tasks run on Lambda MicroVMs in the account their `aws` connection names. Write the type without its dashes | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_AZUREVIRTUALMACHINE_ENABLED` | Enable the Azure Virtual Machine runner (Enterprise): tasks run on virtual machines in the subscription their `azure` connection names. Write the type without its dashes | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_GOOGLECOMPUTEENGINE_ENABLED` | Enable the Google Compute Engine runner (Enterprise): tasks run on virtual machines in the project their `googleCloud` connection names. Write the type without its dashes | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_HUAWEICCI_ENABLED` | Enable the Huawei Cloud Container Instance runner (Enterprise): tasks run on Cloud Container Instance pods in the project their `huaweiCloud` connection names. Write the type without its dashes | `false` |
| `BYTECHEF_SCRIPT_TRUSTED_ENABLED` | Offer the GraalVM runner's Trusted mode, which runs scripts with full host access and no resource limits. Disabled by default; enable it only on a trusted single-tenant installation | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_DOCKER_PROPERTIES_ALLOW_TASK_HOST` | Let a Docker task name its own Docker API | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_DOCKER_PROPERTIES_ALLOW_VOLUME_MOUNTS` | Let a Docker task bind-mount host paths | `false` |
| `BYTECHEF_SCRIPT_RUNNERS_<TYPE>_PROPERTIES_MAX_WAIT` | Per-runner override of `runner-limits.max-wait`, as an ISO-8601 duration | - |
| `BYTECHEF_SCRIPT_RUNNERS_<TYPE>_PROPERTIES_MAX_LOG_BYTES` | Per-runner override of `runner-limits.max-log-bytes` | - |
| `BYTECHEF_SCRIPT_RUNNERS_<TYPE>_PROPERTIES_MAX_TRANSFER_BYTES` | Per-runner override of `runner-limits.max-transfer-bytes` | - |
| `BYTECHEF_SCRIPT_INJECT_CONNECTIONS` | Deliver a task's connections to the Process, Docker, Kubernetes and cloud runners in `connections.json` and mask their values in the output. `true` in the shipped `application-bytechef.yml`; without that file the default is `false` | `true` |
| `BYTECHEF_SCRIPT_RUNNER_LIMITS_MAX_WAIT` | Longest a worker waits on one Docker, Kubernetes or cloud execution; caps the task's timeout | `PT1H` |
| `BYTECHEF_SCRIPT_RUNNER_LIMITS_MAX_LOG_BYTES` | Bytes of each of stdout and stderr a Docker, Kubernetes or cloud result keeps | `1MB` |
| `BYTECHEF_SCRIPT_RUNNER_LIMITS_MAX_TRANSFER_BYTES` | Bytes that may move in or out of one Docker, Kubernetes or cloud execution | `512MB` |

When a runner is configured both in a YAML file and through environment variables, the two are merged and the environment variable wins.

## Session Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_SESSION_STORE` | HTTP session store (MEMORY, REDIS (EE), JDBC (EE)). REDIS and JDBC share sessions between coordinators | `MEMORY` |

## Sign Up Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_SIGN_UP_ACTIVATION_REQUIRED` | Require account activation | `false` |
| `BYTECHEF_SIGN_UP_ENABLED` | Enable sign up | `true` |

## Tenant Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_TENANT_MODE` | Tenant mode (MULTI, SINGLE) | `SINGLE` |

## Upgrade Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_UPGRADE_ENABLED` | Run database upgrades (Liquibase migrations) at startup. Disable on read-only replicas or when only a designated instance should apply schema changes in a multi-instance deployment. | `true` |

## User Guiding Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_USER_GUIDING_ENABLED` | Enable or disable user guiding (in-application tutorials). `false` in the base configuration; the `prod` profile used by the published container image sets it to `true`. | `true` in the published image |
| `BYTECHEF_USER_GUIDING_CONTAINER_ID` | Container ID for the UserGuiding SDK | `38U111210PF6ID` |

## Webhook Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WEBHOOK_ENABLED` | Serve the public webhook endpoints (`/webhooks`, `/callback`, `/approvals`, `/job/resume`, `/file-entries/{id}/content`) on this node | `true` |
| `BYTECHEF_WEBHOOK_URL` | Webhook URL template | `BYTECHEF_PUBLIC_URL/webhooks/{id}` |

## Webhook Delivery Configuration

Outbound webhook calls: job status and task started webhooks, notification webhooks, Slack notifications
and trigger subscription events.

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WEBHOOK_DELIVERY_ALLOWED_PRIVATE_HOSTS` | Comma-separated hosts that job status, task started and notification webhook, Slack and trigger subscription URLs may use even when they resolve to a private or loopback address (host names, ignoring case, `*.corp.local` wildcards or `10.0.0.0/8` ranges). When empty, every private address is blocked. The former name `BYTECHEF_WEBHOOK_DELIVERY_ALLOWED_HOSTS` still works | - |
| `BYTECHEF_WEBHOOK_DELIVERY_CONCURRENCY_LIMIT` | Outbound webhook POSTs in flight at once across all endpoints. Each endpoint receives one delivery at a time | `10` |
| `BYTECHEF_WEBHOOK_DELIVERY_MAX_PENDING_DELIVERIES` | Deliveries to one endpoint that may wait or run at the same time. Further deliveries are dropped and logged | `1000` |

## Observability Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_OBSERVABILITY_LOGGING_ENABLED` | Enable or disable OTel logging | `false` |
| `BYTECHEF_OBSERVABILITY_LOGGING_ENDPOINT` | OTel logging endpoint URL | `http://localhost:4318/v1/logs` |
| `BYTECHEF_OBSERVABILITY_LOGGING_AWS_ENABLED` | Sign OTel log export requests with AWS Signature Version 4 for the CloudWatch OTLP endpoint (`https://logs.<region>.amazonaws.com/v1/logs`). Credentials come from the AWS SDK default provider chain. See [Observability](/platform/use-bytechef/self-hosted/management/observability#aws-cloudwatch-direct-otlp). | `false` |
| `BYTECHEF_OBSERVABILITY_LOGGING_AWS_LOG_GROUP` | Existing CloudWatch log group the logs are written to, sent as the `x-aws-log-group` header. Required when signing is enabled unless the header is set through `management.opentelemetry.logging.export.otlp.headers`. | - |
| `BYTECHEF_OBSERVABILITY_LOGGING_AWS_LOG_STREAM` | Existing CloudWatch log stream the logs are written to, sent as the `x-aws-log-stream` header. Required when signing is enabled unless the header is set through `management.opentelemetry.logging.export.otlp.headers`. | - |
| `BYTECHEF_OBSERVABILITY_LOGGING_AWS_REGION` | AWS region used in the signature scope. Derived from a `logs.<region>.amazonaws.com` endpoint host when unset; required for any other host. | - (derived) |
| `BYTECHEF_OBSERVABILITY_LOGGING_AWS_SERVICE` | AWS service name used in the signature scope | `logs` |
| `BYTECHEF_OBSERVABILITY_METRICS_ENABLED` | Enable or disable OTel metrics | `false` |
| `BYTECHEF_OBSERVABILITY_METRICS_ENDPOINT` | OTel metrics endpoint URL | `http://localhost:4318/v1/metrics` |
| `BYTECHEF_OBSERVABILITY_TRACING_ENABLED` | Enable or disable OTel tracing | `false` |
| `BYTECHEF_OBSERVABILITY_TRACING_ENDPOINT` | OTel tracing endpoint URL | `http://localhost:4318/v1/traces` |

## Worker Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKER_ENABLED` | Enable or disable the worker | `true` |
| `BYTECHEF_WORKER_TASK_DEFAULT_TIMEOUT` | Default timeout for task execution in milliseconds. Unset falls back to the built-in 24-hour ceiling; a task's own `timeout` parameter overrides both. | - (24 hours) |
| `BYTECHEF_WORKER_TASK_SUBSCRIPTIONS_DEFAULT` | Number of concurrent consumers for the `default` worker queue, and the cap on concurrent task execution process-wide. On a single-node deployment this is simply "max concurrent workflow tasks" | `10` |
| `BYTECHEF_WORKER_TASK_SYNC_CONCURRENCY_LIMIT` | Concurrent executions allowed in the synchronous, interactive lane - the API Platform sync request path and the workflow editor's Test button. Kept separate from the queue above so a burst of scheduled runs cannot leave an interactive caller waiting | `5` |
| `BYTECHEF_WORKER_TASK_SUBSCRIPTIONS_<QUEUE_NAME>` | Number of concurrent consumers for an additional worker queue (e.g., `captions` for tasks routed via `node: captions`). The queue must be created before tasks can be routed to it; ByteChef creates the queue automatically when the worker bootstraps if it doesn't already exist. | - |

## Workflow Configuration

### AI Agent Sub-Workflows

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKFLOW_EXECUTION_AGENT_MAX_SUBFLOW_DEPTH` | How deep sub-workflows may nest below a run whose AI agent calls a sub-workflow tool. Plain Subflow steps count toward the same depth. A call past the limit is not started; the agent gets an error back instead, so an agent that calls an agent that calls the first one again cannot loop forever. Must be at least `1` | `10` |
| `BYTECHEF_WORKFLOW_EXECUTION_AGENT_MAX_PARALLEL_AGENT_SUBFLOWS` | How many sub-workflow tool calls of one model round an AI agent runs in parallel. `1` runs them one at a time. Set it to 1 until every node runs this version. An older node either answers every call of a batch of 2 or more with a lost-request error or fails the agent step, because an old worker cannot read a suspension with several pending calls. Values below 1 are treated as 1. | `10` |

### Code Workflow

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKFLOW_CODE_WORKFLOW_JAVA_ENABLED` | Enable Java (jar) code workflows, which run on the server JVM with full host access and no sandbox. Disabled by default; enable it only on a trusted single-tenant installation. When disabled, Java code workflow uploads are rejected and Java code workflows that are already stored are not loaded, so their runs fail; other languages (JavaScript, Python) continue to work. | `false` |

### Expression Functions

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKFLOW_CONFIG_ALLOWED_PREFIXES` | Comma-separated property-name prefixes that the `config()` expression function may read, for example `app.`. When empty, `config()` cannot read any property | - |

### Output Storage

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKFLOW_OUTPUT_STORAGE_PROVIDER` | Output storage provider (AWS, FILESYSTEM, JDBC) | `JDBC` |

### Test Output

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKFLOW_TEST_OUTPUT_MAX_SAMPLE_ITEMS` | Maximum number of items kept from each list in an output saved by **Test Action** in the workflow editor | `100` |

### Repository Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKFLOW_REPOSITORY_CLASSPATH_ENABLED` | Enable classpath repository | `false` |
| `BYTECHEF_WORKFLOW_REPOSITORY_CLASSPATH_LOCATION_PATTERN` | Classpath location pattern | - |
| `BYTECHEF_WORKFLOW_REPOSITORY_FILESYSTEM_ENABLED` | Enable filesystem repository | `false` |
| `BYTECHEF_WORKFLOW_REPOSITORY_FILESYSTEM_LOCATION_PATTERN` | Filesystem location pattern | - |
| `BYTECHEF_WORKFLOW_REPOSITORY_GIT_ENABLED` | Enable Git repository | `false` |
| `BYTECHEF_WORKFLOW_REPOSITORY_GIT_URL` | Git repository URL | - |
| `BYTECHEF_WORKFLOW_REPOSITORY_GIT_BRANCH` | Git repository branch | - |
| `BYTECHEF_WORKFLOW_REPOSITORY_GIT_USERNAME` | Git username (sensitive) | - |
| `BYTECHEF_WORKFLOW_REPOSITORY_GIT_PASSWORD` | Git password (sensitive) | - |
| `BYTECHEF_WORKFLOW_REPOSITORY_GIT_SEARCH_PATHS` | Comma-separated paths within the repository to search for workflows | - |
| `BYTECHEF_WORKFLOW_REPOSITORY_JDBC_ENABLED` | Enable JDBC repository | `true` |

## Workflow Templates Configuration

| Environment Variable | Description | Default Value |
|---|---|---|
| `BYTECHEF_WORKFLOW_TEMPLATES_ENABLED` | Offer the prebuilt project and workflow templates. When disabled, ByteChef sends no template requests and hides the template pages and the **From Template** actions. Templates shared from your own projects keep working | `true` |
