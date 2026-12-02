# Parallel suspending tool calls for the AI agent

## Intent

An AI agent (`aiAgent` / `chat`, `streamChat`) can run only one suspending tool call per model round. Call Workflow
and Call AI Agent pause the agent job, run a sub-workflow as a child job and resume the agent with its result. When
the model asks for two of them in one reply, `SubflowToolSupport.checkAgentContext` rejects the second ("another tool
already suspended the agent in this turn"), `SuspendableToolCallingManager` marks the rest of the round
`NOT_EXECUTED`, and `DeferredToolCallReplay` re-issues those calls one resume later. The sub-workflows therefore run
one after another, and the model sees `_deferred` call ids.

This design gives the standard agent behaviour: every tool call of a round runs, all sub-workflows of the round start
together, and the agent resumes once, when every one of them has finished, with each result attached to its own tool
call id. A sub-workflow may take milliseconds or days.

## Goals

- N sub-workflow tool calls in one round produce N child jobs that run concurrently and one agent resume.
- Each tool response carries the outcome of its own child (result or error), under the original tool call id.
- Non-suspending tool calls of the same round run immediately, whatever their position in the round.
- Exactly one resume per batch under concurrent child completions and duplicate event delivery.
- Agent jobs that are suspended in the current single-request format when the change is deployed still resume.

## Non-goals

- Batching human suspensions (approval gate, Request Approval, Ask User Question). One per round, as today.
- Running tool calls of a round on several threads. Calls still execute one at a time; a suspending call only
  registers a request, so "start together" means "launched together when the round ends".
- An overall deadline for a waiting agent (decision 2): a sub-workflow that needs a limit sets its own.
- Synchronous jobs (`SubflowSyncExecutor.isSyncJob`): the tools already run inline there and never suspend.

## Approaches considered

**A. One batch suspend, engine-side completion gate (recommended).** The round registers N requests in one
`Suspend`. The launcher starts N children. A ledger in the agent job's metadata records each child's terminal state;
the write that completes the ledger also claims the resume. Wall-clock time is the slowest child, the agent task runs
twice (suspend, resume), and the model sees one ordinary round. Cost: a new data shape in four modules and a
concurrent gate that must be proven.

**B. Chained sequential suspends.** Keep one request per suspend and replay the rest automatically, which is
almost what exists. Smallest change, no gate. Rejected: total time is the sum of the children, which is unusable when
each waits days for an approval; every link costs a full agent resume (conversation reload, tool rebuild); tool call
ids are rewritten.

**C. Launch all, resume the agent on every completion and re-suspend until all are in.** The agent itself is the
gate. Rejected: every re-suspend issues a new `JOB_RESUME_ID`, which invalidates the link the still-running siblings
carry, and it costs N worker wake-ups that each load the whole conversation.

**D. Variant of A with a stateless gate** (on each completion, read the status of all children instead of recording
anything). Rejected: two children that finish at the same moment can each see the other as still running, and then
nobody resumes the agent. A recorded ledger under the job's `@Version` cannot miss a wake-up.

## Data model

Correlation key. A tool does not know its tool call id when it registers; today the id is found afterwards by
matching the random marker the tool returned (`ToolSuspension.suspendedToolResult`). The batch keeps that: every
suspending call gets its own marker, used as its `requestId`; `SubflowToolSupport` creates the marker first and then
the request (today it is the other way round). The engine only ever sees request ids; the agent side owns the
`requestId -> toolCallId` mapping.

| What | Where | Shape |
| --- | --- | --- |
| Pending requests | `Suspend.continueParameters`, new key `PENDING_SUBFLOWS` | list of `PendingSubflowRequest(requestId, workflowId, inputsName, inputs)` |
| Markers | `Suspend.continueParameters`, new key `SUSPENDED_TOOL_RESULTS` | list of markers; `isSuspendedToolResult` matches any of them |
| Agent state | `AgentToolSuspension` (via `AgentToolSuspensionStorage`) | `conversation` + `pending: [{toolCallId, suspendedToolResult, requestId, clusterElementCallId, workflowNodeName}]` |
| Child link | child job metadata, `AgentSubflowLink` | `(agentJobId, agentJobResumeId, requestId)` |
| Ledger | agent job metadata, new key `SUBFLOW_BATCH` | `{resumeId, entries: {requestId: {state: PENDING or DONE, childJobId?, childStatus?, error?}}}` |
| Resume data | `resumeClaimedJob(..., data)` | `{SUBFLOW_OUTCOMES: {requestId: {status, result or error}}}` |

The ledger holds states and ids only, never results. A `DONE` entry with a `childJobId` means "read the outcome from
that job, as it was when recorded" (`childStatus` keeps the terminal status, so a failed child that a user later
restarts is still read as failed); a `DONE` entry with an `error` is a launch failure. Results are read from the child jobs (the logic
`AgentSubflowResumeListener` has today) by whoever wins the resume, so job metadata stays small however large the
outputs are. The new link and ledger keys join `SubflowRequestConstants.AGENT_LINK_KEYS` so they are stripped from
grand-children like the existing ones.

A batch is capped by a new property next to `max-subflow-depth` (proposed `max-parallel-agent-subflows`, default 10).
A call over the cap gets an error tool result at registration and nothing is launched for it. `SubflowToolSupport`
is static and cannot read properties, so the manager puts the cap into the agent context it already passes to the
tools.

## Round execution

`SuspendableToolCallingManager` keeps executing calls one at a time, in model order, and classifies the context
before each call:

- No suspend yet: execute.
- A sub-workflow batch is open: execute. A non-suspending tool returns its result. A sub-workflow tool passes
  `checkAgentContext` (which now rejects only when the existing suspend is *not* a batch) and
  `suspendForSubflow` appends its request and marker to the existing `Suspend` instead of overwriting it.
- A human suspension is pending: do not execute, answer `NOT_EXECUTED` (today's behaviour).

Stated restriction: **a round holds either one human suspension or one batch of sub-workflow suspensions, decided by
the first call that suspends.** The manager cannot tell beforehand whether a tool will ask a human, and those tools
have side effects before they suspend (the approval gate sends its request) and overwrite the suspend. So the three
human tools (`ApprovalGateToolCallback`, `RequestApprovalApprovalTool`, `AiAgentUtilsAskUserQuestionTool`) check
first: if a batch is open they return a **deferral sentinel** without side effects. The manager, not the tool, turns
the sentinel into `NOT_EXECUTED`, matching it after removing JSON quoting: Request Approval goes through
`FunctionToolCallback`, which quotes string results, so an exact `equals` on `NOT_EXECUTED` in
`DeferredToolCallReplay` would never match and the approval would never be re-issued. The sentinel lives in a module
the approval component and the agent module both see (picked in the plan; `Suspend`'s module is the candidate).
`AiAgentUtilsAskUserQuestionTool` today infers "I suspended" from `getSuspend() != null`, which is already true when a
batch is open; it compares the suspend before and after its own call instead. `DeferredToolCallReplay` stays for exactly
these mixed rounds and for rounds led by a human suspension; a round of only sub-workflow and ordinary tools no
longer produces any deferred call. A gated Call Workflow tool counts as a human suspension first; after approval it
registers a batch of one through the existing `suspendUntilTheApprovedToolResumes` path, which replaces the pending
entry's `requestId` with the new request's.

Invariants the manager enforces after the round, failing the agent loudly otherwise:

- every marker in the suspend matches exactly one tool response, and every pending request has a marker
  (replaces `findSuspendedToolCallId`'s "more than one" error);
- a batch that was open is still a batch (no later tool replaced the suspend with something else).

`ClusterElementCallRecorder` keeps one suspended call ref per call instead of one per task execution, so each pending
entry gets its own ref and each is closed with its own result on resume. The batch `Suspend` has `expiresAt = null`
and `SUBFLOW_RESUME = true`, as now, so `JobSuspender`, `JobSuspends.isSuspendedForSubflow` and the external-resume
block in `JobResumeFacadeImpl` need no change.

## Launch

`AgentSubflowLauncher` keeps its trigger (agent job `STOPPED` + suspended) and its skip checks.

1. Read `PENDING_SUBFLOWS`. A missing or unreadable list on a sub-workflow suspend resumes the agent with
   `LOST_REQUEST_ERROR` for every pending call, as today for one.
2. Depth is checked once: every child is at `agent depth + 1`. Too deep fails the whole batch with `tooDeepError`
   and launches nothing.
3. One claim, as today: a single versioned update writes `LAUNCHED_SUBFLOW_RESUME_ID` **and the full ledger with all
   N entries `PENDING`**. Losing the optimistic lock means another node launches. Because all entries exist before
   any child does, a child that finishes instantly cannot find the gate closed early.
4. Create the N children with `createPrincipalLinkedJob`, each linked by `requestId`.
5. Record each child job id in its ledger entry (one versioned write, retried on a lock conflict like the gate; an
   entry a completion already set `DONE` keeps its state). Cancellation needs these ids for children still running.
   The same write re-checks the agent: if it was cancelled or the ledger's resume id was consumed while step 4 ran
   (up to 10 creations, each with several lookups), the launcher stops every child it created. A cancel therefore
   never leaves an unstopped child behind, whichever of the two finishes first.

Partial launch failure: a child that cannot be created is recorded as `DONE` with a "could not start sub-workflow"
error through the same recorder completions use. Siblings are not cancelled; the agent resumes when the rest finish
and the model gets an error for that call and results for the others. If every launch fails, the last record closes
the gate and the agent resumes at once.

Launch stays at-most-once: a crash between the claim and a `createPrincipalLinkedJob` leaves that entry `PENDING`
for good. This gap exists today for the single child; double-launching a workflow with side effects is worse. The
ledger makes such a batch detectable by a later sweeper, which is not part of this change.

## Completion gate

`AgentSubflowResumeListener` keeps reacting to a linked child reaching `COMPLETED`, `FAILED`, `CANCELLED` or a
non-suspended `STOPPED`. Instead of resuming, it calls the recorder (the reworked `AgentJobResumer`):

1. Load the agent job. Stop if it is not `STOPPED`, if its `JOB_RESUME_ID` is not the link's, or if that id is
   already consumed.
2. If the entry is `PENDING`, set it `DONE` with the child job id (or the launch error). If it is already `DONE`,
   change nothing: duplicate events are no-ops.
   The same update also marks `DONE` every other `PENDING` entry whose child job is already terminal, so one lost or
   retry-exhausted completion event is healed by the next sibling's record.
3. If every entry is now `DONE`, the closer first reads every entry's outcome from its child job, then the **same
   update** sets `CONSUMED_JOB_RESUME_ID` and removes
   `LAUNCHED_SUBFLOW_RESUME_ID`. The ledger stays (it names its `resumeId`, so a later suspend ignores it) until the
   next batch overwrites it.
4. `jobService.update`. On `OptimisticLockingFailureException` reload and repeat from 1, a bounded number of times
   with jitter, then log an error.
5. Only the caller whose update closed the gate continues: `tryClaimResume` (atomic `STOPPED -> STARTED`), then
   `resumeClaimedJob` with the `SUBFLOW_OUTCOMES` map read in step 3. Nothing slow runs between the claim and the
   resume.

Why this is exactly once: the transition "last entry becomes `DONE`" and the consumption of the resume id are one
versioned write, so of any number of concurrent completions exactly one performs it; all others either retry onto
a newer version and find nothing left to close, or stop at step 1. `tryClaimResume` remains as the second, atomic
guard against anything else that moves the job.

Re-drive: a crash between the consuming write and the claim leaves the agent `STOPPED` with a complete ledger and a
consumed resume id. Any later event for that agent (a duplicate completion, the launcher's trigger) that finds this
state repeats steps 3 (read outcomes) and 5; `tryClaimResume` makes the repeat safe. A crash after the claim leaves the
job `STARTED`, the same window that exists today between claim and resume, now without file reads inside it.

Other writers of the agent job's metadata must not drop the ledger. `JobSuspender.stop` builds metadata from an
earlier read and saves after a reload, and `JobSuspender.suspend` is an unretried versioned write; both start merging
the batch keys from the freshly loaded job and retry on a lock conflict, since ledger writes now race with them on
agents that run parallel branches.

If a child never finishes, the agent waits, as it does today for one child. What bounds the wait is what bounds the
child: its own suspend expiries (approvals, waits) and failures end it, and a cancelled or stopped child is recorded
as a failed outcome so the gate still closes. No new timeout is introduced (decision 2).

## Cancellation

The normal stop path cannot stop a suspended job. `JobApiController.stopJob` tries `cancelApproval`, which only
handles a job waiting on an approval, and otherwise publishes a `StopJobEvent`; `TaskCoordinator.onStopJobEvent` calls
`JobServiceImpl.setStatusToStopped`, which asserts `STARTED` or `CREATED` and throws for a suspended (`STOPPED`) job,
before any `JobStatusApplicationEvent` is published. So today stopping an agent that waits on even one sub-workflow
does nothing: the request returns 204 and the agent later resumes. That bug is fixed first, on its own, for the
single-request case (#7889); this design extends the same path to batches (decision 1).

New `JobResumeFacade.cancelSubflowWait(jobId)`, modelled on `cancelApproval`, called by `stopJob` after
`cancelApproval` and before the `StopJobEvent`:

1. In one transaction, if the job is suspended for sub-workflows (`JobSuspends.isSuspendedForSubflow`): consume its
   resume id, set `CANCELLED` and the end date, and publish `JobStatusApplicationEvent` after commit. Otherwise return
   false and let the next path handle the job.
2. After commit, stop every ledger entry that is not `DONE` and has a child job id, through one helper that picks the
   path by the child's state: waiting on an approval → `cancelApproval`; suspended for sub-workflows →
   `cancelSubflowWait` (so a child agent waiting on its own batch cascades to the grandchildren); `STARTED` or
   `CREATED` → `StopJobEvent`; already terminal → nothing. The helper is the one `stopJob` itself now uses.

A legacy single-request suspend (no ledger) is handled the same way through its child link: the child is found by
the `PENDING_SUBFLOW` launch record.

If the agent job fails while it waits (a parallel branch fails; this path does publish `JobStatusApplicationEvent`
with `FAILED`), a listener runs step 2 for its ledger. Children's later completions stop at step 1 of the gate because
the resume id is consumed. Children created while the cancel runs are stopped by the launcher's step 5.

## Resume

`buildResumedRequestSpec` is shared by `AiAgentChatAction` and `AiAgentStreamChatAction`, so one change covers both.

- Resume data with `SUBFLOW_OUTCOMES`: for each pending entry, the tool response is `JsonUtils.write` of that
  entry's outcome (`{status, result}` or `{status, error}`), the same JSON a single call produces today.
  `AgentToolSuspension.resumeConversation` takes a `requestId -> toolResult` map and replaces each placeholder by tool
  call id. A pending entry with no outcome fails the resume; it means the gate was bypassed.
- Flat resume data (a human answer, a gate decision, or a legacy sub-workflow outcome): applied to the single pending
  entry, exactly the current path. With several pending entries and flat data (an old listener during a rolling
  deploy), see Backward compatibility.
- `endSuspendedCall` runs once per pending entry with that entry's call ref and result.
- `DeferredToolCallReplay.of` still runs afterwards; in a pure sub-workflow round it finds nothing to replay.

## Backward compatibility

- **Agents suspended before deploy.** A stored `AgentToolSuspension` with the old fields (`pendingToolCallId`,
  `suspendedToolResult`, call ref) deserializes into one pending entry. Their children carry a link without
  `requestId` and the agent job has no ledger: the listener then takes the legacy path and resumes immediately with
  the flat `{status, result|error}` data, which the agent applies to its single entry.
- **Suspended but not yet launched at deploy.** The launcher falls back to the single `PENDING_SUBFLOW` key and
  treats it as a batch of one.
- **Mixed versions during a rolling deploy.** For a batch of one, the new code also writes the legacy
  `PENDING_SUBFLOW` and `SUSPENDED_TOOL_RESULT` keys, and the stored `AgentToolSuspension` also carries the old
  `pendingToolCallId`, `suspendedToolResult` and call ref fields whenever it has exactly one pending entry (human
  suspensions included); otherwise an old worker resuming it fails with "stored by a different version". So an old
  launcher, listener and agent handle a batch of one end to end.
- A batch of more than one must not meet an old node. An old **launcher** would find no `PENDING_SUBFLOW` and resume
  with `LOST_REQUEST_ERROR` (an error, not a stuck job), but an old **listener** resumes on the first child's
  completion with flat `{status, result|error}` data that does not say which call it belongs to; work a sibling
  already did (a booking) would be reported to nobody. So a rolling deploy runs with
  `max-parallel-agent-subflows: 1` until every node runs the new version, then raises it (default 10, decision 3).
  With the cap at 1 the behaviour is today's. This goes in the release notes. If an old listener resumes a batch
  anyway, the new agent answers every pending call with `LOST_REQUEST_ERROR` rather than guess.
- The dual writes are removed one release later.

## Streaming and SSE

`awaitingSubflow` is derived in `SseStreamApplicationEventListener` from `JobSuspends.isSuspendedForSubflow` when the
job stops suspended. A batch sets the same `SUBFLOW_RESUME` flag once, so the event is emitted once per batch and the
client contract is unchanged. The streaming resume emits the tool-execution events of all N calls when the batch
resumes, not as each child ends. No count of pending sub-workflows is added to the event. The resume event now carries N tool outputs; clients
that render tool results already handle several per round.

## Test strategy

Extend:

- `SuspendableToolCallingManagerTest`: two and three suspending calls in a round; ordinary tools before, between and
  after them all execute; human-first round still defers; batch-first round defers a later human tool; overwritten
  batch fails.
- `WorkflowCallWorkflowToolTest`, `AiAgentChatToolTest`, `ToolSuspensionTest`: second registration appends; several
  markers; cap exceeded; rejection when a human suspension is pending.
- `AgentToolSuspensionTest`, `AgentToolSuspensionStorageTest`: N pending entries, results matched by tool call id,
  missing outcome fails, old JSON shape still reads.
- `AbstractAiAgentChatActionTest`, `AiAgentChatActionTest`, `AiAgentStreamChatActionTest`: batch resume builds N tool
  responses and closes N call refs; flat data still serves the single-entry path; approved gated sub-workflow tool.
- `AgentSubflowLauncherIntTest`: N children with distinct request ids and equal depth; too deep fails all; partial
  and total launch failure; duplicate suspend event launches once; legacy single key.
- `AgentSubflowResumeListenerTest`, `AgentSubflowLinkTest`, `SseStreamApplicationEventListenerTest`: link with and
  without `requestId`, legacy immediate resume, one `awaitingSubflow` event per batch.

New, proving the gate (`AgentJobResumerIntTest`, real `JobService` and database, repeated runs):

- N threads released by one latch each record a different child: `resumeClaimedJob` is called exactly once, with N
  outcomes, and the ledger is complete.
- The same completion delivered twice, and a completion delivered after the resume: no second resume.
- Completions racing the launcher's failure record, and a child finishing before the launcher returns.
- Stop through the real `JobApiController.stopJob` → facade → coordinator path, for a suspended agent and for a
  suspended child (a child agent on its own batch, a child waiting on an approval): every child and grandchild ends,
  the agent never resumes. A test that only publishes the status event would pass while the real path is broken.
- Cancel between launch steps 3, 4 and 5: no child is left running.
- Crash or exception between the consuming write, the claim and the resume; re-drive resumes exactly once.
- Retry exhaustion and a lost completion event: the next sibling's record heals the ledger.
- A concurrent `JobSuspender` write during ledger writes keeps the ledger.
- Old listener with a new batch of two; old worker reading a new `AgentToolSuspension` of one entry.
- A JSON-quoted deferral from Request Approval in a batch round is replayed after the batch.
- One end-to-end test in `AiAgentChatActionIntTest`: a short and a long child in one round, the agent resumes after
  the long one with both results under the right tool call ids.

## Decisions (product owner, 2026-12-02)

1. Stopping, cancelling or failing the waiting agent job stops its still-running sub-workflows (see Cancellation).
2. No overall deadline: the agent waits as long as the sub-workflows take. A sub-workflow that needs a limit, such
   as an approval, sets its own timeout and returns an error result.
3. Cap of 10 parallel sub-workflows per round (`max-parallel-agent-subflows`); a call over the cap gets an error tool
   result.
4. A sub-workflow that fails early does not resume the agent; it waits for the others, so results of sibling calls
   that already did their work are not lost.
5. In a mixed round, a human-approval tool that follows a sub-workflow call is deferred until the batch has
   finished. Accepted.
