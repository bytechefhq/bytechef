# Component Rules (EE): agent tool governance

`server/ee/libs/platform/platform-component-rule/` (`-api`, `-service`, `-graphql`). The settings page lives at
**Settings → Current Workspace → Agent Rules** (`ai/rules` among the workspace settings routes,
`client/src/ee/pages/settings/automation/ai/rules/`). The route is admin-only and EE-only; there is no read-only
workspace-member view.

## What a rule governs

A `component_rule` row governs one **AI agent tool call**, not a workflow action execution. It is keyed on
`(componentName, toolName, workspaceId)`, where `toolName` is the name of a TOOLS cluster element. A `null`
`toolName` means every tool of that component, and a `null` `workspaceId` means every workspace in the tenant.
Enforcement never touches `ActionDefinitionServiceImpl`: a workflow node that is not inside an agent's TOOLS list
is never evaluated against any rule.

Each row also carries `phase` (`BEFORE`/`AFTER`, relative to the tool running), `ruleAction`
(`BLOCK`/`TAG`/`REQUIRE_APPROVAL`), a `condition`, `enabled` and `strict`. `BLOCK` and `REQUIRE_APPROVAL` are
rejected at save time in the `AFTER` phase, since the tool has already run by then.

## Where enforcement happens

`ComponentRuleEnforcer` (`platform-component-api`, no CE implementation) is injected as a
`List<ComponentRuleEnforcer>` into the `aiAgent` and `aiAgentUtils` component handlers. Each passes the list to
the `ClusterElementToolCallbacks` it builds, and `build()` wraps every callback it produces in a
`RuleEnforcingToolCallback` (`server/libs/modules/components/ai/llm/.../tool/`). That covers:

- the agent's own TOOLS (`AbstractAiAgentChatAction`, chat and streaming chat),
- tools nested in the approval gate (`AiAgentUtilsApprovalGate`),
- a subagent's tools (`AiAgentUtilsTaskTool`).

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
`ApprovalGateToolCallback` now delegates to as well, so both share one set of semantics:

- In the editor environment it returns `EDITOR_ENVIRONMENT_RESULT` and does not suspend.
- Delivery goes to the agent node's `APPROVAL_CHANNELS`, or to the chat channel when none are configured. Each
  channel is best-effort; the request fails only when every channel fails. There is no approval-task backstop on
  this branch, so a webhook- or schedule-triggered run with no channels has no listener for the chat channel.
- When another tool already suspended this round, the call returns `DEFERRED_RESULT`.

The suspend payload carries the rule ids under `ToolSuspendConstants.RULE_IDS`, `RULE_COMPONENT_NAME` and
`RULE_TOOL_NAME`. On resume, `AbstractAiAgentChatAction` reads them back and calls
`ClusterElementToolCallbacks.recordRuleApprovalResolution(...)`, which delegates to the static
`ComponentRuleEnforcerUtils.recordApprovalResolution` so the agent module never depends on the EE rule service.
The approved call is re-run with `AiAgentToolContext.APPROVED_BY_KEY` in its `ToolContext` only when the suspend
carried rule ids. A plain approval-gate approval leaves it out, so a rule's `REQUIRE_APPROVAL` still raises its own
approval (and its own audit event) instead of being satisfied by the gate reviewer.

`approvedBy` is what stops a loop: the enforcer raises `REQUIRE_APPROVAL` only when `approvedBy` is null.

**A rule approval needs an identified reviewer.** The chat card, the hosted form, the approvals inbox (which opens
the form), plain resume links and Mattermost all resume anonymously, so the chat user who triggered the call could
approve their own call there. A rule-raised approval that resumes with no `approvedBy` is therefore treated as
rejected: the tool does not run, the model gets a `denied` result that names the channels that identify a reviewer
(Slack, Telegram, Discord, WhatsApp), and `COMPONENT_RULE_APPROVAL_DECIDED` records `decision = REJECTED` with
`rejectionReason = ANONYMOUS_REVIEWER`. A plain gate approval is unaffected and still runs as `"anonymous"`.

Two parts of the "approver must not be the restrained user" requirement are not built, because the identities do
not exist yet:

- **Self-approval by an identified reviewer.** `approvedBy` from Slack, Telegram, Discord or WhatsApp is the
  channel's own `@handle`, not a ByteChef user, and the run carries no triggering user an agent can read on resume
  (`Job.createdBy` is not exposed to `ActionContext`, and a chat-trigger user is anonymous). There is nothing to
  compare. It needs a ByteChef identity on both sides: the triggering user stored on the suspend, and an
  authenticated decision path.
- **An admin-chosen route.** Delivery still goes to the agent node's `APPROVAL_CHANNELS`, which the workflow author
  picks. The approvals inbox lists every run awaiting approval to tenant admins, but deciding there opens the
  hosted form, which resumes through the anonymous `/job/resume/{token}` with no check of who decides. Routing rule
  approvals to scope admins needs an authenticated decide mutation (`ApprovalTaskFacade`, `@PreAuthorize` on the
  rule's workspace or tenant scope, passing the caller as `approvedBy`), approval channels stored on the rule, and
  the rule's suspend no longer falling back to the agent's channels.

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
non-automation run, a null principal and workflow, or a workflow outside any project. **A lookup that fails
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
`RULE_OBSERVED` and the call proceeds. That lets a tenant, or one workspace, roll rules out without a mis-authored
rule taking agents offline.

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
server-app takes both modules; configuration-app takes only the data side, since it runs no agent tool calls;
worker-app takes only the enforcer module plus `platform-component-rule-remote-client`.

On a distributed EE deployment configuration-app owns the rule data (service, GraphQL and
`platform-component-rule-remote-rest`). worker-app's `RemoteComponentRuleServiceClient` reads the enabled rules
from `/remote/component-rule-service/get-enabled-component-rules/{componentName}` on every tool call.
`RemoteComponentRuleSettingsServiceClient` reads the settings the same way from
`/remote/component-rule-settings-service/get-settings`, so observe mode and the approval expiry apply on worker-app
too; a failed read falls back to `ComponentRuleSettings.DEFAULT`. Only those two reads are remote; the authoring
methods throw `UnsupportedOperationException` on worker-app.

Two gaps remain:

- An unreachable configuration-app makes the remote read throw, so worker-side agent tool calls are denied for as
  long as configuration-app is down, even those no rule covers.
- Audit events from worker-app are not recorded.

## Not on this branch

The 0_732 version of this feature also has AI authoring tools and a Copilot rule-builder agent, an approval-task
backstop channel, a `RULE_BLOCKED` tool-invocation log event, and a tabbed Settings → AI → Agents page. None of
those are here.
