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

**Not governed: the Embabel `agentic-ai` component.** Its facade builds its own callbacks and never goes through
`ClusterElementToolCallbacks`, so a rule against a component that agent calls never fires, with no audit event.

**An empty enforcer list is a silent pass-through.** `build()` returns the unwrapped callbacks when the list is
empty, which is what CE does by design. Whenever the wiring of these handlers changes (a new app hosting the
agent action, DI changes), re-check that the list is non-empty there. `WorkerApplicationIntTest
.testComponentRuleEnforcerIsReachable` is the cheap guard for worker-app.

**An enforcer exception allows the call.** `RuleEnforcingToolCallback` catches a per-enforcer `RuntimeException`,
logs it, and proceeds. A `strict` rule does not survive an enforcer that throws.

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

`ComponentRuleEnforcerImpl.checkBeforeCall` applies matching rules in a fixed order: any `BLOCK` wins, else any
`REQUIRE_APPROVAL` wins (carrying every matching rule's id), else matching `TAG` rules are recorded and the call
proceeds. A block returns a JSON denial (`{"blocked": true, "reason": ...}`) to the model instead of throwing, so
the agent can explain and replan.

`REQUIRE_APPROVAL` reuses the gate's suspend flow through `ToolApprovalRequests.raise(...)`, the helper
`ApprovalGateToolCallback` now delegates to as well, so both share one set of semantics:

- In the editor environment it returns `EDITOR_ENVIRONMENT_RESULT` and does not suspend.
- Delivery goes to the agent node's `APPROVAL_CHANNELS`, or to the chat channel when none are configured. Each
  channel is best-effort; the request fails only when every channel fails. There is no approval-task backstop on
  this branch, so a webhook- or schedule-triggered run with no channels has no listener for the chat channel.
- When another tool already suspended this round, the call returns `DEFERRED_RESULT`.

The suspend payload carries the rule ids under `ToolSuspendConstants.RULE_IDS`, `RULE_COMPONENT_NAME` and
`RULE_TOOL_NAME`. On resume, `AbstractAiAgentChatAction` reads them back and calls
`ClusterElementToolCallbacks.recordRuleApprovalResolution(...)`, which delegates to the static
`RuleEnforcingToolCallback.recordApprovalResolution` so the agent module never depends on the EE rule service.
The approved call is re-run with `AiAgentToolContext.APPROVED_BY_KEY` in its `ToolContext`.

`approvedBy` is what stops a loop: the enforcer raises `REQUIRE_APPROVAL` only when `approvedBy` is null. The
hosted approval form has no verified reviewer, so the resume branch substitutes `"anonymous"` rather than
leaving it null.

## Workspace scoping

Enforcement for a call is the **union** of the workspace's own rules and the tenant-wide ones
(`ComponentRuleRepository.findAllEnabledForWorkspace`: `workspace_id IS NULL OR workspace_id = :workspaceId`).
Workspace rules do not override tenant rules.

The enforcer resolves the workspace through `JobPrincipalWorkspaceResolver`
(`server/ee/libs/platform/platform-ai/platform-ai-workspace`): `(PlatformType, jobPrincipalId)` → project
deployment → project workspace. **Any resolution failure narrows to tenant-wide rules**, never to none and never
to another workspace's: a non-automation run, a null principal, a deleted deployment, or a lookup error all
resolve to `null`, which is exactly the tenant-wide query. `recordRuleApprovalResolution` passes no principal
because it only replays rule ids it already holds; do not add a resolution there.

The GraphQL `componentRules` listing filters in memory through `ComponentRule.appliesToWorkspace`. That
predicate and the repository's SQL must agree; if you change one, change the other.

## Observe mode and strict

`ComponentRuleSettings` is one `Property` row per scope, key `component_rule_settings`: the tenant default at
`Scope.PLATFORM` and an optional override at `Scope.WORKSPACE`. `getSettings(workspaceId)` falls back workspace →
tenant → `ComponentRuleSettings.DEFAULT` (`observeMode = false`, `approvalExpiresInHours = 1440`).

With `observeMode` on, every rule is still evaluated, but a would-be `BLOCK` or `REQUIRE_APPROVAL` is published as
`RULE_OBSERVED` and the call proceeds. That lets a tenant, or one workspace, roll rules out without a mis-authored
rule taking agents offline.

`strict` is per-rule and only governs an **unevaluable** condition (an unresolved reference or an evaluator
exception). A non-strict rule treats it as no match (fails open); a strict rule treats it as a match (fails
closed). Audit payloads carry `strictFallback` so a reviewer can tell a strict fallback from a real match.

## The condition is a formula body, not free SpEL

The stored `condition` is the text after the `=` prefix that `SpelEvaluator` requires before it parses full SpEL.
Both save-time validation and runtime evaluation prepend the `=`; it is never stored.
`validateFormulaExpression` rejects `T(`, any `.method(` call and `new`, so conditions use the whitelisted
evaluator functions: `contains(inputParameters['channel'], 'C05')`, never
`inputParameters['channel'].startsWith('C05')`. The context exposes `inputParameters`, `componentName`,
`toolName`, `toolCallName`, `connectionId`, and `output` in the `AFTER` phase.

## Caches

`ComponentRuleServiceImpl.getEnabledComponentRules` and `ComponentRuleSettingsServiceImpl.getSettings` are Spring
caches, keyed per `(tenantId, componentName, workspaceId)` and `(tenantId, workspaceId)`, each with a 10-second
time to live (`ComponentRuleCacheConfiguration`). They stay local to a node even with `bytechef.cache.provider=redis`.
Component names are global across tenants, so a key without the tenant would serve one tenant's rules to another;
the workspace is in the key for the same reason. A component with no matching rules returns `ALLOW` before any
evaluation context is built. A rule or settings edit evicts the cache on the node that saved it; other nodes see it
within 10 seconds.

## Authorization

Every GraphQL mutation and the service's write methods carry `@PreAuthorize` for `ROLE_ADMIN`. Two finer checks
are deliberately absent and become necessary only if a non-admin can ever reach this surface: a tenant-admin
check for tenant-wide rules (it belongs on the resolved target `workspaceId`, since clearing a rule's workspace
widens it as much as creating a tenant-wide one), and per-workspace management scope.

## Risk levels are advisory only

`ToolRiskLevelResolver` (`platform-component-api`) returns the risk level a tool's author declared, or infers one
from its name (`deleteX` → `CRITICAL`, `sendX` → `HIGH`, otherwise `MEDIUM`, never a false "safe"). It only helps
an admin choose which tools need a rule. The enforcer never reads it.

## Worker-app and distributed deployments

The enforcement side lives in `platform-component-rule-enforcer`: `ComponentRuleEnforcerImpl`,
`ComponentRuleSettingsServiceImpl`, the enforcement audit mapper and the rule caches. The data side, the JDBC
`ComponentRuleServiceImpl`, the repository, the changelog and the facade, stays in `platform-component-rule-service`,
which depends on the enforcer module. server-app and configuration-app take the service module; worker-app takes
only the enforcer module plus `platform-component-rule-remote-client`.

On a distributed EE deployment configuration-app owns the rule data (service, GraphQL and
`platform-component-rule-remote-rest`). worker-app's `RemoteComponentRuleServiceClient` reads the enabled rules
from `/remote/component-rule-service/get-enabled-component-rules/{componentName}` and caches them for the same
10 seconds as the local service. Only that read is remote; the authoring methods throw
`UnsupportedOperationException` on worker-app.

Two gaps remain:

- An unreachable configuration-app makes the remote read throw, and an enforcer exception allows the call, so
  worker-side enforcement fails open for as long as configuration-app is down, `strict` `BLOCK` rules included.
- `ComponentRuleSettingsServiceImpl.getSettings()` catches the remote property client's
  `UnsupportedOperationException` and returns `ComponentRuleSettings.DEFAULT`, so worker-app never sees observe
  mode or a custom approval expiry. Audit events from worker-app are not recorded either.

## AI authoring tools and the rule copilot

GraphQL is not the only write path.
`server/ee/libs/platform/platform-component-rule/platform-component-rule-tool/.../tool/componentrule/` holds four tool
callbacks, built by `ComponentRuleToolCallbacksFactory`: `listComponentRules`, `describeComponentToolParameters` and
`proposeComponentRuleCondition` (the read list), plus `createComponentRule` (the write list adds it).
`proposeComponentRuleCondition` persists nothing; it only validates a condition, so it sits on the read list and the
Ask agent can answer "how would I write this rule" without a mode switch. `listComponentRules` and
`createComponentRule` go through `ComponentRuleFacade`, never `ComponentRuleService`, so a tool call gets the same
`@PreAuthorize(ADMIN)` check and `COMPONENT_RULE_CHANGED` audit event as the settings page.

`ComponentRuleAgentConfiguration` (same module, `tool/config/`) registers the factory and the `component_rule_ask` /
`component_rule_build` Copilot agents. It is gated on `@ConditionalOnEEVersion` plus Copilot OR AI Hub enabled, since
both surfaces consume the factory. `ComponentRuleAgentToolCallbackContributorConfiguration` contributes the read list
to the `AI_HUB_ASK` scope and the write list to `AI_HUB`, pinned rather than catalog-demoted; `AiHubConfiguration`
collects them from those scopes. The rule dialog shows a **Generate with AI** button only when
`ai.copilot.enabled` is on. It opens a Copilot panel inside the dialog, in Ask mode scoped to the chosen component and
tool (`useComponentRuleCopilot`); a second click while the panel is open does nothing, and closing the panel or the
dialog restores the conversation that was active before. A valid `proposeComponentRuleCondition` result is dropped into
the condition field, and nothing is saved until the admin clicks Save.

`CreateComponentRuleToolCallback` resolves the workspace from `AgentToolInvocationContext.fromToolContext(...)` and has
no `workspaceId` field on its schema: the model choosing the workspace would be guessing. An unresolvable workspace
returns a tool error and writes nothing. There is no tenant-wide fallback here, because a tenant-wide rule from a tool
would be exactly the silent widening the design forbids; a tenant-wide rule stays creatable only through the settings
page's admin-gated "Apply to all workspaces" checkbox. `ListComponentRulesToolCallback` returns the workspace's rules
plus the tenant-wide ones, each carrying its own `workspaceId`; when the workspace cannot be resolved it narrows to
tenant-wide only, matching the enforcer.

## Not on this branch

The 0_732 version of this feature also has an approval-task backstop channel, a `RULE_BLOCKED` tool-invocation log
event, and a tabbed Settings → AI → Agents page. None of those are here.
