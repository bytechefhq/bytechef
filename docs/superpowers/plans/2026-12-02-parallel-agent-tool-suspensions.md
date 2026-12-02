# Parallel Suspending Tool Calls Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** All Call Workflow / Call AI Agent tool calls of one model round start together, and the agent resumes once, when every child has finished, with each result under its own tool call id.

**Architecture:** One batch `Suspend` per round carries N pending requests, each keyed by its tool's random marker (`requestId`). The launcher writes a ledger (`SubflowBatch`) into the agent job's metadata before it creates the N children. Each child completion records itself in the ledger under the job's optimistic lock. The write that completes the ledger also consumes the resume id, and only that writer resumes the agent with an outcome map. Cancelling the agent extends #7889's `cancelSubflowWait` from one child to every running child in the ledger.

**Tech Stack:** Java 25, Spring Boot, Spring AI tool calling, Jackson 3 (`tools.jackson`), JUnit 5, Mockito, AssertJ, Testcontainers (`*IntTest` under `testIntegration`).

**Spec:** `docs/superpowers/specs/2026-12-02-parallel-agent-tool-suspensions-design.md`. The Decisions section at its end is binding.

## Global Constraints

- Base: this branch is rebased onto `7889-stop-subflow-suspended-job` (commit `0add76eacbc`); its `cancelSubflowWait`, `JobSuspends.setSubflowJob/fetchSubflowJobId/closeCancelledSubflowWait` and `MetadataConstants.SUBFLOW_JOB` exist.
- New property `bytechef.workflow.execution.agent.max-parallel-agent-subflows`, int, default `10`, next to `max-subflow-depth` in `ApplicationProperties.Workflow.Execution.Agent` and every app `application-bytechef.yml` that sets `max-subflow-depth`.
- Metadata keys follow the `__BYTECHEF_<NAME>__` style.
- No new timeout or deadline anywhere (decision 2).
- Rolling deploys: release note "run with `max-parallel-agent-subflows: 1` until every node runs this version". With the cap at 1 the behaviour must equal today's (the second suspending call of a round is rejected as now).
- Dual writes for a batch of one: the legacy `PENDING_SUBFLOW` and `SUSPENDED_TOOL_RESULT` continue parameters, and the legacy `AgentToolSuspension` fields. Mark each with a plain comment that names its readers and when it can go.
- Every commit: `./gradlew <module>:spotlessApply` on touched modules first; message `7891 - <summary>` plus the Co-Authored-By trailer; `7891` is the Feature issue.
- Class javadoc `@author Ivica Cardic` on new classes; existing code style (blank line after declarations, chained calls broken per line, no `var`).

## Review Focus

1. The model calls the same Call Workflow tool twice in one reply with identical inputs. Expected: two children and two results, each matched to its own tool call (requestIds differ). Task 5 test.
2. One child waits days on an approval while its sibling finishes in a second. Expected: the agent stays `STOPPED` until both are done and is never resumed early. Task 8 test.
3. Every child of a batch fails to launch (missing workflow). Expected: the agent resumes at once with N error results and nothing stays `PENDING`. Task 7 test.
4. The model asks for 11 sub-workflow calls with the cap at 10. Expected: 10 run, the 11th gets an error result, and the model sees 11 responses. Task 2 test.
5. An agent suspended in the old single-request format before deploy. Expected: it resumes normally after deploy, whether it was already launched or not. Task 4 and Task 7 tests.

---

### Task 0: Branch setup and issue

- [x] **Step 1:** `git rebase 7889-stop-subflow-suspended-job` on `parallel-agent-tool-suspensions` (the branch only holds the design commit). Expected: clean rebase.
- [x] **Step 2:** Feature issue opened: #7891.

---

### Task 1: Shared data shapes

**Files:**
- Modify: `server/libs/platform/platform-workflow/platform-workflow-task-dispatcher/platform-workflow-task-dispatcher-api/src/main/java/com/bytechef/platform/workflow/task/dispatcher/subflow/{PendingSubflowRequest,AgentSubflowLink,SubflowRequestConstants}.java`
- Modify: `server/libs/platform/platform-component/platform-component-api/src/main/java/com/bytechef/platform/component/constant/MetadataConstants.java`
- Create: `server/libs/platform/platform-workflow/platform-workflow-execution/platform-workflow-execution-api/src/main/java/com/bytechef/platform/workflow/execution/SubflowBatch.java`
- Test: `AgentSubflowLinkTest`, `PendingSubflowRequestTest` (same module), create `SubflowBatchTest` (execution-api, `test`)

**Interfaces (Produces):**
- `record PendingSubflowRequest(@Nullable String requestId, String workflowId, String inputsName, Map<String, ?> inputs)`: `requestId` is null only in legacy JSON.
- `record AgentSubflowLink(long agentJobId, String agentJobResumeId, @Nullable String requestId)`, stored under the new key `AGENT_REQUEST_ID = "__BYTECHEF_AGENT_REQUEST_ID__"`. `fromMetadata` reads a link without the key as `requestId == null`.
- `SubflowRequestConstants.PENDING_SUBFLOWS = "__BYTECHEF_PENDING_SUBFLOWS__"`. `AGENT_LINK_KEYS` becomes `List.of(AGENT_JOB_ID, AGENT_JOB_RESUME_ID, AGENT_REQUEST_ID, LAUNCHED_SUBFLOW_RESUME_ID, MetadataConstants.SUBFLOW_BATCH, MetadataConstants.SUBFLOW_JOB)`.
- `MetadataConstants.SUBFLOW_BATCH = "__BYTECHEF_SUBFLOW_BATCH__"`, `MetadataConstants.SUBFLOW_OUTCOMES = "__BYTECHEF_SUBFLOW_OUTCOMES__"`.
- `record SubflowBatch(String jobResumeId, Map<String, Entry> entries)`, immutable, `entries` in insertion order (`LinkedHashMap` copy):
  - `record Entry(State state, @Nullable Long childJobId, Job.@Nullable Status childStatus, @Nullable String error)`; `enum State { PENDING, DONE }`
  - `static SubflowBatch pending(String jobResumeId, List<String> requestIds)`
  - `static Optional<SubflowBatch> fetch(Job job)`: present only if stored and `jobResumeId` equals the job's `JOB_RESUME_ID`
  - `void writeTo(Job job)`: copies the metadata map, puts it under `SUBFLOW_BATCH`, calls `job.setMetadata`
  - `SubflowBatch withChildJobId(String requestId, long childJobId)`: leaves a `DONE` entry unchanged
  - `SubflowBatch withDone(String requestId, @Nullable Long childJobId, Job.@Nullable Status childStatus, @Nullable String error)`: no-op if already `DONE`
  - `boolean isComplete()`
  - `List<Long> runningChildJobIds()`: `PENDING` entries that have a child id
  - Stored as plain maps (`{jobResumeId, entries: {id: {state, childJobId, childStatus, error}}}`) so job JSON stays readable without the class.

- [ ] **Step 1:** Write failing tests.
  - `SubflowBatchTest`:
    - `testPendingCreatesOnePendingEntryPerRequestInOrder`
    - `testWithDoneIsIgnoredForAnEntryAlreadyDone`
    - `testWithChildJobIdKeepsADoneEntry`
    - `testIsCompleteOnlyWhenEveryEntryIsDone`
    - `testFetchIgnoresABatchOfAnEarlierSuspend` (stored `jobResumeId` "old", job `JOB_RESUME_ID` "new" → empty)
    - `testWriteToAndFetchRoundTrip`
    - `testRunningChildJobIdsListsPendingEntriesWithAChild`
  - `AgentSubflowLinkTest`: `testFromMetadataReadsALinkWithoutRequestIdAsLegacy`, `testToMetadataWritesTheRequestId`.
  - `PendingSubflowRequestTest`: `testReadsLegacyJsonWithoutRequestId`.
- [ ] **Step 2:** Run `./gradlew :server:libs:platform:platform-workflow:platform-workflow-execution:platform-workflow-execution-api:test --tests '*SubflowBatchTest' :server:libs:platform:platform-workflow:platform-workflow-task-dispatcher:platform-workflow-task-dispatcher-api:test`. Expected: compile failure, because `SubflowBatch` and the new record components don't exist yet.
- [ ] **Step 3:** Implement the shapes above. Fix callers of the changed record constructors by passing `null` requestId (they are rewired in Tasks 2 and 7).
- [ ] **Step 4:** Run the same command, then `./gradlew compileTestJava`. Expected: PASS, and the whole build compiles.
- [ ] **Step 5:** Commit `7891 - Data shapes for batches of agent sub-workflows`.

---

### Task 2: Registering several sub-workflow calls in one suspend, with the cap

**Files:**
- Modify: `server/libs/platform/platform-ai/platform-ai-api/src/main/java/com/bytechef/platform/ai/tool/ToolSuspension.java`
- Modify: `server/libs/modules/components/workflow/src/main/java/com/bytechef/component/workflow/cluster/SubflowToolSupport.java` and its callers (`WorkflowCallWorkflowTool`, and the Call AI Agent tool if it uses `SubflowToolSupport`; otherwise apply the same change at its own suspend point)
- Modify: `ApplicationProperties.Workflow.Execution.Agent` (add `maxParallelAgentSubflows`, default 10), the app `application-bytechef.yml` files, and `WorkflowSubflowSyncExecutorConfiguration` (expose the cap the same way that config hands `maxSubflowDepth` to the sync executor)
- Test: `ToolSuspensionTest`, `WorkflowCallWorkflowToolTest`, `AiAgentChatToolTest`

**Interfaces (Produces):**
- `ToolSuspension.SUSPENDED_TOOL_RESULTS = "__BYTECHEF_SUSPENDED_TOOL_RESULTS__"`: list of markers in the continue parameters.
- `static String newSuspendedToolResult()`: marker only, no suspend side effect; prefix + UUID as today.
- `static List<String> getSuspendedToolResults(@Nullable Suspend)`: reads the list, or falls back to the single legacy key.
- `isSuspendedToolResult(String, @Nullable Suspend)` matches any marker in the list.
- `static boolean isSubflowBatch(@Nullable Suspend)`: true when `continueParameters.SUBFLOW_RESUME == true` and `PENDING_SUBFLOWS` is present.
- `DEFERRED_TOOL_RESULT_SENTINEL = "__BYTECHEF_TOOL_DEFERRED__"`, `static String deferredToolResult()`, and `static boolean isDeferredToolResult(@Nullable String)`, which tolerates JSON quoting like `isSuspendedToolResult`.
- `SubflowToolSupport.checkAgentContext` rejects only when the existing suspend is not a sub-workflow batch.
- `SubflowToolSupport.suspendForSubflow(ActionContextAware, Subflow, Map<String, ?> inputs, int maxParallelAgentSubflows)` returns `Object`:
  - Creates the marker first and uses it as the `requestId`.
  - With no suspend yet, creates the batch `Suspend(params, null)` with `SUBFLOW_RESUME=true`, `PENDING_SUBFLOWS=[request]` and `SUSPENDED_TOOL_RESULTS=[marker]`. It also dual-writes `PENDING_SUBFLOW` and `SUSPENDED_TOOL_RESULT` while the batch has exactly one entry, and removes them when a second entry is appended.
  - With an open batch, re-suspends with both lists appended.
  - At `maxParallelAgentSubflows` entries it returns the error string `"Error: at most %d sub-workflow calls can run in parallel in one turn; call the rest after these finish."` and changes nothing.
  - With `maxParallelAgentSubflows == 1` and a batch already open, it returns today's `alreadySuspendedError(...)`, so behaviour equals today's.
  - Returns the marker.

- [ ] **Step 1:** Write failing tests.
  - `ToolSuspensionTest`:
    - `testIsSuspendedToolResultMatchesEveryMarkerOfABatch`
    - `testGetSuspendedToolResultsFallsBackToTheLegacyKey`
    - `testIsDeferredToolResultMatchesTheJsonQuotedSentinel` (input `"\"__BYTECHEF_TOOL_DEFERRED__\""` → true)
  - `WorkflowCallWorkflowToolTest`:
    - `testSecondCallInARoundAppendsToTheBatch`: two `PENDING_SUBFLOWS`, two distinct markers, each request's `requestId` equals its marker
    - `testSameToolTwiceWithIdenticalInputsRegistersTwoRequests`
    - `testCallOverTheCapReturnsAnErrorAndRegistersNothing`: cap 10, 11th call, the list stays at 10
    - `testCapOfOneRejectsTheSecondCallAsToday`
    - `testBatchOfOneAlsoWritesTheLegacyKeys`
    - `testSecondEntryRemovesTheLegacyKeys`
    - `testCallIsRejectedWhenAHumanSuspensionIsPending`
  - `AiAgentChatToolTest`: `testSecondAgentCallInARoundAppendsToTheBatch`.
- [ ] **Step 2:** Run `./gradlew :server:libs:platform:platform-ai:platform-ai-api:test --tests '*ToolSuspensionTest' :server:libs:modules:components:workflow:test --tests '*WorkflowCallWorkflowToolTest' :server:libs:modules:components:ai:agent:test --tests '*AiAgentChatToolTest'`. Expected: the new tests FAIL.
- [ ] **Step 3:** Implement as specified in Interfaces.
- [ ] **Step 4:** Run the same command, then the full `test` of those three modules. Expected: PASS.
- [ ] **Step 5:** Commit `7891 - Register several sub-workflow calls of a round in one suspend`.

---

### Task 3: Human tools defer while a batch is open

**Files:**
- Modify: `ApprovalGateToolCallback.call` and `AiAgentUtilsAskUserQuestionTool` (`:server:libs:modules:components:ai:agent:utils`), and `RequestApprovalApprovalTool.of` (`:server:libs:modules:components:approval`)
- Test: `ApprovalGateToolCallbackTest`, `AiAgentUtilsAskUserQuestionToolTest`, `RequestApprovalApprovalToolTest`

**Interfaces:**
- Consumes `ToolSuspension.isSubflowBatch` and `deferredToolResult()` from Task 2.
- Each of the three tools first checks `isSubflowBatch(actionContext.getSuspend())`. If true, it returns `ToolSuspension.deferredToolResult()` without calling its delegate, sending anything, or suspending.
- `AiAgentUtilsAskUserQuestionTool`'s invocation decides it suspended by comparing the suspend before and after the delegate call (reference inequality), not by `getSuspend() != null`.

- [ ] **Step 1:** Write failing tests, one per tool.
  - `ApprovalGateToolCallbackTest`: `testDefersWithoutSendingTheRequestWhileASubflowBatchIsOpen`, which verifies the approval request is never sent and `suspend` is never called.
  - `RequestApprovalApprovalToolTest`: `testDefersWithoutPerformingWhileASubflowBatchIsOpen`.
  - `AiAgentUtilsAskUserQuestionToolTest`: `testDefersWhileASubflowBatchIsOpen` and `testReturnsTheDelegateResultWhenTheDelegateDidNotSuspend`. The second has an open batch set before a non-suspending question path, and expects the delegate's result rather than a marker.
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:components:ai:agent:utils:test :server:libs:modules:components:approval:test`. Expected: the new tests FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `7891 - Approval and question tools defer while sub-workflows are pending`.

---

### Task 4: `AgentToolSuspension` with N pending calls

**Files:**
- Modify: `server/libs/modules/components/ai/agent/src/main/java/com/bytechef/component/ai/agent/tool/AgentToolSuspension.java` (plus `AgentToolSuspensionStorage` if its serialization needs it)
- Test: `AgentToolSuspensionTest`, `AgentToolSuspensionStorageTest`

**Interfaces (Produces):**
- `record AgentToolSuspension(ConversationState conversation, List<PendingToolCall> pending)`. The compact constructor requires `pending` to be non-empty, and every `suspendedToolResult` must match exactly one tool response in the conversation.
- `record PendingToolCall(String toolCallId, String suspendedToolResult, @Nullable String requestId, @Nullable String clusterElementCallId, @Nullable String workflowNodeName)`.
- A `@JsonCreator` reads both the new shape and the legacy fields (`pendingToolCallId`, `suspendedToolResult`, `suspendedClusterElementCallId`, `suspendedClusterElementWorkflowNodeName`) into one entry.
- Serialization also writes the legacy fields when `pending.size() == 1` (dual write, with an intent comment).
- `List<Message> resumeConversation(Map<String, String> toolResultsByToolCallId)` throws `IllegalStateException` when a pending call has no result. The existing `resumeConversation(String)` stays and delegates for a single entry.
- `PendingToolCall single()` throws if `pending.size() != 1`. It is used by the human and gated paths.

- [ ] **Step 1:** Write failing tests.
  - `AgentToolSuspensionTest`:
    - `testResumeConversationPutsEachResultUnderItsToolCallId` (3 entries)
    - `testResumeConversationFailsWhenAPendingCallHasNoResult`
    - `testReadsTheLegacySingleCallJson` (a JSON literal in the old shape)
    - `testWritesTheLegacyFieldsForASingleCall`: an old-shape reader, i.e. a Map, sees `pendingToolCallId`
    - `testOmitsTheLegacyFieldsForSeveralCalls`
  - `AgentToolSuspensionStorageTest`: `testStoresAndFetchesSeveralPendingCalls`.
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:components:ai:agent:test --tests '*AgentToolSuspension*'`. Expected: FAIL or compile error.
- [ ] **Step 3:** Implement. Update the existing callers to `single()` (the manager and the action), which are rewired in Tasks 5 and 6.
- [ ] **Step 4:** Run the agent module's `test`. Expected: PASS.
- [ ] **Step 5:** Commit `7891 - Agent tool suspension holds several pending calls`.

---

### Task 5: Manager runs the whole round into one batch

**Files:**
- Modify: `.../ai/agent/tool/SuspendableToolCallingManager.java`
- Modify: `ClusterElementCallRecorder.java` (platform-component-api)
- Test: `SuspendableToolCallingManagerTest`, `ClusterElementCallRecorderTest`

**Interfaces:**
- Consumes Task 2 (`isSubflowBatch`, `getSuspendedToolResults`, `isDeferredToolResult`) and Task 4 (`PendingToolCall`).
- `ClusterElementCallRecorder` stores suspended refs per task execution as `Map<String marker, ClusterElementCallRef>`:
  - `callSuspended(long jobId, long taskExecutionId, ClusterElementCallRef ref)` keys the ref by the marker the call returned. The new overload `callSuspended(long, long, String suspendedToolResult, ClusterElementCallRef)` replaces the old one at the tool call sites.
  - `Optional<ClusterElementCallRef> findSuspendedCall(long taskExecutionId, String suspendedToolResult)`.
  - The old single-arg `findSuspendedCall(long)` stays for one release and returns the only entry.
- Manager loop, per call, by the context state before the call:
  - No suspend: execute.
  - Sub-workflow batch open: execute. A deferral sentinel in the result becomes `NOT_EXECUTED_TOOL_RESULT`.
  - Other suspend: `NOT_EXECUTED_TOOL_RESULT` without executing (today).
- After the round, it builds one `PendingToolCall` per marker, matching the tool response by `isSuspendedToolResult` and the recorder ref by marker. It fails the agent with `IllegalStateException` when:
  - a marker matches zero or more than one response;
  - a pending request has no marker;
  - a batch that was open is no longer a batch.
- The one-call path (fewer than 2 tool calls) behaves as today.

- [ ] **Step 1:** Write failing tests.
  - `SuspendableToolCallingManagerTest`:
    - `testTwoSuspendingCallsBothRunIntoOneBatch`
    - `testThreeSuspendingCallsWithOrdinaryToolsBeforeBetweenAndAfterAllExecute`: ordinary tools' results are kept and the 3 pending calls have distinct tool call ids
    - `testHumanFirstRoundStillDefersTheRest`
    - `testBatchFirstRoundDefersALaterApprovalAsNotExecuted`: the tool returns the JSON-quoted sentinel, and the response is exactly `NOT_EXECUTED_TOOL_RESULT`
    - `testRoundFailsWhenALaterToolReplacesTheBatch`
    - `testSameToolTwiceWithIdenticalInputsGetsTwoPendingCalls` (Review Focus 1)
  - `ClusterElementCallRecorderTest`: `testKeepsOneSuspendedRefPerMarker`.
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:components:ai:agent:test --tests '*SuspendableToolCallingManagerTest' :server:libs:platform:platform-component:platform-component-api:test --tests '*ClusterElementCallRecorderTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement. Rewire the tool call sites to the marker-keyed `callSuspended`.
- [ ] **Step 4:** Run the full `test` of both modules. Expected: PASS.
- [ ] **Step 5:** Commit `7891 - Run every tool call of a round and suspend once for all sub-workflows`.

---

### Task 6: Resume a batch in the agent

**Files:**
- Modify: `.../ai/agent/action/AbstractAiAgentChatAction.java` (`buildResumedRequestSpec`, `endSuspendedCall`, `suspendUntilTheApprovedToolResumes`)
- Test: `AbstractAiAgentChatActionTest`, `AiAgentChatActionTest`, `AiAgentStreamChatActionTest`

**Interfaces:**
- Consumes Task 4. `MetadataConstants.SUBFLOW_OUTCOMES` (Task 1) holds `Map<String requestId, Map<String, ?> outcome>`, each outcome being `{status, result}` or `{status, error}`.
- Resume data with `SUBFLOW_OUTCOMES`: for each pending call, the result is `JsonUtils.write(outcomes.get(requestId))`. A missing outcome throws `IllegalStateException("sub-workflow batch resumed without an outcome for request %s")`.
- Flat data with one pending call: today's path.
- Flat data with several pending calls: every call gets `JsonUtils.write(Map.of("status", "failed", "error", LOST_REQUEST_ERROR))`, using the constant moved to `SubflowRequestConstants.LOST_REQUEST_ERROR` from the launcher.
- `endSuspendedCall(AgentToolSuspension, PendingToolCall, String toolResult, @Nullable GateDecision, ActionContext)` runs once per pending call.
- `suspendUntilTheApprovedToolResumes` replaces the single entry's `requestId` with the new request's marker.

- [ ] **Step 1:** Write failing tests.
  - `AbstractAiAgentChatActionTest`:
    - `testBatchResumeBuildsOneToolResponsePerCallUnderItsToolCallId`
    - `testBatchResumeEndsEverySuspendedCall`: verify recorder `callCompleted` ×2 with the matching refs
    - `testBatchResumeFailsWithoutAnOutcomeForEveryRequest`
    - `testFlatDataWithSeveralPendingCallsAnswersEachWithLostRequestError`
    - `testFlatDataStillResumesASingleCall`
    - `testApprovedGatedSubflowToolRegistersABatchOfOne`
  - `AiAgentStreamChatActionTest`: `testStreamingBatchResumeSendsTheModelEveryToolResult`.
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:components:ai:agent:test --tests '*AiAgent*ActionTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the agent module's `test`. Expected: PASS.
- [ ] **Step 5:** Commit `7891 - Resume the agent with every sub-workflow outcome of a batch`.

---

### Task 7: Launch a batch

**Files:**
- Modify: `server/libs/modules/task-dispatchers/subflow/src/main/java/com/bytechef/task/dispatcher/subflow/event/listener/AgentSubflowLauncher.java`
- Test: `AgentSubflowLauncherIntTest` (`testIntegration`)

**Interfaces:**
- Consumes `SubflowBatch` and `PendingSubflowRequest.requestId` (Task 1). Produces children linked with `AgentSubflowLink(agentJobId, resumeId, requestId)`.
- `launchSubflow`:
  1. Reads `PENDING_SUBFLOWS`, falling back to the legacy `PENDING_SUBFLOW` as a batch of one with `requestId = null` (link without requestId, no ledger).
  2. Depth is checked once for the batch.
  3. `claimLaunch` writes `LAUNCHED_SUBFLOW_RESUME_ID` and `SubflowBatch.pending(...)` in one update.
  4. Creates each child.
  5. `recordChildJobs(agentJobId, resumeId, Map<String, Long>)` replaces #7889's `recordSubflowJob`: one versioned write of all child ids, with up to 3 attempts. If the agent is cancelled, or its resume id is consumed or changed, it stops every child it created with `jobFacade.stopJob`.
- A child that cannot be created is recorded through Task 8's `AgentJobResumer.record(agentJobId, resumeId, requestId, null, null, error)`.
- The `requestId == null` legacy launch keeps #7889's `JobSuspends.setSubflowJob` path unchanged.

- [ ] **Step 1:** Write failing tests in `AgentSubflowLauncherIntTest`. Add a rig agent workflow `PARALLEL_AGENT_WORKFLOW` whose tool registers N requests.
  - `testBatchLaunchesOneChildPerRequestWithItsRequestIdAndTheSameDepth`
  - `testTooDeepBatchLaunchesNothingAndAnswersEveryCallWithTheDepthError`
  - `testPartialLaunchFailureRecordsTheErrorAndLaunchesTheRest`
  - `testTotalLaunchFailureResumesTheAgentAtOnce` (Review Focus 3): 2 missing workflows; the agent `COMPLETED` with two failed results
  - `testRepeatedSuspendEventLaunchesTheBatchOnce`
  - `testLegacySingleRequestStillLaunchesAndResumes` (Review Focus 5)
  - `testBatchLaunchedWhileTheAgentIsCancelledStopsEveryChild`: uses the `afterLaunchReference` hook from #7889
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:task-dispatchers:subflow:testIntegration --tests '*AgentSubflowLauncherIntTest'`. Expected: the new tests FAIL. (Some can only pass after Task 8; run them again there.)
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: the launch-only tests PASS. The resume-dependent ones (`testTotalLaunchFailure...`, `testPartialLaunchFailure...`) are listed in the ledger as "pass after Task 8".
- [ ] **Step 5:** Commit `7891 - Launch every sub-workflow of a batch under one claim`.

---

### Task 8: The completion gate

**Files:**
- Modify: `AgentJobResumer.java`, `AgentSubflowResumeListener.java`; create `SubflowOutcomeReader.java` (same package; move `buildCompletedOutcome` and the failed and cancelled messages out of the listener)
- Test: `AgentJobResumerIntTest` (`testIntegration`, real `JobService` and database), `AgentSubflowResumeListenerTest`

**Interfaces (Produces):**
- `SubflowOutcomeReader.read(long childJobId, Job.Status recordedStatus) → SubflowOutcome`. It applies today's listener rules to the recorded status, so a child that was later restarted is still read as failed.
- `boolean AgentJobResumer.record(long agentJobId, String resumeId, @Nullable String requestId, @Nullable Long childJobId, Job.@Nullable Status childStatus, @Nullable String error)`:
  1. Load the job. Return false if it is not `STOPPED`, its `JOB_RESUME_ID` is not `resumeId`, or the id is consumed, except for the re-drive case in step 5.
  2. `requestId == null` → today's `resume(...)` (legacy).
  3. `withDone` for this entry. Heal: every other `PENDING` entry whose child job is terminal becomes `withDone(..., thatStatus, null)`.
  4. If complete: read every outcome with `SubflowOutcomeReader` (launch errors become `Failed(error)`), then in the same update set `CONSUMED_JOB_RESUME_ID` and remove `LAUNCHED_SUBFLOW_RESUME_ID`.
  5. `jobService.update`. On `OptimisticLockingFailureException`, reload and repeat from step 1, at most 5 attempts with 20–100 ms random sleep, then `log.error`.
  6. Only the writer that completed the ledger calls `tryClaimResume`, then `jobFacade.resumeClaimedJob(agentJobId, taskExecutionResumeId, Map.of(SUBFLOW_OUTCOMES, outcomes))`.
  - Re-drive: if the job is `STOPPED`, the ledger is complete, and the resume id is consumed but not claimed, a call repeats the outcome read and step 6.
- The listener passes the link's `requestId` and the child's status to `record`.

- [ ] **Step 1:** Write failing tests in `AgentJobResumerIntTest`. Each concurrency test runs 20 times via `@RepeatedTest(20)`.
  - `testConcurrentCompletionsResumeExactlyOnceWithEveryOutcome`: 5 entries, 5 threads released by one latch, `resumeClaimedJob` called once with 5 outcomes
  - `testDuplicateCompletionDoesNotResumeTwice`
  - `testCompletionAfterTheResumeIsIgnored`
  - `testCompletionRacingTheLaunchFailureRecordResumesOnce`
  - `testALostCompletionIsHealedByTheNextSiblingsRecord`
  - `testRetryExhaustionLogsAndLeavesTheLedgerForHealing`
  - `testCrashBetweenConsumeAndClaimIsReDrivenExactlyOnce`: make `tryClaimResume` throw once
  - `testRestartedFailedChildIsStillReadAsFailed`
  - `testLongChildKeepsTheAgentStoppedUntilItEnds` (Review Focus 2): one entry done, one child `STOPPED` suspended, no resume; then the second completes and the agent resumes once
  - `AgentSubflowResumeListenerTest`: `testPassesTheRequestIdAndStatusToTheRecorder`, `testLegacyLinkResumesImmediately`.
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:task-dispatchers:subflow:test :server:libs:modules:task-dispatchers:subflow:testIntegration --tests '*AgentJobResumerIntTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the subflow module's full `test` and `testIntegration`, including Task 7's deferred tests. Expected: PASS, with every repetition green.
- [ ] **Step 5:** Commit `7891 - Resume the agent exactly once when its whole batch has finished`.

---

### Task 9: Other metadata writers keep the ledger

**Files:**
- Modify: `server/libs/modules/task-dispatchers/suspend/src/main/java/com/bytechef/task/dispatcher/suspend/JobSuspender.java` (`suspend`, `stop`)
- Test: `JobSuspenderIntTest` (`testIntegration`)

**Interfaces:**
- `suspend` and `stop` apply their metadata changes to the freshly loaded job. On `OptimisticLockingFailureException` they reload, re-apply and retry, at most 5 attempts, so a concurrent ledger write is never lost.

- [ ] **Step 1:** Write the failing test `testConcurrentLedgerWriteDuringASuspendIsKept`. It writes a `SubflowBatch` through `jobService.update` between `JobSuspender`'s read and its save, using a spy on `JobService.getJob` that performs the write on its second call. It asserts that the ledger is present after the suspend and that the suspend succeeded.
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:task-dispatchers:suspend:testIntegration --tests '*JobSuspenderIntTest'`. Expected: FAIL (ledger lost, or `OptimisticLockingFailureException`).
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same module's `test` and `testIntegration`. Expected: PASS.
- [ ] **Step 5:** Commit `7891 - Job suspender keeps concurrent metadata writes`.

---

### Task 10: Cancelling a batch

**Files:**
- Modify: `JobResumeFacadeImpl.cancelSubflowWait` and `stopSubflowJob` (from #7889)
- Create: `AgentBatchFailureListener.java` in the subflow module's `event/listener` package, registered in `SubflowTaskDispatcherConfiguration.AgentSubflowBridgeConfiguration`
- Test: `JobResumeFacadeIntTest`, `AgentSubflowLauncherIntTest`

**Interfaces:**
- `cancelSubflowWait` collects the children to stop from `SubflowBatch.fetch(job).runningChildJobIds()`, falling back to `JobSuspends.fetchSubflowJobId` for a legacy suspend. It does this inside its transaction, before closing the suspend. It then stops each one through `stopSubflowJob`, and one failing child does not prevent the others.
- `AgentBatchFailureListener` listens for `JobStatusApplicationEvent` with `FAILED` for a job whose ledger still has its live resume id. It consumes the resume id with a versioned update, then calls `jobFacade.stopJob` for each running child that is `STARTED` or `CREATED`. A suspended child is cancelled through `JobResumeFacade.cancelApproval` or `cancelSubflowWait` when a `JobResumeFacade` bean is present (`ObjectProvider`).

- [ ] **Step 1:** Write failing tests.
  - `JobResumeFacadeIntTest`:
    - `testCancelSubflowWaitStopsEveryRunningChildOfABatch`: 3 entries (one DONE, two PENDING with children STARTED); stop events for exactly the two
    - `testCancelSubflowWaitCascadesThroughAChildAgentWithItsOwnBatch`
    - `testOneChildFailingToStopDoesNotKeepTheOthersRunning`
  - `AgentSubflowLauncherIntTest`:
    - `testStoppingTheAgentThroughTheStopPathEndsEveryChildAndNeverResumes`: the rig calls `cancelSubflowWait` via a `JobResumeFacadeImpl` wired to the rig's services, or the closest real path the rig allows (record which one in the ledger)
    - `testFailedAgentStopsItsRunningChildren`
- [ ] **Step 2:** Run `./gradlew :server:libs:platform:platform-workflow:platform-workflow-execution:platform-workflow-execution-service:testIntegration --tests '*JobResumeFacadeIntTest' :server:libs:modules:task-dispatchers:subflow:testIntegration`. Expected: the new tests FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `7891 - Cancelling or failing the agent stops every sub-workflow of its batch`.

---

### Task 11: End to end and SSE

**Files:**
- Test: `AiAgentChatActionIntTest` (agent module, `testIntegration`); `SseStreamApplicationEventListenerTest` (platform-coordinator, `test`)
- Modify: release notes / `CHANGELOG` entry if the repo keeps one; otherwise the PR body carries the rolling-deploy note

- [ ] **Step 1:** Write the tests.
  - `AiAgentChatActionIntTest.testShortAndLongSubflowInOneRoundResumeOnceWithBothResults`: one child completes at once, the other suspends and is resumed by the test. Assert the agent's final conversation has both results under the original tool call ids, with no `_deferred` ids, and exactly one agent resume.
  - `SseStreamApplicationEventListenerTest.testOneAwaitingSubflowEventPerBatch`.
- [ ] **Step 2:** Run `./gradlew :server:libs:modules:components:ai:agent:testIntegration --tests '*AiAgentChatActionIntTest' :server:libs:platform:platform-coordinator:test --tests '*SseStreamApplicationEventListenerTest'`. Expected: PASS. These lock in behaviour built by Tasks 1–10; if one passes before Task 10 is merged, note it, otherwise fix the code, not the test.
- [ ] **Step 3:** Run `./gradlew :server:libs:modules:task-dispatchers:subflow:check :server:libs:modules:components:ai:agent:check :server:libs:modules:components:workflow:check`. Expected: PASS, with spotbugs and checkstyle clean.
- [ ] **Step 4:** Commit `7891 - End-to-end test of parallel agent sub-workflows`.
