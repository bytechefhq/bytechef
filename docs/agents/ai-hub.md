# AI Hub

The AI Hub is the full-page agent chat at `/automation/ai-hub` (EE). It manages projects, workflows and
deployments through chat. This describes the code on this line.

Modules: `server/ee/libs/ai/ai-hub/{ai-hub-api,ai-hub-service,ai-hub-rest,ai-hub-graphql}`. Client:
`client/src/ee/pages/automation/ai-hub/`.

## Gate

Every hub bean is `@ConditionalOnAiHub`, which is `bytechef.ai.hub.enabled` AND `bytechef.ai.copilot.enabled`; both
default to `true` in `application-bytechef.yml`. The
one exception is the `AiHubJdbcRepositoryConfiguration` auto-configuration, which only enables the hub's Spring Data
JDBC repositories. The
sub-agent tools (`buildWorkflow`, `importWorkflow`, `authorSkill`, `debugWorkflowExecution`) come from the Copilot's
agent tool catalog, so `AiHubConfiguration` (`requireAgentToolCallbacks`) fails startup if BUILD gets none. Turn dispatch is also
`@ConditionalOnEEVersion` and `@ConditionalOnCoordinator`.

`info.ai.hub.enabled` in `application.yml` mirrors only `bytechef.ai.hub.enabled`; the client applies the same AND
when it loads application info (`useApplicationInfoStore`), so the nav entry, the redirect and Settings stay hidden
while the Copilot is off.

The flags say nothing about AI providers. When no `aiProviderCatalog` entry is `enabled`, `AiHubHomePanel` and the
Copilot panel show `NoAiProvidersEmptyState` instead of the composer: admins get a button to the AI Providers
settings, other users a note to ask an administrator.

## Default page

`loadAutomationIndexRedirect` in `client/src/routes.tsx` sends `/automation` to `ai-hub` when the edition is EE and
`ai.hub.enabled`, otherwise to `projects`. The nav entry is filtered the same way in
`client/src/shared/navigation/automationNavigation.ts`. The AI Hub settings page lives at `ai/hub`, with
the tabs `memories` (the default), `tools` and `tool-approvals` (`AiHubSettings`).

## Long-term memory

Both agents get the Auto Memory tools (`MemoryView`, `MemoryCreate`, ...) per request from
`AiHubMemoryToolCallbackProvider`, over the same `AiAutoMemoryService` store that deployed agents use. The owner is the
signed-in user (`AiAutoMemoryPrincipalType.USER`) in the chat's workspace and environment, built only from the
server-verified state keys; without all three the agent gets neither the tools nor `prompt_ai_hub_memory.txt`. The
tools are offered in Ask mode too, since they change only the user's own memories, and they do not go through the
approval gate.

`AiHubMemories` on the Hub settings page lists the user's memories. The Agents settings page then lists only those of
project deployments (`useOwnedAiAutoMemories`).

## Switched-off tools

Every component tool is on by default. A user turns a component or one of its tools off on the Tools tab, for their own
chats in that workspace: `AiHubDisabledTool` (table `ai_hub_disabled_tool`) stores one row per switched-off component
(`tool_name` null) or tool (the cluster element name). Turning a component back on keeps the tools that were off.

The **Tools** entry of the composer's `+` menu (`ChatToolsBranch`) turns a component off for one chat. Those rows carry
the chat's `thread_id`; the Tools tab's rows have it null. The client knows the thread id before the first message, so
the switch works on a chat that has no `ai_hub_chat` row yet. A chat can only narrow: both kinds of rows apply, so a
component that is off on the Tools tab stays off in every chat. `AiHubChatDeletedEvent` deletes a chat's rows.

`AiHubDisabledToolPolicy` reads the rows and they apply in three places:
- `PinnedToolSearchToolCallingAdvisor` reads them once per run, leaves those tools out of the callable catalog and swaps
  in a search over `CatalogToolIndex.withoutTools`, so the model does not find them.
- `AiHubDisabledToolCallback` wraps every component tool outside the approval gate and reads the rows again per call, so
  a tool turned off during a run is refused before an approval is requested.
- `AiHubToolApprovalFacadeImpl` wraps the tool it runs for an approval, so approving a tool turned off meanwhile does
  not run it.

Built-in workspace tools cannot be switched off. The client lists only components with a connection in the current
environment (`useConnectedToolComponents`); the server stores no component list.

## Chats and artifacts

`AiHubChat` (table `ai_hub_chat`) is owner-only; chat-level facade methods check `isResourceOwner(#id, 'AiHubChat')`.
History is not stored on the chat: `AiHubSessionMemory` keeps the session events keyed by the chat's `threadId`.
Chats are managed over GraphQL (`AiHubChatGraphQlController`, `ai-hub-chat.graphqls`).

Artifacts (`AiHubChatArtifact`, shown in `AiHubArtifactsCard`) are written by `AiHubChatArtifactRecorderImpl`,
the AI Hub implementation of `ToolArtifactRecorder`. `buildWorkflow` and `importWorkflow` call it when they persist
a workflow (a no-op outside an AI Hub conversation), and `OpenWorkflowTabToolCallback` calls it when it opens one.
Each artifact row has a type (what it is, `WORKFLOW` here) and an action (`CREATED`, `UPDATED` or `REFERENCED`).
A chat holds one row per type and id: a later record updates it, and an agent write turns a `REFERENCED` row into
the agent's action. Any row can be removed from the card; that removes only the list entry, never the resource.
The client records a reference through `useRecordReferencedArtifacts` when a turn is sent with a tab in its context.
A `FILE` and a `BINARY_FILE` with the same id are one row.

Workflow executions, projects, project deployments, API collections, API connectors, agent rules (`componentRule`), A2A
servers, MCP servers, data syncs, knowledge bases and files share one path. `OpenResourceTabToolCallbacksFactory` creates their open-tab tools (each reads the resource
through the facade of its domain and refuses one of another workspace; `getProjectDeployment` and `getApiCollection`
have no `@PreAuthorize`, so for those two the workspace comparison in the factory is the whole check), and
`AI_HUB_RESOURCES` in the client holds one entry per kind: icon, label, artifact types, open tool, the tools that change
it and the queries to refresh. A new kind is an entry there, a viewer in `RESOURCE_VIEWERS`, a query in
`useAiHubResourcePickerItems` and a tool in the factory. For MCP servers the hub has a read tool only
(`listMcpServers`). The picker leaves out files and knowledge bases when their feature
is turned off.

`PICKER_KINDS` adds the kinds that have a tab type of their own (code workflows, custom components, data tables) to those
kinds for the menu, and `openPickedResource` opens the tab for a picked one. `useAvailablePickerKinds` decides what the
menu and its search offer: agent rules, API connectors, code workflows and custom components need the admin authority, as
their pages or detail queries do. `openApiConnectorTab` checks that authority in the factory because the connector
reads have no `@PreAuthorize`; `openComponentRuleTab` relies on the guard of `ComponentRuleFacade`. A search in the root
menu shows only sections with a match, plus the error of a section that failed to load.

Projects, workflows and code workflows can be opened only in Development, as on the Projects page; in Staging and
Production the picker offers deployments instead, and only there (`useAvailablePickerKinds` for the kinds,
`ResourcePickerMenu` for its own Workflows entry). In Development a deployment is reached through its project's tab, and
`openProjectDeploymentTab` still opens one, because the assistant can deploy to another environment from there. `DevelopmentTabUtils` applies the same rule to `openProjectTab` and `openWorkflowTab`, whose refusal names
`openProjectDeploymentTab`. Links to workflows already listed in a chat stay clickable in every environment.
The project and deployment tabs render `ProjectRow` and `DeploymentRow` of the list pages. A workflow, agent or data sync
clicked in a project tab opens its own tab through `onWorkflowOpen`, `onAgentOpen` and `onDataSyncOpen`.

Text typed into a file tab is kept in `useSourceDraftStore` under `getAssetFileDraftKey`, like the code workflow and custom
component editors, so closing the panel or switching chats does not lose it and closing the tab asks first. When the saved
file changes under a draft, the draft stays and `AssetFileDetail` says so. An approved tool call runs inside
`resolveAiHubToolApproval`, not in a turn, so `AiHubRuntimeProvider` refreshes the panels from that answer as well as from
tool results.

## Tool sets and the three doors

`AiHubConfiguration` builds two `AiHubSpringAIAgent` beans, `ai_hub_ask` and `ai_hub_build`. Their tools come
from the `AgentToolCallbackContributor` beans for the scopes `AI_HUB_ASK` and `AI_HUB` (never a sweep of every
`ToolCallback` bean), plus the hub's own tab and chat tools. ASK is read only: `ReadProjectTools`,
`ReadProjectWorkflowTools`, `WorkflowExecutionTools`, deployment reads, knowledge base reads, the task dispatcher
lookups (`TaskDispatcherTools`), read pickers, `openWorkflowTab`, `openWorkflowChatTab` and the resource open-tab tools.
BUILD adds `ProjectTools`, `ProjectWorkflowLifecycleTools` without `updateWorkflow`, deployment writes, knowledge base
writes, write pickers, the workflow chat tools `listChatWorkflows` and `createWorkflowChat`, and the catalog's sub-agent
tools for scope `AI_HUB`, such as `buildWorkflow`, `importWorkflow`, `authorSkill` and `debugWorkflowExecution`.
Both modes also get, per turn, the Brave and Firecrawl tools of the web search providers enabled for the verified
environment (`WebSearchToolCallbackProvider` through `additionalToolCallbacks`). They are read only, skip the
approval gate and are not pinned, so an approval never resumes one.
`WorkflowExecutionTools` (`listWorkflowExecutions`, `getWorkflowExecution`) and three `ComponentTools` lookups
(`getAction`, `getTrigger`, `getClusterElement`, filtered by `COMPONENT_DEFINITION_TOOL_NAMES`) are in both modes
so the hub can explain a failed run against the task's definition. `checkWorkflow` (exposed by
`ReadProjectWorkflowTools` and `ProjectWorkflowLifecycleTools`, implemented in `ProjectWorkflowTools`) runs the
Copilot's `PersistedWorkflowChecker` (the editor's validation) on a saved workflow after the same `WORKFLOW_VIEW`
check as `getWorkflow`. The prompts require it before calling a workflow ready.
`SearchDocsTools.searchDocs` (`platform-ai-tool`, contributed by `SearchDocsAgentToolCallbackContributorConfiguration`)
queries the Copilot's docs index (`copilotPgVectorStore`, `category == 'docs'`, top 4) in both modes, only when the agent asks for it, instead of a `QuestionAnswerAdvisor` that would add docs to every turn.
It fails with a message when the verified environment has no default embedding model.
`ReportProblemTools.reportProblem` (`platform-ai-tool`, offered by `ReportProblemToolCallbackProvider` when
`docs.report-bug-url` is a `https://github.com/<owner>/<repository>/issues` address) drafts a bug report in both modes.
It sends nothing. `ProblemReportRedactor` removes values that look like keys, emails, addresses and ids, but it cannot
recognize private names, and it does not see edits made in the card. The chat shows the draft as an editable card, and
the user files it as a public GitHub issue from their own account. Copilot runs get it through
`CopilotSpringAIAgent.additionalToolCallbacks`, only when the run has a platform user and the agent has tools of its
own, so connected users never do. The management MCP server returns a link instead of a card. The thumbs are shown only
with analytics on. A thumbs down on the last answer offers "Report a problem", except in a workflow chat, which no
assistant answers.
BUILD's `debugWorkflowExecution` diagnoses a past run and fixes the workflow; skills are written only through
`authorSkill`.
A turn needs the workspace scope `AI_HUB_VIEW` for ASK and `AI_HUB_BUILD` for BUILD. The checks run in
`@PreAuthorize` on the facade methods: `hasPermission` on the `Workspace`, `AiHubChat` or `AiHubChatThread` target,
plus `isResourceOwner` for a chat. The controllers carry no security checks. Workspace and thread gates also require
`isPlatformUser()`, so an Embedded connected user can't start or attach to a turn.
A workflow chat's turn needs `WORKFLOW_VIEW` in place of the mode scope, and attaching to it needs `WORKFLOW_VIEW`
too; `AiHubTurnSecurity` picks the scope from the thread.

The hub depends on automation only through `-api` modules and on no Embedded module. Chat workflows come from
`ProjectDeploymentFacade`; workflow visibility and artifact workflow existence come from `ProjectWorkflowFacade` and
`ProjectWorkflowService` (`automation-configuration-api`); the sub-agent workspace wrapper comes from
`WorkspaceScopedToolCallbackFactory` (`ai-tool-api`).

Parity contract: no door injects raw `ProjectWorkflowTools`; `WorkflowContentSinglePathTest` in `server-app`
enforces it for the management MCP server, its contributors and `AiHubConfiguration`. The Hub writes workflow content
only through `buildWorkflow` / `importWorkflow`: its `createProjectWorkflow` creates an empty workflow and it gets no
`updateWorkflow`. The management MCP server also offers the same specialists, and lets a coding agent author directly
through `createProjectWorkflow` with a `definition` (`ProjectWorkflowMcpTools`) and `updateWorkflow`; both go
through `ProjectWorkflowTools`' validating save, so a definition with errors is never stored.

Workflow chats: `AiHubChatFacadeImpl.startTurn` sends a turn on a `WORKFLOW_CHAT` chat to `WebhookBridgeAgent`, which
runs the chat's workflow through its webhook trigger instead of an LLM; every other turn goes to the LLM agent. A
workflow chat turn needs the `WORKFLOW_VIEW` workspace scope in place of the mode scope, and creating one through
GraphQL or `createWorkflowChat` also requires `ProjectDeploymentFacade.findWorkspaceChatWorkflow` to find the
workflow. The workflow sees the conversation id `workflow-chat:<threadId>`: its own chat memory keys on that id, which
differs from the thread id the hub session uses because both can live in the same session store. The memory of an AI
Agent adds its own scope in front: `<agentUuid>:<environmentId>:<live|test>:<conversationId>`. BUILD finds chat
workflows with `listChatWorkflows`, creates a chat with `createWorkflowChat`, and opens it with `openWorkflowChatTab`.

Workflow chat approvals: an `approval_request` event of the run becomes a card in the chat and marks the chat paused.
`WorkflowChatHistory` keeps the request, and later its decision, as tool call and result pairs
(`requestWorkflowApproval`, `decideWorkflowApproval`) in the hub session, so `useSwitchChat` restores the card, open or
decided. The resume link stays on the server: the card sends only the `resumeId`, and the
`decideAiHubWorkflowChatApproval` mutation looks the link up in the chat's own history. It needs `WORKFLOW_VIEW` and
ownership of the chat, is refused while a turn runs, and waits up to 15 seconds for the resume endpoint to refuse the
decision before it returns the run id, to which the client attaches for the answer. The component rules on reviewers
apply unchanged. An approval decided anywhere else (Slack, the inbox, the form) does not bring the answer into the
chat; its card stays open and says so when it is used.

## Tool search

A turn does not get every tool. `PinnedToolSearchToolCallingAdvisor` keeps the tools that are on the prompt before any
search (the pinned tools) and adds a tool search over a pgvector index. ASK searches its catalog tools and the read-only
component tools (TOOLS cluster elements); BUILD also searches the write component tools.

`ToolSearchCatalogFeeder` fills the index with the ASK and BUILD catalog tools and every TOOLS cluster element, most of
them component tools. It stores a hash per index session in `ai_hub_tool_search_catalog_meta`, so a restart with the same
catalog and embedding model embeds nothing, and a retry embeds only the sessions whose hash still differs. Each
session's summaries go to `PgVectorStore` in one `add`. The `TokenCountBatchingStrategy` bean (pgvector-config) splits
them into embedding requests of at most 8,191 tokens less a 10% reserve, so with Ollama each request is one
`/api/embed` call carrying the texts as an array. Stale rows are removed by the feeder's own `DELETE` on the session id:
after a restart `VectorToolIndex.clearIndex` knows no ids.

`ToolSearchCatalogWarmup` fills the index once per process. It starts when the application is ready
(`ApplicationReadyEvent`): a virtual thread hands the work to `workerExecutor`, so neither the starting thread nor a
turn waits for a worker permit, and the run holds one permit while it lasts. The log shows "Tool search catalog
indexing started" and "Tool search catalog indexing finished in N ms", plus a warning when a run takes longer than 15
minutes. A turn only calls `isReady()`, which never waits. A catalog change is picked up at the next start.

A turn gets no tool search, only the ASK or BUILD catalog tools directly and no component tools, while the index is
not ready, while its environment has no active embedding provider for the search query, or when the tool search setup
fails. A request that needs a component tool cannot be done then. If filling the index fails, the first turn at least
1 minute later starts it again in the background, and the wait doubles after each failure up to 1 hour.

The Copilot's docs index (`CopilotVectorStoreLoaderConfiguration`) is filled the same way, off the starting thread, on
`ApplicationStartedEvent`. With the Docker Compose files the embeddings run on Ollama `nomic-embed-text`
(`OLLAMA_EMBEDDING_MODEL`) on the CPU, so after a catalog change the component tools come only once the indexing
finishes, and how long that takes depends on the Ollama host.

## Model resolution

The Hub does not resolve models itself. `AiHubChatClientResolver` (a concrete bean, not an
`OverrideChatClientResolver`, so the Copilot's single-bean lookup is not broken) maps the run state onto Copilot state
and delegates to the Copilot's `OverrideChatClientResolver` (EE: `CopilotChatClientResolver`). Specialists resolve through
`SubAgentChatModelResolver`.

Remembered model rule (client, `buildStateToSend` in `AiHubRuntimeProvider.tsx`): send the chat's own selection when
both provider and model are set; otherwise the workspace's remembered model, only while the provider catalog still
offers it (`resolveRememberedModel` forgets a stale one). With no selection the environment default applies.

Run errors are coded. `AgentRunErrorCode` (`NO_AI_PROVIDER`, `SELECTED_MODEL_UNAVAILABLE`,
`MODEL_SELECTION_INCOMPLETE`) is defined in `ai-agent-api`; `AiHubSpringAIAgent.runErrorCode` maps the thrown
cause onto it and the code rides the RUN_ERROR event. The client maps only `NO_AI_PROVIDER` to a dedicated message
(`toRunErrorData.ts`, `RunErrorMessage.tsx`).

## The wrap site and the approval gate

Every tool callback is wrapped in one place, `AiHubSpringAIAgent.Builder.build()`, via
`AiHubToolCallbackWrappers.wrap`: `NonEmptyToolCallback` innermost, then `AiHubApprovalGate`
(`AiHubApprovalGateToolCallback`), then `RehydrateContextToolCallback` outermost. `wrap` is idempotent, so a second
registration does not nest the gate.

Rules (`AiHubToolApprovalPolicy.Decision.isGated`):
- Gated by default: the tools their contributor marks as approval-required, the destructive tools (`deleteProject`,
  `deleteWorkflow`, `deleteProjectDeployment`, `rollbackProjectDeployment`, `promoteWorkflow`) and the go-live tools
  (`publishProject`, `createProjectDeployment`, `updateProjectDeployment`, `updateProjectDeploymentWorkflow`,
  `toggleProjectDeployment`), plus the
  prefixes `delete`, `drop`, `rollback`, `promote` followed by an uppercase letter.
- A workspace rule (`AiHubToolApprovalRule`, mode `REQUIRE` or `EXEMPT`) adds to or lifts that. `EXEMPT` always wins.
- If the rule lookup fails, the call fails; there is no fallback to the built-in defaults.
- The `buildWorkflow` / `importWorkflow` sub-agents never see a tool gated by default or by the workspace's
  `REQUIRE` rules: the hub decorates their chat client with `AiHubGatedToolFilterAdvisor`, so gated calls stay on the
  hub's own gated tools. An `EXEMPT` rule lifts a default for the hub's own calls only, never for a sub-agent. The
  Copilot's use of the same sub-agents is unchanged.

A gated call creates a `PENDING` `AiHubToolApproval` and returns a `tool-approval-request` envelope instead of
running; a second gated call while one is pending gets a `deferred` result; a persistence failure returns a refusal
and the tool does not run. A gated call whose chat no longer exists, is in `DELETED` status or is being deleted
(retired thread) is refused without recording an approval. Approvals expire 24 hours after they are created
(`isExpired`). A resolve after the deadline and a new turn both expire an overdue approval themselves, so the hourly
`AiHubToolApprovalExpiryJob` is only housekeeping for chats nobody returns to: under a ShedLock lock and once per
tenant it marks overdue `PENDING` approvals `EXPIRED`. A partial index on `expires_at` over `PENDING` rows keeps that
per-tenant query to the pending approvals.

Binding: `AiHubTurnEndingToolResultAdvisor` calls `AiHubApprovalGate.recordToolCallId`, so the approval holds the
model's tool call id. `AiHubToolApprovalFacadeImpl.resolve` re-checks `AiHubChatService.containsActiveToolCall`
against that id; a dropped call marks the approval `SUPERSEDED` and answers 409. Approving runs the mode agent's unwrapped
callback (`AiHubSpringAIAgent.getUnwrappedToolCallbacks`) and starts a continuation run (`AiHubContinuationStarter`). When another run holds the
thread, the continuation is queued on that run and starts on the worker executor once the run ends
(`InFlightAiHubRunRegistry.runWhenReleased`). The resolution still returns the continuation's `runId`, and the
registry marks it pending until it starts, so the client attaches by that id and waits for it. Stopping the holding
run therefore starts the queued continuation.
The queue is in memory and best effort: a queued continuation is lost on restart and when the holding run never
reports that it stopped (a stall past the drain timeout or the entry TTL), and deleting the chat discards it.

Superseding: a new turn (`AiHubApiController.chat`), a truncation (edit or reload) and Stop
(`cancelAiHubRun`, for approvals with no recorded call id) each supersede pending approvals. A new turn marks a
pending approval that is past its deadline `EXPIRED` instead (`AiHubToolApprovalService.closePending`).

Undecided notice: when an approval ends without a decision (superseded or expired), the model's history still holds
the gated call's awaiting-approval result. `AiHubChatService.appendToolApprovalNotice` therefore appends a user
message in the continuation format (`[tool-approval #<id> superseded]` or `[tool-approval #<id> expired]`, built by
`AiHubToolApprovalMessages`) that says the tool did not run. It is appended only while the call is still in the active
history, so a truncation or a Stop that dropped the call adds nothing. On a new turn the notice lands before the
user's message. The thread shows it as a status line. The notice is best effort: a failure is logged and the turn
goes ahead.

Turn-ending results: the same advisor stores the results of the step that ended the turn (the card's own call and
every tool that ran beside it) as an active TOOL event, so the thread shows the card after a reload and the next
prompt holds each call with its result. The outcome of an approval follows as a user message. Chats from before this
rule hold such results as archived events tagged `aiHubDisplayOnly`: the thread still shows them, the prompt does
not, and readers of archived events must skip them (`AiHubTurnEndingToolResultAdvisor.isDisplayOnly`).

## Edit and reload

Every user message keeps the client's AG-UI message id (`stores/messageId.ts`) as its session row id.
`truncateAiHubChatMessages(messageId, keepMessage)` drops everything after that message (and the message itself for
an edit), then supersedes approvals whose calls it dropped; an already dropped id is a 409.
Client: `useTruncateChatMessages`.

## Stop and in-flight turns

`InFlightAiHubRunRegistry` is the one-turn-per-chat gate and the replay buffer behind
`GET /internal/ai/chat/ai_hub/{threadId}/attach`. Stop calls `cancel(threadId, runId)`: the run's sink completes and
`RunStopAdvisor` ends the model stream with `takeUntilOther(stopRequested)`. The cancelled run still holds the thread
(draining guard, `holdsThread`) until its agent reports it stopped or `DRAIN_TIMEOUT` (2 minutes) passes, so a new
turn or a truncation never overlaps a stopped run that is still writing. The runId is tombstoned so a Stop that beats
the turn's POST still stops it, and a Stop with a runId cancels only the registered run with that id, so a delayed
Stop never ends the next turn. A Stop without a runId cancels whatever run holds the thread.

Across servers the registry keeps its gate in six shared caches (`AiHubCacheConfiguration`), which live in Redis
when `bytechef.cache.provider=redis` and in each server's Caffeine otherwise. A turn leases its thread with
`putIfAbsent` (`LEASE_TTL`, 60 seconds), and the holding server refreshes the lease every `HEARTBEAT_INTERVAL` (20
seconds), so a crashed server frees its chats within a minute. A Stop, a retire or a deferred continuation that
reaches another server goes through the caches too: the Stop and the retire write a stop flag the holding server
checks every second, and the continuation waits there until the lease is released.

The event stream stays on the server that runs the turn. An attach (`InFlightAiHubRunRegistry.attach`) takes the
optional `runId` the client knows and answers in one of three ways:

- Events: the run is registered on this server, so its buffer is replayed and then streamed live. With a `runId`, only
  the run with that id counts, so a finished earlier run in the local buffer is never replayed in its place.
- Held elsewhere: another server holds the lease, or the `runId` is pending (a deferred continuation that has not
  started). The stream sends the CUSTOM event `ai-hub-run-held-elsewhere` and completes. The client tries again every
  1.5 seconds for up to 30 minutes, and when the attach then finds nothing, it reloads the transcript.
- Failed: the run ended with `RUN_ERROR` on any server. The error is saved by `runId` for `RUN_ERROR_TTL` (10 minutes),
  and the attach replays it as a `RUN_ERROR`.

Otherwise the attach is a 404 and the client keeps what it shows. Loading a chat also asks
`aiHubChatActiveRunId` (`InFlightAiHubRunRegistry.fetchActiveRunId`) for the run that holds the thread on any server,
skipping one a Stop is ending. When there is one, the client marks the chat running with that `runId` and reattaches,
so a page reload rejoins a turn in flight.

Deleting a chat registers its rollback hook, then retires its thread (`InFlightAiHubRunRegistry.retireThread`):
queued continuations are dropped, later ones, new runs and turns (404) are refused, and the live run is cancelled
the same way. The retirement expires with the run entries; a delete that rolls back lifts it. The chat is then removed,
its approvals with it (`fk_ai_hub_tool_approval_chat` cascades), and its session is purged after the commit. A
PENDING row the gate tries to write for a deleted chat fails the foreign key, so it never executes.

A turn or truncation against a held thread is refused: the turn POST answers 409 with the reason
`TURN_IN_FLIGHT` (a `ConflictException`), truncation throws `ConflictException`. The client turns the 409 into a toast
(`TURN_IN_FLIGHT_MESSAGE`) and rolls back its optimistic messages.

## Playwright specs

`client/test/playwright/tests/ai-hub/` (`aiHub`, `aiHubApprovals`, `aiHubBuild`, `aiHubChats`, `aiHubDataSync`,
`aiHubLive`, `aiHubModesAndRoles`, `aiHubNavigation`, `aiHubRegressions`, `aiHubWorkflowChats`, `aiHubWorkflowTab`), with
`pages/aiHubPage.ts`, `fixtures/aiHubChats.ts` and `utils/aiHubUtils.ts`. Run setup is in
`client/test/playwright/README.md`. `aiHubWorkflowChats` covers the picker's Workflow chats cascade and its search,
creating and opening a workflow chat, the controls a workflow chat drops (model picker, resources, `@` mention), its
header badge and sidebar icon, and Stop sending one `cancelAiHubRun`; `stubWorkflowChats` in `fixtures/aiHubChats.ts`
serves the chat workflows and turns a real chat into the workflow chat, so no deployed chat workflow is needed.
`aiHubDataSync` runs real turns on the server against a scripted Ollama-compatible model (`utils/scriptedHubModel.ts`).

## Deferred phases

Not on this line; each is a later phase with its own design, to be ported from `0_732` (specs under
`docs/superpowers/specs/` on that branch):
- Tool approval gate extras (COMPONENT rules, owner flags): `2026-09-02-ai-hub-tool-approval-gate-design.md`.
- Shared sessions, presence, `ai_hub_chat_turn`: `2026-09-02-ai-hub-shared-sessions-presence-design.md`.
- Chat tool attach: `2026-05-14-ai-hub-autonomous-tool-attach-design.md`.
- Task templates and agents: `2026-08-12-ai-hub-task-templates-and-agents-design.md`.
- Embedded automation hub: `2026-08-17-embedded-automation-hub-design.md`.
- Files, data tables, the skill picker, custom components, code workflows, MCP servers, connectors: phase
  specs `2026-04-23-ai-hub-phase2-design.md` to `phase6.1`, `2026-07-17-custom-component-ai-hub-tools-sp-b-design.md`
  and `2026-07-18-code-workflow-ai-hub-copilot-cc-a-design.md`.
