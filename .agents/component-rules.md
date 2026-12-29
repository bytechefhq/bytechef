# Component Rules (EE): agent tool governance

`server/ee/libs/platform/platform-component-rule/` (`-api`, `-service`, `-graphql`). The rules are managed at two levels,
and each page creates and edits only the rules and settings of its own level:

- **Organization**: **Settings → AI → Agents → Agent Rules** (`/settings/ai/rules`) lists the rules that apply to every workspace
  (`workspaceId` null) and holds the default settings.
- **Workspace**: the **Agent Rules** tab of **Current Workspace → AI → Agents**
  (`/automation/settings/ai/agents/rules`) lists the current workspace's rules, plus the organization's
  rules as read-only rows, and holds the workspace's settings.

Both render `AgentRulesPanel` with a different `level`: the `AgentRules` page for the organization, the `Agents` page
(`client/src/pages/settings/automation/agents/`) for the workspace. They are admin-only and EE-only; there is no read-only
workspace-member view. With `ff-7980` on they show `ai/rules2/ComponentRules2`, otherwise `ai/rules/ComponentRulesTab`,
both under `client/src/ee/pages/settings/automation/`; a null `workspaceId` prop means the organization level. The
`componentRules` query returns every rule of the tenant for a null `workspaceId`, so `useScopedComponentRules` filters
the organization level on the client. An organization rule's approval channel picks its connection from the current
workspace.

## What a rule governs

A `component_rule` row governs one **AI agent tool call**, not a workflow action execution. It is keyed on
`(componentName, toolName, workspaceId)`, where `toolName` is the name of a TOOLS cluster element. A `null`
`toolName` means every tool of that component, and a `null` `workspaceId` means every workspace in the tenant.
Enforcement never touches `ActionDefinitionServiceImpl`: a workflow node that is not inside an agent's TOOLS list
is never evaluated against any rule.

Each row also carries `approvalChannels` (see "The approval route"), `phase` (`BEFORE`/`AFTER`, relative to the
tool running), `ruleAction` (`BLOCK`/`TAG`/`REQUIRE_APPROVAL`), a `condition`, `enabled` and `strict`. `BLOCK` and
`REQUIRE_APPROVAL` are rejected at save time in the `AFTER` phase, since the tool has already run by then.

## Where enforcement happens

`ComponentRuleEnforcer` (`platform-component-api`, no CE implementation) is injected as a
`List<ComponentRuleEnforcer>` into the `aiAgent` and `aiAgentUtils` component handlers. Each passes the list to
the `ClusterElementToolCallbacks` it builds, and `build()` wraps every callback it produces in a
`RuleEnforcingToolCallback` (`server/libs/modules/components/ai/llm/.../tool/`). That covers:

- the agent's own TOOLS (`AbstractAiAgentChatAction`, chat and streaming chat),
- tools nested in the approval gate (`AiAgentUtilsApprovalToolGate`),
- a subagent's tools (`AiAgentUtilsTaskTool`),
- the tools of a nested agent, an `aiAgent` element used as a tool of another agent, at any depth.

**Nested agents: the facts of the run, not its powers.** `AiAgentChatTool` gives a nested agent a context that
deliberately is not `ActionContextAware`, so its tools cannot suspend, raise an approval or publish events. That
context is still `JobContextAware`, and its `toActionContext` leads to `ActionContextAware.withoutRunControl()`: a
context with the facts of the run (job, task execution, principal, platform, workflow, environment, editor run) whose
`suspend` and `approval` throw, whose resume and approval links are null and whose events go nowhere. Every context
derived from it has the same limits. Use it wherever a nested agent or its tools need the run; never hand them the full
context, because a script of a skill, for example, could then leave a suspend on the run that nothing answers.

`RuleEnforcingToolCallback` reads the facts of the `ToolCall` from that context. A nested context makes the callback
non-suspendable whatever `suspendable` says: a `REQUIRE_APPROVAL` rule returns the same denial as for a subagent,
before the tool runs. A context that is not connected to a run at all throws when the callback is built. That check is
about the context, not about its values: a run without a principal and without a workflow is legitimate (an Embedded
action run through the API, or the test of a single script tool in the editor), and only the rules of the whole tenant
apply to it.

For deeper nesting, `ClusterElementToolCallbacks` hands this context to `AiAgentToolFacade` for the `aiAgent` element,
in both editions, with or without rules. Without it the facade builds a context without any facts: the rules of a
workspace would not apply two levels down, and the agent there would lose its log, its Auto Memory and its own
workspace. All other tools of a nested agent keep the nested context. `AiAgentChatToolTest` pins one to three levels,
`RuleEnforcingToolCallbackIntTest` one and two.

Two more paths execute a component tool directly through `ClusterElementDefinitionFacade` instead of building
callbacks, and each takes the same `List<ComponentRuleEnforcer>`:

- AI Hub chats: `ClusterElementToolCallback` (`ai-hub-service`), one per TOOLS cluster element, built by
  `AiHubClusterElementToolCallbacks` from `ToolSearchAdvisorConfiguration`.
- The workspace MCP server: `AutomationMcpToolFacade` (`automation-ai-mcp-server`), both for a component tool and for
  each remote tool of an MCP client entry (`toolName` is the cluster element, `toolCallName` the remote tool).

Neither can suspend, so they go through the shared helpers in `ComponentRuleEnforcerUtils` (`platform-component-api`,
the same chain `RuleEnforcingToolCallback` uses): a `BLOCK` returns the JSON denial without running the tool, a
`REQUIRE_APPROVAL` returns a denial that says the path cannot pause for an approval (like a subagent), and observe
mode lets the call run. Both pass the chat's or MCP server's workspace as `ToolCall.workspaceId`, which the enforcer
uses before any principal or workflow lookup. `AiHubClusterElementToolCallbackIntTest` and
`AutomationMcpToolFacadeComponentRuleIntTest` (`platform-component-rule-service`) pin both against persisted rules.

**Not governed: the Embabel `agentic-ai` component.** Its facade builds its own callbacks and never goes through
`ClusterElementToolCallbacks`, so a rule against a component that agent calls never fires, with no audit event.

**An empty enforcer list is a silent pass-through.** `build()` returns the unwrapped callbacks when the list is
empty, which is what CE does by design. Whenever the wiring of these handlers changes (a new app hosting the
agent action, DI changes), re-check that the list is non-empty there. `WorkerApplicationIntTest
.testComponentRuleEnforcerIsReachable` is the cheap guard for worker-app.

**A failed lookup denies the call.** Rules are a security control, so they fail closed. `ComponentRuleEnforcerImpl`
returns a `Block` with no rule matches when the workspace or the rule lookup throws, and the enforcement audit
records it as `BLOCKED` with empty `ruleIds`. `RuleEnforcingToolCallback` also turns a per-enforcer
`RuntimeException` into a denial. The AFTER phase stays best-effort: the tool has already run, so a failure there
is only logged.

## A disabled component is checked before any rule

A component policy (Settings → Components → Component Visibility) wins over every rule. `RuleEnforcingToolCallback`
checks it first through `ToolEnabledUtils`, so no rule is evaluated, no approval is raised and nothing is audited for
a disabled tool; the model gets the documented message as the tool's result. The gate
(`ApprovalGateToolCallback`), the AI Hub gate (`AiHubApprovalGateToolCallback`) and the AI Hub tool
(`ClusterElementToolCallback`) check it first too. A check that fails for another reason refuses the tool.
The same holds for the tools of a nested agent: a disabled tool is refused with that message and never as a denied
approval. A disabled gate is not opened there, so it does not keep the nested agent from starting. `AiAgentChatToolTest`
pins it.

- `RuleEnforcingToolCallback` is the only check for the single tools of a provider (`mcpClient`, `aiAgentUtils`), because
  they never reach `ClusterElementDefinitionService.executeTool`. This relies on `platform-component-rule-enforcer` and
  `platform-component-policy-visibility` being in the same apps (server-app and worker-app). An app that gets only the
  second one would run a provider's tools unchecked when it is disabled during a run.
- A disabled provider is not opened, so its tools lose their names. For calls made before the policy, the suspension
  stores which element each tool came from (`AgentToolSuspension.toolWorkflowNodeNames`), and
  `ClusterElementToolCallbacks.fetchDisabledToolCallback` answers under the old name after a resume.
- The workspace MCP server is the exception: `AutomationMcpToolFacade` evaluates the rules first, and the service
  refuses the call afterwards.
- `TenantContext.callWithTenantId` wraps every exception in a `RuntimeException`. Catch `ComponentDisabledException`
  inside the callable, as `AutomationMcpToolFacade.listRemoteTools` does, or it is taken for an ordinary failure.
- The AI Hub tool returns its refusal as text. When it runs after an approval, `AiHubToolApprovalFacadeImpl` sets
  `ClusterElementToolCallback.TOOL_CONTEXT_THROW_REFUSAL_KEY`, so the refusal is thrown and the approval ends as
  `FAILED`.

### Other elements of a disabled component

`ClusterElementEnabledChecker` runs at the start of every step, resume and code call, inside
`ActionDefinitionServiceImpl.executePerform` and `executePerformForPolyglot`, and walks the step's elements at every
depth. The first disabled element throws `ComponentDisabledException`, before anything is opened or sent. It is not in
`getClusterElement`, so definitions, options and validation go on working in the editor.

| Element type key | What happens when it is disabled |
|---|---|
| `model`, `chatMemory`, `rag`, `guardrails`, `checkForViolations`, `sanitizeText`, `vectorStore`, `embedding`, `documentRetriever`, `documentJoiner`, `documentPostProcessor`, `queryAugmenter`, `queryExpander`, `queryTransformer`, `dataSource`, `documentReader`, `documentTransformer`, `source`, `processor`, `destination`, `mcpServers`, `subagent` | The step is refused |
| `tools` | The tool is not refused here, `executeTool` does that. Elements below an enabled tool are checked, below a disabled one they are not |
| `approvalChannels`, `typingIndicators` | Skipped; `executeApprovalChannel` counts a disabled channel as a failed delivery |
| Any other key that the action or parent element declares, a new one included, and every key when no types are known | The step is refused |

- Only the types that the step's action, or the parent element, declares are checked. The editor keeps elements whose
  slot is gone (a vector store step changed from Load to Search keeps its document reader); they never run, so they are
  only logged. When no types are known (the definition is not in the registry, or the component is no
  `ClusterRootComponentDefinition`), every key is checked.
- Without a `ComponentVisibilityProvider` (Community Edition, `runtime-job-app`) or without elements the check returns
  at once. A check that fails stops the step.
- A judge of an evaluation resolves its model outside a step, so `AiAgentEvalRunExecutor` asks
  `ClusterElementDefinitionFacade.checkToolEnabled`. A disabled model, a failed check or an old worker without that call
  gives a FAILED result, never the fallback model.

## The wrapper is deliberately NOT a `DelegatingToolCallback`

The approval gate's resume branch in `AbstractAiAgentChatAction` rebuilds the callbacks and unwraps them with
`DelegatingToolCallback.unwrap` to strip the gate before re-running the approved call. `unwrap` is recursive: if
the rule layer were delegating, an approved re-execution would run with no rule check at all. Do not make it one.

The flip side: `build()` skips a callback that is already governed
(`DelegatingToolCallback.unwrap(toolCallback) instanceof RuleEnforcingToolCallback`). The gate is itself a TOOLS
element, so its callbacks pass through `build()` twice. Wrapping the second time put a rule layer outside the
gate, `unwrap` became a no-op, and every approved gated call raised the approval again, forever.
`ClusterElementToolCallbacksTest` pins the skip.

## Precedence and the approval protocol

`ComponentRuleEnforcerImpl.enforceBeforeCall` applies matching rules in a fixed order: any `BLOCK` wins, else any
`REQUIRE_APPROVAL` wins (carrying every matching rule's id), else matching `TAG` rules are recorded and the call
proceeds. A block returns a JSON denial (`{"blocked": true, "reason": ...}`) to the model instead of throwing, so
the agent can explain and replan.

`REQUIRE_APPROVAL` reuses the gate's suspend flow through `ToolApprovalRequestUtils.raise(...)`, the helper
`ApprovalGateToolCallback` now delegates to as well, so both share the suspend flow. For a rule:

- For a tool of a subagent or a nested agent it returns a denial, in the editor too, because neither can pause.
- In the editor environment it returns `EDITOR_ENVIRONMENT_RESULT` and does not suspend.
- Delivery goes to the rule's own channels plus the Approval Tasks inbox, never to the agent node's
  `APPROVAL_CHANNELS` or the chat. See "The approval route".
- When another tool already suspended this round, the call returns `DEFERRED_RESULT`.

The suspend payload carries the rule ids under `ToolSuspendConstants.RULE_IDS`, `RULE_COMPONENT_NAME` and
`RULE_TOOL_NAME`. On resume, `AbstractAiAgentChatAction` reads them back and calls
`ClusterElementToolCallbacks.recordRuleApprovalResolution(...)`, which delegates to the static
`ComponentRuleEnforcerUtils.recordApprovalResolution` so the agent module never depends on the EE rule service.
The approved call is re-run with `AiAgentToolContext.APPROVED_BY_KEY` in its `ToolContext` only when the suspend
carried rule ids. A plain approval-gate approval leaves it out, so a rule's `REQUIRE_APPROVAL` still raises its own
approval (and its own audit event) instead of being satisfied by the gate reviewer.

`approvedBy` is what stops a loop: the enforcer raises `REQUIRE_APPROVAL` only when `approvedBy` is null.

**A rule approval needs an identified reviewer.** The chat card, the hosted form, plain resume links, an approval
answered inside an MCP client and Mattermost resume anonymously, or with a person who does not count as a reviewer, so
the person who triggered the call could approve their own call there. A rule's suspend therefore carries
`MetadataConstants.APPROVAL_REVIEWER_REQUIRED` in its continue parameters. `JobResumeFacadeImpl` answers an approval of
such a suspend that names no reviewer with `REVIEWER_REQUIRED` and consumes nothing, so the request stays open. Over
HTTP that is a 403 with a problem detail; the form, the chat card, the messengers and the MCP result say the request is
still open and where to approve it. The MCP and A2A servers do not offer the form for such a request at all: their
result points to Approval Tasks. Discarding needs no reviewer. An approval that no rule raised never carries the flag,
so it still resumes anonymously.

`AbstractAiAgentChatAction` keeps a second check on resume. A rule approval that reaches it with no `approvedBy` counts
as rejected: the tool does not run and `COMPONENT_RULE_APPROVAL_DECIDED` records `decision = REJECTED` with
`rejectionReason = ANONYMOUS_REVIEWER`.

**Anyone who can press a channel's buttons can approve, admin or not.** This is intended: the admin who adds a channel
to a rule chooses its approvers by choosing who can see it. Slack, Telegram, Discord, WhatsApp (Meta) and Microsoft
Teams Bot messages carry in-place Approve and Discard buttons when their interactivity callback is configured: a secret
on the Slack, Telegram or WhatsApp connection, for Discord the application public key on the connection and the same key
in `bytechef.webhook.discord.public-key`, and for Teams the bot's messaging endpoint. Those presses are verified and
name the presser by the channel's own handle (WhatsApp uses the profile name, which its owner picks). Without that setup
the buttons open the hosted form, which is anonymous. This holds only for a request without a Who Can Answer list, and a
rule's approval never has one. A list on a gate, step or tool restricts that request only: it neither replaces a rule
nor satisfies a rule's reviewer. `resumeRestrictedJob` never does, and neither does a streamed resume with a person,
which the workflow chats of AI Hub use: self-approval is not checked before those resumes.

**The person who started the run cannot approve it.** The enforcer puts the triggering user in the suspend payload
under `ToolSuspendConstants.RULE_TRIGGERED_BY`. On resume, an approval whose `approvedBy` equals that login (ignoring
case) is rejected, with `rejectionReason = SELF_APPROVAL`. Rejecting your own call is allowed.
`decideApprovalTask` refuses a self-approval before anything is resumed, so the request stays open for someone else.

A rejection on resume closes the request: the run continues with the denial, and calling the tool again raises a new
request.

`ComponentRuleApprovalRouteResolver` finds the triggering user by climbing from the run:

- The nearest job with `MetadataConstants.RESTARTED_BY` names the user. `JobResumeFacade.restartJob` records it, because
  whoever restarts a run starts it again.
- Otherwise it follows the parent task execution of a subflow, or the `AgentSubflowLink` metadata of a workflow an agent
  called as a tool.
- At the root it uses `MetadataConstants.STARTED_BY`, which a run that an app starts carries (`AppRunMetadata`), and
  `createdBy` when the key is missing. `system` and `anonymousUser` count as unknown, and then nothing is stored.

A lookup that fails denies the call and is audited as `BLOCKED` with the matching rules' ids. Known limits:

- A channel handle is not a ByteChef login, so a self-approval made in Slack, Telegram, Discord or WhatsApp is not
  recognized.
- A run started by a webhook, a schedule or an anonymous chat visitor has no known triggering user. Neither has a run
  that an app on its own host starts without a signed-in person.

An editor test run keeps its job in memory, so `RuleEnforcingToolCallback` passes the enforcer no job or task execution
id there: looking one up would fail, or name nothing that exists in the audit log.

## The approval route

A rule carries `approvalChannels`, a list of `ComponentRuleApprovalChannel` (component, version, cluster element,
parameters, connection id) stored as JSON in `component_rule.approval_channels`. Saving rejects an incomplete channel,
`chat` (it reaches the person the rule restrains) and `approvalTask` (always added) with `INVALID_APPROVAL_CHANNEL`.

`ComponentRuleApprovalRouteResolver` (`platform-component-rule-enforcer`) turns the matching rules into the route:

- the channels of every matching `REQUIRE_APPROVAL` rule, with their connections;
- the triggering user;
- the approver workspace, stored as `RULE_WORKSPACE_ID` only when every one of those rules belongs to a workspace. One
  tenant-wide rule among them leaves it empty, and then only a tenant admin can decide.

`RuleEnforcingToolCallback` passes the `approvalTask` channel to `ToolApprovalRequestUtils` as the required channel, so
each request becomes an approval task. It is delivered first, and the call fails when it cannot be stored: without the
task no admin could find the request. The rule's own channels are notifications and best effort. A channel whose
connection cannot be read is logged and skipped. A channel's connection is picked once for the rule and is used in every
environment the rule applies to.

**The authenticated decision** is `ApprovalTaskFacade.decideApprovalTask(id, approved, comment)`, the GraphQL mutation
`decideApprovalTask`. It passes the caller's login to `JobResumeFacade.resumeJob` as `approvedBy` and is audited as
`APPROVAL_TASK_DECIDED`. `@PreAuthorize` allows a tenant admin for any pending approval, and an admin of the stored
approver workspace, through `ApprovalTaskRuleApprovalResolver.isRuleWorkspaceAdmin`, for a rule approval only.

**`ApprovalTask.decisionRoute`** tells the client how a task is decided:

- `RULE`: through the mutation.
- `RULE_SELF_STARTED`: the same, but the signed-in user started the run and can only discard.
- `NOT_PAUSED`: not yet. The task is stored before the run pauses, and with parallel approvals only one is active while
  the others wait in `QUEUED_SUSPENDS`. The client polls until the route changes.
- `FORM`: through the hosted form, as for any approval no rule raised.

`ApprovalTaskDecision` never shows the form while the route is unknown or `NOT_PAUSED`, because the form cannot approve
a request a rule raised.

The inbox reads are for tenant admins, and for the assignee of a task: everyone else sees only the tasks assigned to
them. A task that a rule raised has no assignee, so a workspace admin can decide it through the API, but the Approval
Tasks page does not list it for them.

## Workspace scoping

Enforcement for a call is the **union** of the workspace's own rules and the tenant-wide ones
(`ComponentRuleRepository.findAllEnabledForWorkspace`: `workspace_id IS NULL OR workspace_id = :workspaceId`).
Workspace rules do not override tenant rules. `workspace_id` is a foreign key to `workspace` with
`ON DELETE CASCADE`: deleting a workspace deletes its rules, and a rule cannot name a workspace that does not exist.

A `ToolCall` that carries a `workspaceId` (AI Hub chats, the workspace MCP server) uses it as is. Otherwise the
enforcer resolves the workspace through `JobPrincipalWorkspaceResolver`
(`platform-component-rule-enforcer`): `(PlatformType, jobPrincipalId)` → the deployment's project
(`ProjectService.getProjectDeploymentProject`, one query and one remote call on worker-app) → project workspace.
When that yields nothing, as in a workflow editor test run, which carries no job principal, it falls back to
`ToolCall.workflowId` → the workflow's project → project workspace (`resolveByWorkflowId`), so workspace rules also
apply in the editor. Only a run that has no workspace resolves to `null`, which is exactly the tenant-wide query: a
non-automation run (so only tenant-wide rules apply to an Embedded run), a null principal and workflow, or a
workflow outside any project. **A lookup that fails
throws**, a deleted deployment included, and the enforcer then denies the call; it never narrows to tenant-wide
rules, which would silently skip the workspace's own. Failed lookups are not cached. On worker-app the workflow
lookup goes to configuration-app through `RemoteProjectServiceClient.fetchWorkflowProject`, and the principal lookup
through `RemoteProjectServiceClient.getProjectDeploymentProject`.
`recordRuleApprovalResolution` passes no principal because it only replays rule ids it already holds; do not add a
resolution there.

The GraphQL `componentRules` listing filters in memory through `ComponentRule.appliesToWorkspace`. That
predicate and the repository's SQL must agree; if you change one, change the other.

## Observe mode and strict

`ComponentRuleSettings` is one `Property` row per scope, key `component_rule_settings`: the tenant default at
`Scope.PLATFORM` and an optional override at `Scope.WORKSPACE`. `getSettings(workspaceId)` falls back workspace →
tenant → `ComponentRuleSettings.DEFAULT` (`observeMode = false`, `approvalExpiresInHours = 1440`). A save rejects an
`approvalExpiresInHours` outside 1 to `MAX_APPROVAL_EXPIRES_IN_HOURS` (2160, 90 days). The settings page edits the
tenant default and the current workspace's override separately; "Reset to tenant default" calls
`ComponentRuleFacade.resetSettings`, which deletes the workspace row through
`ComponentRuleSettingsService.deleteWorkspaceOverride` and is audited as `COMPONENT_RULE_SETTINGS_UPDATED` with
`action = reset`.

With `observeMode` on, every rule is still evaluated, but a would-be `BLOCK` or `REQUIRE_APPROVAL` is published as
`COMPONENT_RULE_MATCHED` with outcome `OBSERVED`, and the call proceeds. That lets a tenant, or one workspace, roll
rules out without a mis-authored rule taking agents offline.

`strict` is per-rule and only governs an **unevaluable** condition (an unresolved reference or an evaluator
exception). A non-strict rule treats it as no match (fails open); a strict rule treats it as a match (fails
closed). Audit payloads carry `strictFallback` so a reviewer can tell a strict fallback from a real match.

## The condition is a formula body, not free SpEL

The stored `condition` is the text after the `=` prefix that `SpelEvaluator` requires before it parses full SpEL.
Both save-time validation and runtime evaluation prepend the `=`; it is never stored.
Save-time validation (`ComponentRuleConditionUtils.findConditionError`) checks the syntax and the function names without
running the condition, because a nested path such as `inputParameters['payload']['channel']` only resolves against a
real call.
`validateFormulaExpression` rejects `T(`, any `.method(` call and `new`, so conditions use the whitelisted
evaluator functions: `contains(inputParameters['channel'], 'C05')`, never
`inputParameters['channel'].startsWith('C05')`. The context exposes `inputParameters`, `componentName`,
`toolName`, `toolCallName`, `connectionId`, and `output` in the `AFTER` phase.
In an AI Hub chat, a call that waited for an approval card runs with the arguments the card showed. There a list or an
object that the model sent as JSON text is already the value its schema declares (`ToolArgumentNormalizer`), so
`inputParameters` holds the list or object. A call without a card reaches the condition as the model sent it.

## Caches

Rules and settings are never cached: every tool call reads the enabled rules before it runs and again after it, and
the settings once when a rule matches. A rule or settings change therefore applies to the next tool call on every
node. A component with no matching rules returns `ALLOW` before any evaluation context is built.

Only the workspace lookups of `JobPrincipalWorkspaceResolver` are cached, on each node and with the default 10-minute
expiry, so a project moved to another workspace can keep its old workspace's rules for up to 10 minutes.

## Authorization

Every `ComponentRuleFacadeImpl` method, reads included, carries `@PreAuthorize` for `ROLE_ADMIN`, and the GraphQL
controller reaches rules and settings only through that facade. The controller and the services carry no
`@PreAuthorize`: the services are also read by the enforcer and the remote controllers, which run without an admin
caller, so a new authoring path must go through the facade. Two finer checks
are deliberately absent and become necessary only if a non-admin can ever reach this surface: a tenant-admin
check for tenant-wide rules (it belongs on the resolved target `workspaceId`, since clearing a rule's workspace
widens it as much as creating a tenant-wide one), and per-workspace management scope.

## Risk levels are advisory only

`ToolRiskLevelUtils` (`platform-component-api`) returns the risk level a tool's author declared, or infers one
from the verbs in its name, checked in order: a destructive or money-moving verb (`deleteX`, `refundX`) →
`CRITICAL`, an outbound or state-changing verb (`sendX`, `archiveX`) → `HIGH`, a read-only verb (`getX`, `listX`) →
`LOW`, and `MEDIUM` when no listed verb matches. A name that mixes verbs takes the highest, so `getAndDeleteX` is
`CRITICAL`, but a write verb missing from the lists next to a read verb still reads as `LOW`. Only a `TOOLS`
cluster element gets one; `ClusterElementDefinition.getRiskLevel()` is `null` for every other type, and the REST
and GraphQL fields are optional. It only helps an admin choose which tools need a rule. The enforcer never reads it.

## Worker-app and distributed deployments

The enforcement side lives in `platform-component-rule-enforcer`: `ComponentRuleEnforcerImpl`,
`JobPrincipalWorkspaceResolver` and its caches, and the enforcement audit mapper. The data side, the JDBC
`ComponentRuleServiceImpl`, `ComponentRuleSettingsServiceImpl`, the repository, the changelog and the facade, stays in
`platform-component-rule-service`. The audit event names both sides record live in `platform-component-rule-api`.
`JobPrincipalWorkspaceResolver` looks the workspace up through `ComponentRuleWorkspaceResolver`, which
`automation-component-rule-workspace` implements on `ProjectService`; an app with the enforcer module needs that module
too, or it does not start. server-app takes all three modules; configuration-app takes only the data side, since it runs
no agent tool calls; worker-app takes the enforcer and workspace modules plus `platform-component-rule-remote-client`.

On a distributed EE deployment configuration-app owns the rule data (service, GraphQL and
`platform-component-rule-remote-grpc`). worker-app's `RemoteComponentRuleServiceClient` reads the enabled rules
over gRPC (`ComponentRuleRemoteService`) on every tool call.
`RemoteComponentRuleSettingsServiceClient` reads the settings the same way
(`ComponentRuleSettingsRemoteService`), so observe mode and the approval expiry apply on worker-app
too; a failed read falls back to `ComponentRuleSettings.DEFAULT`. Only those two reads are remote; the authoring
methods throw `UnsupportedOperationException` on worker-app.

Two gaps remain:

- An unreachable configuration-app makes the remote read throw, so worker-side agent tool calls are denied for as
  long as configuration-app is down, even those no rule covers.
- Audit events from worker-app are not recorded.

The approval route works there too: worker-app reads the job and the channel's connection through its remote
`JobService` and `ConnectionService` clients. Remote calls carry no user, though: a run created through one has
`createdBy = system`, so its starter is unknown and a self-approval of it is not recognized.

## AI authoring tools and the rule copilot

GraphQL is not the only write path.
`server/ee/libs/platform/platform-component-rule/platform-component-rule-tool/.../tool/componentrule/` holds six tool
callbacks, built by `ComponentRuleToolCallbacksFactory`: `listComponentRules`, `searchComponentTools`,
`describeComponentToolParameters` and `proposeComponentRuleCondition` (the read list), plus `createComponentRule` and
`updateComponentRule` (the write list adds them). `proposeComponentRuleCondition` persists nothing; it only validates a
condition, so it sits on the read list and the Ask agent can answer "how would I write this rule" without a mode
switch. The list, create and update tools go through `ComponentRuleFacade`, never `ComponentRuleService`, so a tool
call gets the same `@PreAuthorize(ADMIN)` check and `COMPONENT_RULE_CHANGED` audit event as the settings page. No tool
deletes a rule, changes the rule settings or chooses approval channels; `updateComponentRule` drops a rule's channels
when its action stops being `REQUIRE_APPROVAL`. The list, create and update tools return `observeMode` of the chat's level, so
the model can say that a `BLOCK` or `REQUIRE_APPROVAL` rule is only recorded for now. In AI Hub chats
`createComponentRule` and `updateComponentRule` ask for an approval by default (`APPROVAL_REQUIRED_TOOL_NAMES` in
`ComponentRuleAgentToolCallbackContributorConfiguration`); the rule Copilot and the management MCP server do not use
that gate.

`ComponentRuleAgentConfiguration` (same module, `tool/config/`) registers the factory and the `component_rule_ask` /
`component_rule_build` Copilot agents. It is gated on `@ConditionalOnEEVersion` plus Copilot OR AI Hub enabled, since
both surfaces consume the factory. `ComponentRuleAgentToolCallbackContributorConfiguration` contributes the read list
to the `AI_HUB_ASK` scope and the write list to `AI_HUB`, pinned rather than catalog-demoted; `AiHubConfiguration`
collects them from those scopes.

Both Agent Rules pages offer Copilot when `ai.copilot.enabled` is on:

- **New Rule → Create With AI** opens a full-page Build conversation (`AgentRuleComposer`, `/new` under each
  page) and returns to the list when the turn that created a rule ends. The same conversation can change existing rules.
  The list page itself has no Copilot button, like every other list page.
- **Generate with AI** in the rule dialog opens a panel inside the dialog, in Ask mode, scoped to the chosen component
  and tool (`useComponentRuleCopilot`). A second click while the panel is open does nothing, and closing the panel or
  the dialog restores the conversation that was active before. A valid `proposeComponentRuleCondition` result is
  dropped into the condition field only while that panel is open, and nothing is saved until the admin clicks Save.

The page decides which rules a conversation works on, never the model. The client sends
`parameters.ruleLevel`, `ComponentRuleSpringAIAgent` copies it into the tool context, and `ComponentRuleScope` resolves
it: `ORGANIZATION` means the rules of every workspace (`workspaceId` null), anything else means the workspace from
`AgentToolInvocationContext.fromToolContext(...)`. No tool has a level or `workspaceId` field on its schema. AI Hub
never sets the level, so its chats work on workspace rules only.

An unresolvable workspace returns a tool error and writes nothing, because a null `workspaceId` would silently widen
the rule to every workspace. `updateComponentRule` refuses a rule of the other level or of another workspace.
`listComponentRules` returns the workspace's rules plus the ones for every workspace, each with its own `workspaceId`;
at the organization level, or when the workspace cannot be resolved, it returns only the rules for every workspace.
It lists approval channels as `component/channel` (`twilio/smsApprovalChannel`), because one component can have several.
The tools cannot set approval channels; those are chosen in the rule dialog.

The confirmation before a rule is saved is an instruction in `prompt_component_rule_build.txt`, not a check in code.
The tool result carries `appliesTo` (`EVERY_WORKSPACE` or `THIS_WORKSPACE`) so the model reports the real scope.

## Not on this branch

Planned but not here yet: a `RULE_BLOCKED` tool-invocation log event and a tabbed Settings → AI → Agents page.
