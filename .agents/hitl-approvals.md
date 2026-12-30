<!-- Extracted from CLAUDE.md so the agent-facing reference does not sit in every prompt.
     Load this when working on the approval step, a delivery channel, interactivity, the resume contract,
     the approval monitors, or approval-task rows. -->

# HITL approvals

User docs: `docs/content/docs/platform/automation/build/workflows/human-in-the-loop.mdx` (including the Approval
Tasks inbox section). Load-bearing pieces:

- **Two primitives, disjoint jobs.** **Approval** is a decision: resume data carries a boolean `approved`, plus
  `comment` (valid on BOTH outcomes) and `approvedBy`. **AskUserQuestion** (`aiAgentUtils` `askUserQuestion` tool)
  is LLM clarification and resumes with `STREAMING_RESUME`. Typing in chat NEVER resolves an approval.
  A reply typed in Slack, Telegram, WhatsApp, Discord or Microsoft Teams can answer a question, never an approval or a form.
  In a streamed chat (`STREAMED_EXECUTION` on the job) a question is asked in the chat and the tool's channels are
  ignored. When a chat's connection is gone before the question arrives, `SseStreamBridgeRegistry` resumes the run
  without an answer.
  In any other run that can pause, the tool delivers over its own `APPROVAL_CHANNELS` children
  (`AiAgentUtilsAskUserQuestionTool.askOverChannels`) with `requestKind: QUESTION`, and suspends once at least one
  channel delivered. A channel whose `questionTriggerName` is set is used only in runs of that trigger; a schedule's
  `questionChannel` (`AiAgentWorkflowUtils`, checked when the agent is published in
  `AiAgentFacadeImpl.validateQuestionChannel`) is added that way, and so is the conversation of a Slack, Telegram,
  WhatsApp, Discord or Microsoft Teams Bot agent (see "Questions in a Slack conversation" and the sections after it). Slack (`SlackQuestionBlocks`, `signingSecret`),
  Telegram (`TelegramQuestionKeyboard`, `webhookSecretToken` or `answeredThroughTrigger`), Discord (`DiscordQuestionComponents`, public key or `answeredThroughTrigger`) and
  the Microsoft Teams Bot (`MicrosoftTeamsBotCards`) show supported fields in the message, and WhatsApp shows one
  single-choice question as buttons or a list (`WhatsAppQuestionChoices`, `appSecret`); anything they cannot show,
  and every other channel, links to the hosted form. Editor runs, synchronous runs and subagents never use the channels.
  A called agent (`WorkflowCallAiAgentTool`) runs synchronously when its caller is synchronous or an editor run that
  cannot pause, so it does not ask. In a pausable test run it asks in the test chat. Otherwise its child job copies the caller's metadata (`SubflowChildJobLauncher`; `STREAMED_EXECUTION`
  and `SYNC_EXECUTION` are not among `AGENT_LINK_KEYS`) and gets its own trigger name. So under a streamed chat or a
  synchronous caller it uses no channels, and it cannot ask in the caller's chat either, because its question event carries
  its own job id and the chat's SSE bridge is registered for the caller's (`SseStreamBridgeRegistry`). An approval or a
  form of a called workflow does reach that chat, see "Called workflows of a streamed chat". Otherwise it uses
  only channels on its own tool without a `questionTriggerName`: a schedule's `questionChannel` and a Slack
  conversation do not carry over.
  With no channels, or when
  every channel fails, the model is told so and the run does not suspend.
  A question suspend sets `QUESTION_RESUME`, never `APPROVAL_RESUME` (read it with `JobSuspends.isAwaitingQuestion` and
  `isSuspendedForQuestion`). An expired question does not fail the run: it resumes with no data and the agent gets
  `NO_HUMAN_RESPONSE_TOOL_RESULT` (`JobResumeFacadeImpl.failIfApprovalExpired` returns early for it). An approval link
  does not resolve a question, and a restart of a run that waits on one answers 409 (`JobApiController`).
- **Ask and Wait is the third request.** `wait/v1/askAndWait` (`WaitAskAndWaitAction`) delivers with
  `requestKind: FORM` and suspends with `QUESTION_RESUME` like a question. It fails without channels, when every
  channel fails, or when Who Can Answer leaves nobody reachable. An expired one continues the run with
  `answered: false`. `ApprovalChannelFunction.isAnswerRequest` covers QUESTION and FORM. A question or form never
  carries `approved`: an `approved` press on one is refused ("This request cannot be approved or discarded here.
  Open it on the page instead."), and question answers on an approval resolve to `INVALID_ID`.
- **The approval step** is `approval/v1/requestApproval` (`RequestApprovalApprovalAction`) plus the same action
  as an agent TOOLS element (`RequestApprovalApprovalTool`, same component). Both take `APPROVAL_CHANNELS`
  children (`ApprovalComponentDefinition`). Expiry comes from `expiresIn`/`expiresInUnit` (HOURS/DAYS); blank means
  `ActionContextAware.DEFAULT_APPROVAL_EXPIRY` (60 days). The suspend's continue parameters carry `formUrl`,
  `approvalRaisedAt` and `APPROVAL_RESUME=true`. The tool also stores its own inputs under
  `APPROVAL_FORM_PARAMETERS`, because otherwise the form would be built from the agent's parameters. In editor runs that
  are not pausable the action suspends but skips delivery, and the tool neither delivers nor suspends: it returns a
  "cannot be approved in the editor" result. See "Pausable editor test runs" for the others. `resumePerform` always
  outputs `comment` and `approvedBy` as strings (`""` when absent or the approver is unknown), so later steps can
  reference them.
  An action with no channels fails, except in editor runs. `WorkflowValidator` warns about it, and about an Ask and
  Wait step with no channels, on the step.
  The older `approval-link` component and `waitForApproval` dispatcher take a separate path (`ApprovalId`,
  `JobResumeFacade.resumeApproval`).
- **Pausable editor test runs.** The editor's Chat panel and the Agents page test chat start a test run with
  `pausable: true`. The run stays in memory (`PausedTestRuns`, 10 minutes after the last access) and is resumed through
  `POST /internal/workflow-tests/{jobId}/resume` by the user who started it.
  - An AI agent Playground turn runs as a one-task pausable editor test run. It is resumed through
    `POST /internal/ai-agent-tests/{testId}/resume`, where `testId` is the job id, under the same rules: same user, in
    memory, 10 minutes, same bodies. A paused Playground run keeps the model, prompt and tools it paused with, so edits
    made while the card is open apply from the next message.
  - The gate, `requestApproval` (step and tool), `askAndWait` and `askUserQuestion` check
    `ActionContextAware.isPausableTestRun()` and suspend with a `TEST_RUN_INTERACTION` map (`TestRunInteractions`),
    which the engine sends to the test chat. No link is created, no channel runs, and `formUrl` and `APPROVAL_RESUME`
    are not set.
  - The run pauses only on a suspend that carries that map. The other Wait actions complete as in any other test run
    and keep using their saved `resumed` sample output; `approval/`, `aiAgent/` and `wait/*/askAndWait` steps ignore
    theirs.
  - The map names the configured channels, so the card can say where a deployed run sends the request. Channels marked
    `fallback` are left out unless every channel is one.
  - The map also carries the form `inputs`, so the card renders `ApprovalForm` from it instead of fetching the form.
    `TestWorkflowExecutorImpl` checks an answer with `ApprovalFormInputs`, as a deployed run does. An approval with a
    missing or invalid input answers 400 (`INVALID_APPROVAL_INPUT`) and the run stays paused.
  - Ask and Wait uses the same event with `requestKind` `FORM`. Its answer has no `approved`: it is checked with
    `QuestionFormInputs.resolveForm`, which drops undeclared keys, and gets `answered` `true`.
  - A File input is submitted as `{name, content}` with base64 content, on every card and on the hosted form
    (`encodeApprovalFiles`), because AI Hub sends the answer through GraphQL. `ApprovalFormInputs` accepts at most 10 MB
    and stores the file only once the whole answer is valid. A map without `content`, such as a reference to a stored
    file, is refused.
  - Rule-raised approvals never pause a test run. A tool behind both a gate and an Agent Rule pauses at the gate and,
    after Approve, gets the rule's `EDITOR_ENVIRONMENT_RESULT` (`RuleEnforcingToolCallback`).
  - A workflow or agent that a `subflow` or `callAiAgent` step calls pauses the whole run, at any depth.
    `SubflowChildJobLauncher` keeps the flag on the child job and adds `TEST_RUN_ROOT_JOB_ID`. The root job stays
    STARTED: `JobSyncExecutor` ends its wait with `AwaitedJob.pausedChildJob`, which it looks up in the job tree.
    The events and endpoints use the root's job id, `resumeId` is the child's, and `workflowLabel` names the called
    workflow. Several paused jobs are answered one after the other. The other branches keep working while a card
    waits. When the run ends meanwhile, answering the card returns 410.
  - A workflow or agent that an agent calls through the `callWorkflow` or `callAiAgent` tool pauses the run too. The
    agent suspends for the child job (`SUBFLOW_RESUME`), as in a deployed run, and `AgentJobResumer` resumes it when the
    child ends. `TestRunChildJobPrincipalFactory` starts the child: it sets the agent's suspended task as the parent
    task, so the run finds the child in its job tree, and passes on the flags of the run.
    `SubflowJobStatusEventListener` skips a job with an `AgentSubflowLink`, because its result goes to the agent.
  - An agent that waits for a child is neither ended nor paused for the user, so no card is shown for the wait itself.
    An approval that the agent asks for in the same turn, or that another branch of its job asks for, is shown after
    the agent resumes. A child that fails gives the agent an error outcome. If the child fails while its card is open,
    the run is stopped instead and answering the card returns 410.
  - The tools of a subagent and of an `aiAgent` element used as a tool do not pause. `buildNonSuspending` builds a
    subagent's tools with `ActionContextAware.withoutTestRunPause()`, so `callWorkflow` and `callAiAgent` run in place.
    An `aiAgent` element passes its tools a context that is not `ActionContextAware`, with the same result.
  - A stop of an editor test run also stops the called workflows that still work and the other branches of a paused
    job.
  - `askUserQuestion` also asks when the test runs the non-streaming `aiAgent/v1/chat`. A deployed run of that action
    has no event transport, so there the tool asks over its channels, or tells the model that nobody can answer when it
    has none.
- **A waiting run has the status `WAITING`, and only a `WAITING` run can be resumed.** `STOPPED` means stopped: nothing
  resumes it by itself. `CANCELLED` means stopped before it started. Decide on the status (`SuspendedJobs.isSuspended`),
  never on the resume id in the metadata, which stays after the wait ends. A synchronous run that cannot pause ends
  as STOPPED when it reaches a wait.
- **The suspend is recorded when it happens.** `SuspendTaskCompletionHandler` writes the whole `Suspend`
  (`expiresAt` + continue parameters) to the suspended task execution's `suspend` metadata. It also copies
  `APPROVAL_RESUME`/`STREAMING_RESUME`/`SUBFLOW_RESUME` and `TASK_EXECUTION_RESUME_ID` onto the job. Read them only
  through `JobSuspends`: `isAwaitingApproval` (WAITING + resume id + approval flag) and `isSuspendedForApproval`
  (the flag alone, any status). Read expiry and raised-at through `SuspendUtils`. `SuspendTaskExecutionPostOutputProcessor`
  schedules a one-time timer at `expiresAt`.
- **Links.** `ActionContextAware.getApprovalLinks(expiresAt)` returns `ApprovalLinks`:
  - a signed resume id whose TTL is the expiry plus `ApprovalFormUrls.APPROVAL_TOKEN_TTL_MARGIN` (1h);
  - `resumeUrl` = `/job/resume/{token}`;
  - `formUrl` = `/resume/{token}`;
  - `shortResumeId`, `ApprovalTokens.toShortToken` of the signed resume id: the version, expiry, job id, UUID and
    tenant id packed into bytes with a 12-byte HMAC (keyed apart from the long token's) and base64url-encoded, at
    most 62 characters. `ApprovalChannelFunction.SHORT_RESUME_ID` hands it to Telegram and Discord, whose button
    payload (`ApprovalButtonPayload`, `<shortId>:a|:d`) cannot hold the signed token; `parseShortToken` checks the
    HMAC against the active and previous secrets and the expiry, then re-signs the long token. Nothing is stored.

  Without a signing secret, or when the packed id would not fit, the id is null and channels fall back to form links.
  The anonymous `POST /approval/short-token` shortens a valid signed token for external callers.
- **Channel fan-out is best-effort.** `deliverToChannels` tries every channel and fails the step only when every
  channel fails, and the step error lists each channel's root cause. `ClusterElementDefinitionServiceImpl.executeApprovalChannel`
  counts deliveries in `bytechef_approval_request` and failures in `bytechef_approval_delivery_failure`; a delivery whose input
  carries an answer request kind (QUESTION or FORM) counts in `bytechef_question_request` and `bytechef_question_delivery_failure` instead.
  `executeApprovalChannel` is also the one place that refuses a channel of a disabled component (component policy), so
  every loop sees a disabled channel, or a check that failed, as a failed delivery, and the metrics count it as one.
  The required approval task of a component rule and the default chat card of a gate have no other channel, so there
  the request fails and the tool never runs.
  Answers are not checked: the interactivity handlers update messages through their own HTTP client, after the
  decision, and never through the component service. When nobody could be asked, `DeliveryResult.describeFailure` adds
  the texts of the disabled channels only; other failures can hold an address and stay in the log.
  The shared loop is `ApprovalChannelDeliveryUtils`, which never lets a channel's own parameters set `requestKind`.
  `TokenRefreshAspect` refreshes only the connection of the failing component, and surfaces the HTTP error when it
  cannot refresh.
  The step passes server-owned parameters (`EXPIRES_AT` ISO-8601, `PUBLIC_URL`, `RESUME_ID`, `RESUME_URL`,
  `SHORT_RESUME_ID`, and with a Who Can Answer list `respondentPlaces`, `respondentsRestricted` and
  `respondentEmails`), which override the channel's own parameters. Only the chat and the approval-task channel get
  `respondentEmails`, the ByteChef entries of the list (`Respondents.removeEmailsUnlessNeeded`); the error of a failed
  channel does not hold them. 17 elements: chat, Slack, Discord, Telegram, Mattermost, Rocket.Chat, Gmail,
  Outlook 365, SMTP email, WhatsApp (Meta), Twilio SMS/WhatsApp, Infobip SMS/WhatsApp, approval task, Microsoft Teams
  (link only, posted as the connection owner) and Microsoft Teams Bot.
  - The approval-task channel maps `EXPIRES_AT` to the row's `dueDate`.
  - **Tasks for listed people.** For an approval with a list (never a form or a question) both channels call
    `ApprovalTaskFacade.createRespondentApprovalTasks`, which creates one assigned row per active account, in the
    environment of the run and only for an AUTOMATION run with a deployment. An account with an open row of the same
    request gets no second one. The approval-task channel asks everyone; without an active account it creates one row
    without an assignee. The chat channel asks only when the person who chats is not on the list. When creating the
    rows fails, the chat channel fails too, so the other channels or the fallback run. It still sends the card when that
    person is listed or unknown. It asks `fetchRespondentApprovalTasks` whether the person is listed, because the login
    can differ from the email. `ApprovalTask.ofRequest` builds the row of both channels and shortens a title that does
    not fit into the column.
  - The person who chats is `MetadataConstants.STARTED_BY` in the metadata of the job. AI Hub sets it from the
    signed-in user (`AiHubStateKeys.AUTHENTICATED_LOGIN`, then `WebhookWorkflowExecutor.stream` with metadata). Without
    it, or after a restart (`RESTARTED_BY`), the person is unknown: everyone listed is asked and the card stays as it is.
  - `respondentsAsked` in the event tells the AI Hub card that someone else has to answer: `true` when tasks were
    created, `false` when nobody was asked. For `false` the card shows the link only when a listed account is active,
    for example in a run without a deployment. Without an active listed account `formUrl` is left out, because nobody
    could use the form. Without the key the card shows its buttons or the form. The card of a later request of the run
    gets the key from `ApprovalTaskFacade.fetchRespondentApprovalTasks`, which looks for the open rows.
  - Deleting an account clears `assignee_id` of its rows (`ON DELETE SET NULL`), finished rows included. An open row is
    then visible only to administrators, who still have to be on the list to answer. migration-app runs with the context
    `mono`, so a distributed deployment has the key too.
  - `ApprovalTaskCompletionListener` completes every open row of the answered request, as `ApprovalTaskExpiryListener`
    expires them. Both read only the open rows with the `job_id` of the run and those without one, which were created
    before the column existed.
  - An assignee reads own rows and their `decisionRoute` and answers through the hosted form. `decideApprovalTask`,
    updating and deleting stay as they were. Nobody gets an email.
  - Mattermost and Rocket.Chat escape characters that form markdown links.
  - **Chat** (`chat/chat`, on the chat component) sends an `__eventType: approval_request` data event
    (`ApprovalRequestEvents`) over the `SSE_STREAM_EVENTS` route. It throws unless the job carries `STREAMED_EXECUTION`,
    which only the chat-trigger streaming path sets, so a non-chat run needs a fallback channel.
  - One-click `?approved=` links NEVER auto-submit: `ApprovalForm` shows a pre-selected Confirm view, so link
    scanners cannot resolve approvals.
- **Fallback channels.** An approval task channel with `fallback: true` is tried last and skipped once another channel
  has delivered. Both delivery loops (`RequestApprovalApprovalAction`, `ToolApprovalRequestUtils`) apply it.
  `AiAgentWorkflowUtils` adds one to every agent, so a chat-only agent called in a run without a chat can still be
  approved. An agent with a schedule gets the approval task without the flag, so each of its approvals is listed.
- **In-place resolution (6 interactivity controllers** in `platform-webhook-rest-impl`, anonymous, permit-listed by
  `WebhookAuthorizeHttpRequestContributor`). The tenant always comes from the resume id, and each controller then
  verifies the callback against that tenant's connections:
  - Slack `/slack/interactivity`: `signingSecret` on the connection. The `X-Slack-Signature` HMAC is computed over the
    **raw request body** (read from the stream, not re-encoded form params). The message is rewritten through
    `response_url`.
  - WhatsApp (Meta) `/whatsapp/interactivity`: `appSecret`, `X-Hub-Signature-256`. The GET handshake checks
    `bytechef.webhook.whatsapp.verify-token`. The WhatsApp trigger overrides the phone number's callback URL, so its
    button replies arrive at `/webhooks/{id}`: `WebhookTriggerController` passes every POST with that signature header
    to `WhatsAppInteractivityHandler` first. When the result is `IGNORED` (no reply to an approval or a question) or
    `HANDLED_PARTIALLY` (the batch also holds other messages), `WhatsAppTypedAnswerHandler` looks at it next, and the
    trigger starts only when that passes it on.
  - Telegram `/telegram/interactivity`: `webhookSecretToken`, `X-Telegram-Bot-Api-Secret-Token`. A bot has one webhook,
    so the presses of a bot with a New Message trigger arrive at `/webhooks/{id}`: `WebhookTriggerController` hands them
    to `TelegramInteractivityHandler.handleFromTrigger` and never starts a run for a `callback_query`. There the token
    that the trigger derives from the bot token counts too (`TelegramRequestVerifier`), while `/telegram/interactivity`
    accepts only the `webhookSecretToken`. The trigger address checks the token against every Telegram connection of the
    approval's tenant, not against the trigger's own connection. So whoever knows a bot token, the address of any
    Telegram trigger and the button data can answer any request of that bot and name any person: keep the bot token as
    secret as the `webhookSecretToken`. A press that cannot be verified answers 200 with a warning in the log, because Telegram would hold back the bot's other updates after an error;
    `UNAVAILABLE` answers 503.
  - Discord `/discord/interactivity`: Ed25519 check against `bytechef.webhook.discord.public-key`, and `PING` is
    answered with `PONG`. The presses of a bot that starts an agent or a workflow arrive over its Gateway connection
    instead, when its application has no Interactions Endpoint URL (see "Questions in a Discord conversation").
  - Mattermost `/mattermost/interactivity`: unsigned, so no `approvedBy`.
  - Microsoft Teams Bot `/microsoft-teams/interactivity` and the `/webhooks/{id}` of a Teams New Message trigger
    (`WebhookTriggerController` hands card presses to `MicrosoftTeamsBotInteractivityHandler` first): the Bot
    Framework JWT is checked by `platform-bot-framework` (`BotFrameworkTokenVerifier`, `BotFrameworkKeys`), and
    outbound tokens (`BotFrameworkTokens`) go only to `BotFrameworkServiceUrls` hosts. Answered cards are
    remembered per instance (10 minutes, 1000 cards).
  - One Teams bot (App ID, case-insensitive) listens for one workflow or agent across all environments:
    `BotGuard` refuses enabling or updating a second one (`TEAMS_BOT_IN_USE`). It does not see embedded
    integrations, replaced credentials, or two Teams triggers in one workflow. Sending is not limited.

  On `GONE`, `ApprovalResolutionLookup.describe` words the reply by how the approval closed: `EXPIRED` (the job's
  `expiredJobResumeId` marker), `RESOLVED` (consumed id, or the run moved past it) or `UNAVAILABLE` (cancelled via the
  `cancelledJobResumeId` marker, failed, or not found). Twilio/Infobip and Rocket.Chat stay on URL buttons.

  A run waits on one suspend at a time, so a second approval raised in parallel waits in `QUEUED_SUSPENDS`. A decision
  on it answers `INVALID_ID` although it is still open. The controllers check `ApprovalResolutionLookup.isQueued` for
  that outcome: they keep the message with its buttons and tell only the person who pressed to try again once the
  other step is done. Every other `INVALID_ID` closes the message. The WhatsApp handler never edits a message, so there
  only the reply differs. The hosted form of a queued approval answers 409 instead of 404, and so does the form of an
  approval whose run still works (`ApprovalFormFacade.isNotYetPaused`): the channels deliver before the suspend is
  stored, so a chat card can load first. The client keeps asking on 409 and shows the form once the run pauses. A 404 is
  final. The job keeps only its last decided resume id, so an older decided approval also answers 409 while the run
  works.
  A question or form queues the same way: an answer press on it keeps the message and tells the person it waits for
  another step, and its page answers 409. A queued request with a Who Can Answer list checks the list of its own
  suspended task before the 409, so the page answers 401 or 403 there as it does for the current request.
- **Resume contract** (`JobResumeController` `/job/resume/{id}` → `JobResumeFacadeImpl`):
  - An approval resume requires a **signed** token, whatever `bytechef.approval.signed-token.required` is set to, and
    `approved` must be a JSON boolean. Otherwise the result is `INVALID_ID` → 400.
  - A **GET** on an approval resume id answers **405** (`Allow: POST`) and never resolves it. GETs on non-approval
    suspends (wait webhooks) still work. A **HEAD** of any resume link answers 405 and resumes nothing.
  - A streaming resume (`Accept: text/event-stream`) is allowed only when the job has `STREAMING_RESUME` or
    `STREAMED_EXECUTION`; otherwise 406.
  - An approval that a component rule raised (`APPROVAL_REVIEWER_REQUIRED` in the suspend's continue parameters) and
    that names no reviewer answers `REVIEWER_REQUIRED` 403 and stays open. Discarding it needs no reviewer, and other
    approvals are unaffected. See `.agents/component-rules.md`.
  - Other outcomes: `GONE` 410 (consumed, expired, or lost `tryClaimResume`), `JOB_FAILED` 422, `NOT_YET_SUSPENDED`
    409 after a 10s backoff retry. A job suspended for a sub-workflow returns `NOT_YET_SUSPENDED` and resumes only
    itself.
  - **Restart** of a `WAITING` run, whatever it waits for: `JobApiController.restartJob` → **409**. Restarting a failed run clears
    its previous error and its suspends, so an expired approval is raised again instead of being resumed undecided.
  - **Stop** of a `WAITING` run ends as STOPPED. `JobService.setStatusToStopped` consumes the resume id and records it
    as cancelled in the same write (`SuspendedJobs.closeCancelledWait`), so a stop and a resume cannot both win. The
    listeners of the STOPPED event do the rest: `StoppedJobApplicationEventListener` cancels the open tasks,
    `StoppedWaitApplicationEventListener` deletes the task state and publishes `JobApprovalClosedEvent` for an
    approval or a question, and
    `StoppedAgentApplicationEventListener` stops the workflows an agent called. A stopped run can be restarted and
    then asks again; its old links stay 410.
  - **Stop reaches the runs that a run called.** `StoppedCallerApplicationEventListener` (`subflow` module) stops the
    children of Call Workflow and Call AI Agent steps, found through `job.parentTaskExecutionId`, wherever the step
    sits. Each child publishes its own STOPPED event, so a stop goes down to any depth and closes approvals and
    questions on the way. The same listener checks the caller on the CREATED event of a child, so a child launched
    while the stop arrives is stopped, too. `SubflowJobStopper` does the stopping for both listeners.
  - The end of a child whose call was cancelled is not passed to its caller, so an old child cannot stop or fail a
    restarted caller. A child that is stopped alone still stops its caller.
  - `JobSyncExecutor` stops the workflows a run called itself, for every run it holds. An interrupted wait stops the
    run, which is how a stop reaches a workflow that an agent tool runs in place.
  - **A run that FAILS stops the runs it called, as a stop does.** `StoppedCallerApplicationEventListener` handles the
    FAILED status of a caller, and a child created by a failed caller, the same way as STOPPED; `JobSyncExecutor` does it
    for the runs it holds; `AgentBatchFailureListener` does it for an agent that waits on its tools' workflows. The
    children end as STOPPED and their approvals and questions close. `SubflowJobStatusEventListener` passes nothing to a
    caller that FAILED, so its status, error and end date stay. An error handled by an Error Handler step or a retry
    publishes no FAILED status, so nothing is stopped: a workflow that the abandoned branch called stays open and can
    still be answered.
  - A synchronous run that reaches its time limit ends as FAILED with "did not finish within"; `JobSyncExecutor` then
    cancels its unfinished steps and stops the runs it called. An editor test run ends as STOPPED instead
    (`awaitJobStoppingOnTimeout`).
  - Every resolution metric is `bytechef_approval_resolution{approved}`.
- **Who Can Answer** (`respondents` on Request Approval, Ask and Wait, the gate and the question tool; suspend keys
  `respondents` and `respondentConnectionIds`). Every in-place path builds a `Responder(place, id, displayName,
  connectionIds)` and calls `checkResponder`, `resumeJob`, `resumeJobWithChoices`, `resumeJobWithAnswers`,
  `resumeJobWithReply` or `fetchQuestionTextFields`; a workflow chat of AI Hub passes the signed-in person to
  `resumeJobStreaming`.
  `ResponderAccessResolver` answers ALLOWED, REFUSED, UNREADABLE or UNRESTRICTED. A refused responder gets `NOT_ALLOWED`
  and the request stays open. Slack, Telegram, WhatsApp and Teams Bot entries match only when the press came through a
  connection the request was sent with; ByteChef and Discord entries do not need one. Unsigned resume ids are refused
  for approvals and questions. The list never satisfies a component rule's reviewer, and a rule's own approval has no
  list. The model can never set it: the tools take it only from configuration, and `fromAi(` is refused. An absent
  `respondents` key means no list. A `null` or `[]` value fails the step before anything is asked, and the editor drops
  a hand-written `[]` the next time the step is edited. The Ask User Question tool with a list in a streamed chat asks
  nothing and tells the model the questions were not delivered. An old link of the same step can open a later request of
  that step. A new place in `Respondents.placeOf` also needs a line in `CHANNEL_PLACES` of the client's
  `useRespondentChannels.ts`; without it the editor always offers the place and never warns about a missing channel.
- **Who Can Answer of an agent on the Agents page.** The list is kept in the agent's settings map under `respondents`,
  in the format of the workflow property. `AiAgentWorkflowUtils` writes it into the gate and the Request Approval tool,
  and then the Approval Task channel runs without its fallback mark, so that each listed person gets a task for every
  request. The question tool never gets the list.
  - While the Approval Task component is disabled, that channel fails. The other channels still ask, and the chat channel
    still creates the tasks when the person who chats is not on the list, because it calls `ApprovalTaskFacade` itself.
    When no channel is left, the run fails. Publishing does not check this, because an administrator can change it at
    any time; `AgentApprovalSettings` shows it instead, when the component definitions lack `approvalTask`.
  - `AiAgentFacadeImpl.saveSettings` is the only way to write agent settings: the page's mutation, settings changes,
    import, update from a file or Git, duplicate and restore all use it. It checks the list and, when it changed, calls
    the audited `AiAgentService.updateRespondents`, which records the number of people before and after, no emails.
    `updateAgentSettings` refuses a map with the key and keeps the saved list.
  - `updateAgentRespondents` takes the list the change was based on and refuses the change (`RESPONDENTS_CHANGED`) when
    the saved list differs, so an old page cannot put a removed person back. Two saves at the same moment end the same
    way: the optimistic lock error of the second one becomes `RESPONDENTS_CHANGED`.
  - A saved value that cannot be read never means anyone: the gate and the Request Approval tool get an empty list, which
    fails the request, publishing is refused, and the page shows it as `UNREADABLE` and can save it again.
  - The page takes only `BYTECHEF` entries. An entry of another place from a file is kept and enforced, and the page can
    only remove it. `validateForPublish` refuses a list on which nobody could answer.
  - `getAiAgent`, `getWorkflow` and the MCP workflow viewer leave the list out, and Copilot writes no description of a
    generated workflow. Keep emails out of new tools, logs and error texts too.
  - The agent tools cannot loosen approvals on an agent with a list (`AiAgentElementChecks.approvalLockDeleteError` and
    `approvalLockUpdateError`): no deleting of a switch, a gated tool or an MCP server that asks, no dropping of
    `requiresApproval`, and only stricter permissions for an MCP server. This guards against a mistake of the model or a
    planted instruction, not against a person. A new write tool fails `AiAgentToolCallbacksFactoryTest` until it is
    sorted into one of the test's groups.
  - The tools that choose the version of a deployment, or switch one on, ask
    `ProjectDeploymentFacade.fetchAgentApprovalLockReason` first. It compares the agent workflows of the chosen version
    (`AgentApprovalUtils.isLoosened`) and refuses a version without a list, with a person who is not on the compared
    list, or with fewer approvals. A new, cloned or switched on deployment, and a version change of an enabled one, is
    compared with the newest published version and with the versions of all deployments of the project in that
    environment, the disabled ones too; one looser comparison is enough to refuse. A version change of a disabled
    deployment is compared only with its own version, because switching it on is checked again.
  - A tool that switches on or clones a stored version passes on the version it checked. Before any trigger starts,
    `ProjectDeploymentService.confirmProjectVersion` compares it and saves the deployment under its version field; a
    clone compares it with its source. A deployment that was changed since the check is refused (`DEPLOYMENT_CHANGED`).
  - `ClassDependencyTest` fails for a tool that calls one of the methods in `DEPLOYED_VERSION_METHODS` without asking;
    add a new such method there. A tool that only renames a deployment calls `updateProjectDeploymentDetails`, which
    cannot take a version. `AddedWorkflowOutputs` gets the enabling method from the tool that calls it, so the test finds
    that call in the tool, which has checked the version.
  - These ways stay open to a model: adding the same tool again without approval, attaching a sub-agent that has it, an
    MCP server that offers the same action, deploying an agent that is in none of the compared versions, and deleting the
    stricter deployment first, because a deleted deployment is no longer compared.
  - `ApprovalFormApiControllerIntTest` and `ExecutionSessionIntTest` show which sign-ins can answer: on execution-app a
    session from the form login can, a SAML session counts as signed out. A whole approval on a distributed deployment
    has still not been tried.
- **Expired approvals FAIL the run, with the reason stored on the job error.** There are three paths:
  - A resume after expiry fails the run and answers `GONE` (410), `bytechef_approval_expired{source=resume}`.
  - The suspend timer → `JobResumeFacade.resumeExpiredJob` → `failExpiredApproval` (`source=timer`). Non-approval
    suspends are still resumed without data.
  - `ApprovalExpiryMonitor` (platform-coordinator, per tenant, every 15 min over `getStaleJobs(WAITING, now)`):
    `source=sweep`, plus the `bytechef_approval_pending` gauge. For a run waiting on a question the sweep does not
    fail it: `sweepQuestion` calls `resumeExpiredJob` so the run continues without an answer. The suspend timer does
    the same at the expiry (`OneTimeSchedulerJob`), so the sweep is a backstop and a missed timer can delay the
    continuation by up to one sweep, 15 minutes.

  Every path fails through `JobSuspends.failExpiredApproval`, which spends the resume id and records it as
  `expiredJobResumeId`; the resume and timer paths also fail the suspended task execution. All paths that fail or
  cancel publish `JobApprovalClosedEvent`, and `ApprovalTaskExpiryListener` marks that job's open rows EXPIRED.
- **No approval reminders or escalation.** Approvers get the request through the approval channels and the
  Approval Tasks inbox, and an expired approval fails the run, which fires `JOB_FAILED`.
  - `ApprovalExpiryMonitor` holds a ShedLock lock, so only one coordinator runs the sweep: JDBC (`public.shedlock`)
    in server-app, Redis in the distributed coordinator-app.
  - Inbox, MCP and A2A form links are signed to expire with the approval.
  - `NotificationEvent.Type` ordinals are append-only and persisted. `JOB_APPROVAL_EXPIRING` (ordinal 6) and
    `JOB_APPROVAL_ESCALATED` (ordinal 7) stay as `@Deprecated` placeholders with no handlers; their
    `notification_event` rows (ids 7 and 8) and subscriptions were deleted by an Upgrade changelog. Never reuse
    them. Real escalation, if wanted, belongs on the approval step (extra approvers or channels after a delay), not
    in a server-wide admin notification.
- **Approval-task rows** (`ApprovalTask.Status`: OPEN, IN_PROGRESS, COMPLETED, EXPIRED, appended in that order) close
  three ways:
  - `ApprovalTaskCompletionListener` on `JobResumedEvent` → COMPLETED.
  - `ApprovalTaskExpiryListener` → EXPIRED.
  - `ApprovalTaskReconciliationMonitor` (automation-task-service, 15 min,
    `bytechef.automation.approval-task.reconciliation.enabled`) catches what the listeners miss: COMPLETED run or
    moved-on resume id → COMPLETED; FAILED/CANCELLED/purged run, a run stopped while it waited on the approval, or an
    unparseable token past `dueDate` → EXPIRED.
    A resume id that waits in `QUEUED_SUSPENDS` behind another approval leaves its row OPEN.

  `ApprovalTaskFacade.getPendingApprovals` (the `pendingApprovals` GraphQL query; no page shows it) lists only
  `isAwaitingApproval` runs, with form links signed to the approval's expiry.
  Distributed EE: worker-app's `RemoteApprovalTaskFacadeClient` makes real calls to configuration-app's
  `/remote/approval-task-facade`. configuration-app hosts `automation-task-service`, which includes the reconciliation
  monitor and listeners.
- **The hosted form** is the SPA route `/resume/{token}`, which loads `/api/platform/internal/approval-form/{id}`
  (permit-all). In multi-tenant mode `MultiTenantInternalFilter` passes that path through without a session, and
  `ApprovalFormFacadeImpl` takes the tenant from the signed token. It returns a form only while the job is WAITING on
  that exact resume id. Load failures are 500. A restricted request is served only to a signed-in session (401 without
  one, 403 when the account is not listed) and is answered by `POST .../approval-form/{id}/responses`
  (`resumeRestrictedJob`, CSRF token needed): 204, 400, 401, 403 (`NOT_ALLOWED` or `REVIEWER_REQUIRED`, request stays
  open), 409, 410, 422. The session tenant must match the token's, so `MultiTenantInternalFilter` runs that path as
  the session tenant when there is one. Form login, remember-me and OAuth2 or OIDC sessions (social login, OIDC SSO)
  are accepted; an EE SAML session is not, because its principal name is the NameID and not the login, so a person
  signed in only through SAML gets 401 on a restricted request.
- **Distributed EE.** execution-app serves the hosted form with the shared Redis session and resumes in process, so the
  remote `resumeRestrictedJob` has no caller and throws `UnsupportedOperationException`. The other calls go to
  execution-app over gRPC (`JobResumeFacadeRemoteService`) and carry the `Responder`, the streamed resume included.
  `TenantContextServerInterceptor` binds the caller's tenant for every message of a call, so a streamed resume runs in
  that tenant. Answering a restricted request on the page, in AI Hub or through `decideApprovalTask` has not been tried
  on a distributed deployment. The code shows no reason why it would fail, and the user docs say that it has not been
  tried. Requests without a list are unaffected; in-place channels work.
- **A ByteChef entry of Who Can Answer is an account's email.** `ApprovalFormApiController` (the hosted form),
  `ApprovalTaskFacadeImpl.decideApprovalTask` and `AiHubChatFacadeImpl.decideWorkflowChatApproval` look up the account
  behind the session's login and compare its email with the list, ignoring case. The login is only the recorded name
  (`approvedBy`/`answeredBy`). An account that is missing, deactivated or without an email matches no entry. An email
  change (`POST /api/account`) is not confirmed today, so an address without an account can be taken by any user of the
  tenant: list only addresses that have an account.
- **SSE.** `SseStreamBridgeRegistry` keys open streams by **(tenantId, jobId)**, because job ids are unique only
  within a tenant, and routes each event by the tenant in its metadata. `SseEmitterStreamBridge` maps `__eventType`
  payloads to named events. On COMPLETED, `SseStreamApplicationEventListener` sends a named `result` event (taken from
  the `WEBHOOK_RESPONSE`-tagged task) before the terminal status event.
- **Called workflows of a streamed chat.** A job that a streamed run starts, directly or nested, carries the id of that
  run as `STREAM_JOB_ID` (`SubflowChildJobLauncher` for the Subflow and Call AI Agent steps,
  `AgentSubflowLaunchListener` for the tools of an agent). Read it with `StreamJobUtils.fetchStreamJobId`.
  - A tool's child also gets `STARTED_BY` and `RESTARTED_BY`, but only under a streamed run, and never
    `STREAMED_EXECUTION`: with it, Ask User Question would stop using its own channels.
  - `ChatApprovalChannel` sends the card to the bridge of `STREAM_JOB_ID`. Everything else on the card, its token
    included, belongs to the child job, so an answer resumes the child.
  - When the child then waits for a person, `SseStreamApplicationEventListener` sends a `WAITING` status for the
    streamed run first and for the child second. The first ends the chat's turn. In the other order the leftover status
    would end the stream of a quick answer.
  - `SseStreamBridgeRegistry.registerForResume` holds the new bridge under the child's id, because the child's events
    show that it runs again, and then moves it to the streamed run, whose events and answer follow.
  - A run that no chat started has no `STREAM_JOB_ID` and behaves as before.
  - Text that an agent in a called workflow streams still does not reach the chat.
- **Sync callers cannot pause.**
  - `SuspendingTasks` (`platform-workflow-execution-api`) tells the steps that can pause a run: `approval/`, `wait/`
    and `waitForApproval/` tasks, and AI agents with an `approvalToolGate` or an `approval/v<n>/requestApproval` tool
    element anywhere in their cluster elements. Subflow tools and Ask User Question are left out on purpose: in a sync
    run the first runs its child inline and the second answers without pausing.
  - Chats stream a workflow that can pause, whether or not one of its actions streams: `hasSseStreamResponse` is true
    for it, so `/chats` posts to `/webhooks/{id}/sse`, and AI Hub's `WebhookBridgeAgent` takes its streaming path on
    `hasSuspendingTask`. A non-streaming agent's reply then arrives as the final `result` event. `hasSuspendingTask`
    also looks into the workflows and agents that are called (`CalledWorkflowSuspendDetector`), `hasSseStreamResponse`
    does not. So on `/chats` and in `@bytechef/chat`, a workflow that streams nothing and pauses only in a called
    workflow still runs synchronously and cannot pause.
  - `WebhookWorkflowExecutorImpl.executeSync` rejects a workflow with such a task anywhere in it, nested ones
    included, before the run starts (`ConfigurationException`, `SUSPENDING_TASK_IN_SYNC_EXECUTION`, unwrapped by
    `WebhookTriggerController` rather than surfacing as a 500).
  - A workflow that a sync run calls must be created on the run's own broker: `SyncChildJobPrincipalFactory`
    (`WebhookConfiguration`, `WorkflowSubflowSyncExecutorConfiguration`). The global `ChildJobPrincipalFactory` starts it
    on the main engine, whose completion event never reaches the waiting `JobSyncExecutor`.
  - `SyncExecutionSuspendRejectingTaskDispatcher` (registered in `WebhookConfiguration` and
    `WorkflowSubflowSyncExecutorConfiguration`) fails a sync run before such a step is dispatched, so the step never
    delivers anything. `SyncExecutionSuspendRejectingTaskCompletionHandler`, which must sit ahead of the suspend
    handler, fails any sync run that still suspends.
  - MCP workflow tools return an `approval_required` descriptor with `formUrl` and `jobId`, never the raw resume token.
    `ApprovalElicitingToolSpecifications` URL-elicits, or form-elicits with server-held tokens (at most 3 rounds), then
    `awaitApprovedWorkflowRun`.
  - A2A returns `input-required` with the form URL.
- **Sub-workflow suspension.** An agent's sub-workflow tool suspends with `SUBFLOW_RESUME` (no expiry) when the run
  can pause (`SubflowToolSupport`), and otherwise runs synchronously. `AgentSubflowLaunchListener`/`AgentJobResumer` resume
  the parent. `JobCompletionAwaiter` and SSE status events (`METADATA_AWAITING_SUBFLOW`) treat that suspend as
  non-terminal. Nesting is capped by `bytechef.workflow.execution.agent.max-subflow-depth`.
  `ChildJobPrincipalFactoryImpl` links a child job to the deployment that contains the called workflow: the caller's
  own deployment when it contains it, otherwise the called workflow's project deployment in the caller's environment.
- **One suspend per round.** `SuspendableToolCallingManager` runs a round's calls one at a time. After a call
  suspends, the rest get `NOT_EXECUTED_TOOL_RESULT`, and a second suspend sentinel in one round is an error.
- **Deferred calls are re-issued.** `DeferredToolCallReplay.of(conversation)` replaces each `NOT_EXECUTED_TOOL_RESULT`
  in the suspended round with `DEFERRED_TOOL_RESULT`. It wraps the chat model so the first model response of the
  resumed turn re-issues those calls (ids suffixed `_deferred`), and they run without depending on the model to repeat
  them. This applies to every suspending tool. After a denial the deferred calls are not re-issued: they keep
  `NOT_EXECUTED_TOOL_RESULT`, which tells the model to call them again if they are still needed.
- **No approval under a subagent.** A `requestApproval` tool under a subagent is rejected by
  `WorkflowValidator.validateApprovalGatePlacement` (a save-time error attributed to the node, recursively through
  nested task tools) and by `AiAgentUtilsTaskTool.checkSubagentTools` before the agent runs, because the suspend would be
  lost in the subagent's own ChatClient.
- **No approval in a nested agent.** An `aiAgent` element used as a tool cannot pause, and only the run checks it.
  `requestApproval` fails there with a `ToolSuspensionException`, which `AbstractAiAgentChatAction` turns into a denial
  for the model when its context is not `ActionContextAware`, so the outer agent goes on. The step log gets the refusal and
  the tool name only; the exception with the real cause goes to the server log. An editor test run refuses in the same
  way (`AiAgentToolFacade`). The main agent still rethrows that exception and fails the run. An `approvalToolGate` throws while the tools of the nested agent are built, so that
  agent does not start and the outer agent gets the reason. `AiAgentChatToolTest` pins both through the real agents,
  streamed and not streamed.
- **Chat-only channel validation.** `WorkflowValidator.validateChatOnlyApprovalChannels` adds a warning, attributed
  to the node, when a workflow with no `chat/` trigger has a task whose `approvalChannels` are all chat. Such runs
  pause with no live card and can be reached only through the inbox or the form.
- **Client.**
  - `ApprovalRequestMessage` (`data-approval-request` in `aiChatDataComponents`) renders buttons and a comment field;
    it embeds `ApprovalForm` only when the request has `inputs`.
  - `ApprovalResolutionContext` is provided by the CE Chats page (`ChatRuntimeProvider`), which streams the
    continuation, and by the AI Hub (`AiHubRuntimeProvider`), whose workflow chats decide through
    `decideAiHubWorkflowChatApproval` (see `docs/agents/ai-hub.md`). Other surfaces use the resume mutation.
    The answer of a form goes the same way without `approved` (`answerHandler` of `ApprovalForm`), and the AI Hub
    history keeps it as `answered`.
  - The AI Hub passes the signed-in person on as a `Responder`, so a listed person can answer on the card, and the login
    is recorded as `approvedBy` or `answeredBy` also for a request without a list. `SignedInAccounts.fetchLogin` decides
    which sign-ins count, as on the hosted form: a SAML session does not, and then the answer goes on without a person.
    A typed message never carries a person. The Chats page and `@bytechef/chat` resume without a person, so a restricted
    request is refused there. An approval that a component rule raised is refused with `REVIEWER_REQUIRED` in every chat.
  - A request of an AI Hub workflow chat can be answered elsewhere: on the form page, in a channel, or in Approval
    Tasks. An open chat with an undecided request asks for a look through `followAiHubWorkflowChatRequests`
    (`useFollowWorkflowChatRequests`), every 10 seconds and once a minute after five minutes.
    `WorkflowChatRequestFollower` compares each such request with its run. When the run used the request or ended, the
    look stores the run's answer or its next request first, and last a decision with `closed` in place of `approved` or
    `answered`. A look that fails halfway is repeated by the next one. The stored events have fixed ids. The JDBC and
    the in-memory session stores ignore an id they already have, so there nothing is stored twice. This is not
    proven for the other session stores.
    Editing or reloading a message archives everything after it, also what a look stored. When the card itself stays, it
    is open again and the next look stores the answer or the next request and the decision anew, with new ids, because
    the stores also ignore the id of an archived event.
    The answer of a run is its last reply after the request, else the last text streamed after the request, else an
    earlier reply (`JobReplies.fetchAnswer`). `requestedAt` in the event of the chat channel says when the request was
    raised. A card without it counts from the time it was stored.
    The page loads the chat again when a look closes a card it shows as open. When the card is still open after that,
    the page does not load the chat again for it. When the card was closed and an edit opens it again, it does.
    A streamed turn is stored after its finished event was sent, so the first look can come before the request is in
    the history. The answer then names the request in none of its three lists, as it does for a request without a run
    id. The page goes on asking for two minutes from the first such answer
    (`AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION`) and then stops, unless another request is still open. A decision
    in the chat that the server refuses also starts a look, so a card that was answered elsewhere closes.
    A next request gets a card, and a signed token, only when it was delivered to the chat. The steps that ask over
    channels write the component names of the channels that delivered to `deliveredChannels` in the suspend's continue
    parameters (`MetadataConstants.DELIVERED_CHANNELS`). Without `chat` in that list, or without the list (a run that
    paused before the list existed), the chat gets a card that only tells where the request was asked: `askedIn` is
    `APPROVAL_TASKS` or `ELSEWHERE`. It has no token and no link, its `resumeId` is a one-way id, and `askedJobId` names
    the job that asked. It cannot be answered in the chat, and it is followed like every other card. A live turn that
    ends with a pause and without a card gets it the same way (`AgUiStreamBridge.onSuspend`,
    `WorkflowChatRequestFollower.fetchWaitingRequest`). A run that waits for nobody, such as a timer, keeps the text
    "The workflow is waiting for a response before it can continue." and is not followed. The Chats page and
    `@bytechef/chat` have no follower and show nothing for a request that was asked elsewhere.
    Requests are compared through `ApprovalTokens.resolveJobResumeIdForComparison`, which also reads a correctly signed
    token that has expired. Never use it to answer a request.
    A request of a called workflow is stored with the id of the run that the chat started, and its token names the
    called job. The look asks the called job whether the request was used, and the chat's run for the end and the
    answer. It finds a next request in the run and in every unfinished job that the run called.
    The run records that a request was used, not what the person decided, so the card never says yes or no.
    `closedRun` tells why no answer follows: `ENDED` or `FINISHED`. While the run still works nothing is stored, and
    the look names the request as working.
    The look takes the lock of a turn (`InFlightAiHubRunRegistry.tryStart(threadId, null)`) only when it has something
    to store. It has no run id, so no page attaches to it. While a turn runs, storing waits for a later look.
    A message or an edit that arrives while a look stores waits for it, for up to five seconds
    (`InFlightAiHubRunRegistry.awaitHoldRelease`). It is refused with `TURN_IN_FLIGHT` when a turn runs, or when the
    look still holds the lock after that.
    A question that the chat shows as a message (`data-ask-user-question`) is not followed.
    The follower stores the card of a next request with the title "The workflow needs another answer". While the card
    is open, `ApprovalForm` loads and shows the title of the step. A closed card can show only the stored title.
  - The `@bytechef/chat` SDK has its own `ApprovalCard` plus a `drainSseResponse` continuation.
  - A 410 reads as "expired or already resolved".
- **Config** (declared in `ApplicationProperties`; defaults from `application-bytechef.yml`):

  | Key | Default |
  |-----|---------|
  | `bytechef.approval.signed-token.secret` | unset; derived from the encryption key |
  | `bytechef.approval.signed-token.previous-secrets` | empty |
  | `bytechef.approval.signed-token.default-ttl` | `P30D` |
  | `bytechef.approval.signed-token.clock-skew` | `PT60S` |
  | `bytechef.approval.signed-token.required` | `false` (fail startup without a secret; approvals need a signed token regardless) |
  | `bytechef.webhook.discord.public-key` | unset |
  | `bytechef.webhook.whatsapp.verify-token` | unset |
  | `bytechef.workflow.execution.approval-expiry.enabled` | `true` |
  | `bytechef.automation.approval-task.reconciliation.enabled` | `true` |
  | `bytechef.workflow.execution.agent.max-subflow-depth` | `10` |

- **Only approval and question sweeps exist.** There is no orphaned-job recovery, no worker heartbeat, no per-run
  timeout and no retention monitor. A run that never resolves its approval ends only through expiry or stop; a run
  that waits on a question continues when the question expires, or ends through stop. `OpenQuestionCleanupMonitor` only
  deletes old `open_question` rows and never touches a run.

## Questions in a Slack conversation

An agent that a Slack message starts asks in the conversation of that message, and a typed reply there answers the
question. Telegram, WhatsApp, Discord and the Microsoft Teams Bot do this too, see the next sections. Not tried in a real Slack workspace.

- **The channel.** With Ask user question on, `AiAgentWorkflowUtils.buildConversationQuestionChannel` adds a question
  channel for each agent channel whose trigger declares a person (`agentRequest().personId(path)`) and whose approval
  element declares `questionPersonId`. For Slack that is `<trigger>_question`, such as `slack_1_question`, with the
  trigger's `conversationId`, `threadId` and `userId`, and `questionTriggerName`. The definition is generated again at
  publish (`prepareProjectPublish`), so an agent gets the channel at its next publish. It is one more connection of the
  deployment. The deployment dialog fills it from the test connection when that connection is available in the
  environment; otherwise it is chosen by hand.
- **The message.** `questionThreadId` and `questionPersonId` are hidden properties of the Slack element, and are used
  only for `REQUEST_KIND_QUESTION`. The element must not declare `thread_ts`: `buildApprovalDestinationParameters`
  would then move the agent's approvals into the thread. When the starting message was not in a thread, the question is
  a new message in the conversation and people reply in its thread.
- **The receipt.** `SlackApprovalChannel` returns a `DeliveryReceipt(conversationId, threadId, messageId)` only for a
  question with a `questionPersonId` that is shown with its fields. That needs the Signing Secret. A message with only
  a link gives no receipt, so typing cannot answer it. The channel cannot see whether the app has its Interactivity
  Request URL: without it the button does not work, but typing does.
- **The `open_question` table** (`platform-open-question`). `AiAgentUtilsAskUserQuestionTool` stores one row for each
  receipt before the run suspends: component, connection, conversation, thread, message, person, `resume_id` (the
  signed token, as in `approval_task`), job, `expires_at`, `answer_message_id` (the claim) and `closed`. A row that
  cannot be stored is logged, and the question can still be answered with the button.
  The row is written before the question is posted, without a message id, when the channel has the hidden parameter
  `questionConversationId` that the agent service adds. `confirmSent` writes the message id once Slack answers, and the
  row is deleted when the question was not posted or gives no receipt. The table lives in server-app and
  execution-app; worker-app and webhook-app use `RemoteOpenQuestionServiceClient`.
- **It is not `approval_task`.** That table has no conversation, thread, message, person or connection, is the inbox
  that users see, and lives in another app.
- **Who can answer by typing.** Without a Who Can Answer list, only the person whose message started the run. With a
  list, the row has no person and the list decides. The list on the Agents page is for approvals only and never
  reaches the question tool, and in the workflow editor the Slack channel has no `questionPersonId`, so a workflow's
  own Slack channel takes no typed answers. The button and the page are open to everyone who sees the message, unless
  there is a list.
- **The answer.** `JobResumeFacade.resumeJobWithReply` takes one text for all questions. With one question, a reply
  equal to an option label (ignoring case and outer spaces) selects that option, and any other text is the answer. With
  several, the agent gets `{reply, questions}`. Both get `answeredBy`. It refuses approvals and forms. The public form
  route drops a submitted `reply` key.

`WebhookTriggerController` passes every POST to `/webhooks/{id}` with an `X-Slack-Signature` to
`SlackTypedAnswerHandler`, after the pending-enable check and before the disabled check, so a disabled workflow still
gets its answers. `PASSED_ON` means that the trigger handles the message as usual. `SlackTypedAnswerHandler` does steps 1
and 2 and the Slack calls; the shared `TypedAnswerResolver` does the rest and asks a `Messenger` about places, order and
notes. Order:

1. Pass on when the signature is missing or the timestamp is more than 5 minutes off, and when the event is not a
   `message` with a user and text. Bot messages and every subtype except `thread_broadcast` pass on, so a message with
   a file (`file_share`) starts a run, also when it has text.
2. Read the open, unexpired rows of the conversation and every row that holds a message id, also when it expired: Slack
   can repeat an answer after the question expired. Keep those whose own connection's Signing Secret verifies the raw
   body. When none is left, pass on: nothing is written or posted.
3. A closed row with this message id: `ANSWERED` (200). This is a repeat of the message that answered it.
4. A row without a message id that is less than a minute old, in this place and of this person: `RETRY` (503), because
   the question is just being posted. On Slack's third retry, or with an older row, go on.
5. Keep the open rows that have not expired, or that this message claimed. They must be asked before this message (Slack
   `ts` compared as numbers), in this place (a direct message, or a reply in the row's thread, or in the thread of the
   question when the row has no thread) and of this person.
6. None left: `PASSED_ON`. More than one: post a note that asks to use the button, `ANSWERED`.
7. Claim the row: an atomic update writes the message id to `answer_message_id`. When another message holds the claim
   or the row is closed, pass on.
8. Resume, and act on the outcome. The outcome is the truth, not the row:

| Outcome | Row | Slack | Result |
|---|---|---|---|
| `OK` | closed with the message id | the question becomes "Answered by @person" | `ANSWERED` 200 |
| `NOT_YET_SUSPENDED` | claim released | nothing | `RETRY` 503, so Slack sends the message again |
| `NOT_YET_SUSPENDED` on Slack's third retry, or with a row older than 10 minutes | claim released | nothing | `PASSED_ON` |
| `NOT_ALLOWED` | claim released | nothing | `PASSED_ON` |
| `INVALID_ID`, question queued | claim released | note: another step waits first, answer again later | `ANSWERED` 200 |
| anything else, claimed by an earlier delivery of this message, or the row is now closed with this message id | unchanged | nothing | `ANSWERED` 200 |
| anything else (`GONE`, `JOB_FAILED`, ...) | closed without a message id | nothing | `PASSED_ON` |
| exception | claim kept, released on the third retry | nothing | `RETRY` 503 |

An exception keeps the claim because the run may have resumed before the answer got lost. The repeat then finds its own
claim and starts no run. A failed row lookup answers `RETRY`, and `PASSED_ON` on the third retry. A Slack call that
fails after `OK` is only logged. When the connections cannot be read and nothing matched, the same rule applies.

- **Rows close** in the handler and in `OpenQuestionCloseListener`, after commit. The listener keeps the claim:
  - `JobResumedEvent` (answered with the button or on the page, or expired): the row of that question, and the expired
    rows of the job.
  - `JobApprovalClosedEvent`: the rows of the waits it names. It can arrive after a restart, so the new question of the
    restarted run stays open.
  - `JobDeletedEvent`: all rows of the job. A resume of a deleted job answers `GONE`.
  - `StopJobEvent` and a job status of COMPLETED, FAILED, STOPPED or CANCELLED: all rows of the job.
- **Rows on distributed EE.** `OpenQuestionCloseListener` runs in execution-app and sees only the events published
  there. `RemoteOpenQuestionCloseListener` covers coordinator-app: it is an `ApplicationEventListener`, so
  `TaskCoordinator` calls it for every job status that arrives over the broker, and on an end status it closes the rows of
  the job through `RemoteOpenQuestionServiceClient`. That is one call for every run that ends. worker-app and
  webhook-app have the bean too, but nothing calls it there.
- **The mention of the bot** is removed from the answer (`SlackTypedAnswerHandler.removeBotMention`), so "@Agent
  Production" picks the option "Production". The bot's user ID comes from `auth.test`, which is called only for a message
  that has a mention and is in the place of an open question. When the call fails, the answer keeps the mention. A
  message with only the mention passes on.
- **Rows are deleted** by `OpenQuestionCleanupMonitor`, every hour in every tenant, one day after `expires_at`. An
  expired row takes no new answer, so a row that stayed open does no harm after that.
- **Cost.** Every signed Slack `message` event of a tenant does one indexed row lookup, and every job that ends does one
  indexed lookup of its questions.
- **Known limits:**
  - On distributed EE, while the row lookup fails, every Slack message of the verified app gets `RETRY` and starts its
    run only on Slack's third retry, about six minutes later.
  - A question that is stored after its run was stopped keeps its row until it expires.
  - A message written just after the question was posted, but before the person saw it, counts as the answer.
  - A typed message that has claimed the row and then loses to a click is dropped: it neither answers nor starts a run.
    The log names the question, the job and the outcome.
  - When the resume still throws on Slack's last retry, the message is lost.
- **Not built:** typed answers in messengers other than Slack, Telegram, WhatsApp (Meta), Discord and the Microsoft Teams
  Bot, to Ask and Wait and to the questions of a schedule.

## Questions in a Telegram chat

An agent that a Telegram message starts asks in that chat, with buttons, and a typed message there answers the question.
It works as in Slack except for what follows. Not tried with a real bot.

- **Buttons without a secret token.** `AiAgentWorkflowUtils.buildApprovalDestinationParameters` sets the hidden
  `answeredThroughTrigger` on the agent's own approval and question channels, because the trigger's webhook takes their
  presses. A schedule's question channel does not get it: its bot need not have a trigger. When another bot is chosen
  for the approval or the question at deployment, its presses go nowhere; the link to the page still works.
- **The receipt** is returned for every question with a `questionPersonId`, also when the message has only the link to
  the page, so typing answers it too. The ids are JSON numbers in Telegram and text in `open_question`.
- **Which messages.** A POST with `X-Telegram-Bot-Api-Secret-Token` to a `telegram/v1/newMessage` trigger, and only with
  the token derived from the bot token. `TelegramTypedAnswerHandler` passes on a message without text (a caption is not
  text), one that starts with a `bot_command` entity, one from a bot or with a `sender_chat`, and an edited message.
- **Which question.** A reply to the message of a stored question narrows the choice to that question. In a private chat
  any other message can answer too, except a reply to another message of the bot: that may be a question already answered
  with a button, whose row is not returned, or one whose row is deleted. In a group every other message passes on.
  Message ids are compared as numbers.
- **Waiting and resending.** Telegram has no retry count. While the result is `RETRY`, the handler tries again every 500
  milliseconds for 3 seconds. After that:

| Message age | Result |
|---|---|
| under 60 seconds | 503, so Telegram sends the message again |
| older, step still not suspended or the question still without a message id | `PASSED_ON` |
| older, the resume throws | 200, the message is lost and the claim is released |

- A failed lookup passes on at once, so that a database problem does not hold back the bot. After a `RETRY` in the same
  request it stays `RETRY`. On the last attempt it passes on, unless a resume threw in this request: then the run may
  already have the answer, so the message is dropped, the claim is released and the log names the question.
- **Existing agents** need one publish and deployment, which registers the webhook again with `callback_query`.
- **Known limits:**
  - A lookup that fails in a later delivery of a message whose resume failed starts a run, and the claim stays.
  - The age compares the server's clock with Telegram's. With a clock 60 seconds ahead, nothing is sent again.
  - In a group with topics the question appears in General, because the channel does not send `message_thread_id`.
  - Whether Telegram holds back other messages of the bot after a 503 was not tried.

## Questions in a WhatsApp chat

An agent that a message to a WhatsApp (Meta) number starts asks in that chat, and a typed message there answers the
question. It works as in Slack except for what follows. Not tried with a real number.

- **The person is the chat.** The trigger declares `personId(conversationId)`, and both are the sender's number as
  digits. Group messages (`group_id`) pass on.
- **People with a hidden number.** Meta leaves out `from` for a person who has a username and whose number it does not
  share, and sends only `from_user_id`, such as `US.13491208655302741918`. That ID is then the conversation and the
  person. A message to it has `recipient` in place of `to`. It is never reduced to digits, and in Who Can Answer it
  matches only itself. Meta can send the number in one message and leave it out in another, so a typed answer looks for
  questions under both ids.
- **The receipt** is returned for every question with a `questionPersonId` when the connection has an `appSecret`, also
  when the message has only the link, so typing answers it too.
- **Buttons.** `WhatsAppQuestionChoices` turns one single-choice question into up to 3 reply buttons (up to 20
  characters each) or a list of up to 10 rows. The text of an option is `label: description`, so most questions become a
  list. Everything else is a text with the link: also a body over 1,024 characters, more than 10 options, and options
  that are the same after the cut to 24 characters. The button id is a `QuestionButtonPayload.pick`. A press whose id is
  unknown or expired is told that the question is closed. The press is a message of type `interactive`, so `WhatsAppInteractivityHandler` takes it
  before the typed answer is looked at, and the trigger ignores it (`WhatsAppIncomingMessageUtils.isRequestReply`).
- **Which messages.** A signed POST to a `whatsApp/v1/messageReceived` trigger with exactly one message, of type `text`.
  A batch passes on whole.
- **Which connection.** Per stored question: the body must be signed with the `appSecret` of its connection, and
  `metadata.phone_number_id` must be its `phoneNumberId`, because all numbers of a Meta app share the App secret.
- **Which question.** WhatsApp message ids have no order, so time decides: the message must be from a later second than
  `created_date`. A message of the same second passes on. A quote (`context.id`) of the question needs no later time. A
  quote of another message of the business answers nothing. While a question has no `message_id` yet (for up to a
  minute), a quote of any message of the business and any message from a later second wait. A quote of the person's own message and a forwarded message count as plain messages.
- **Waiting and resending** work as in Telegram, but the age limit of a message is 10 minutes instead of 60 seconds.
- **Nothing is edited** after an answer. The notes are text messages. With more than one open question, the note asks the
  person to reply to the question.
- **Known limits:**
  - When Meta starts or stops sharing a person's number, the trigger starts a new conversation for that person.
  - The Who Can Answer field warns that a user ID is not a phone number, but saves it.
  - The question needs an open 24-hour window. The question channel has no Reply Template.
  - A typed answer or a press does not reach the trigger, so `WhatsAppConversationUtils` does not count it as the
    person's last message. A reply sent more than 24 hours after the last message that reached the trigger uses the Reply
    Template, if one is set, although the window is still open.
  - An answer that is dropped after 10 minutes of failures sends no text to the person.
  - `created_date` is the server's clock and `timestamp` is Meta's, so the servers need a synchronised clock. When a
    message from up to 30 seconds before the question passes on, the log says so.
  - How often Meta sends a message again after a 503 was not measured.
  - A repeated delivery is recognised only while the question's row exists.

## Questions in a Discord conversation

An agent that a Discord message starts asks in that direct message or thread, and a typed message there answers the
question. It works as in Slack except for what follows. Not tried with a real bot. For the connection itself, read
`.agents/discord-gateway.md`.

- **No webhook.** Presses and messages arrive over the Gateway connection of the bot. `platform-discord-gateway` hands
  them to the `DiscordEventHandler` bean, which `platform-webhook-rest-impl` implements (`DiscordGatewayEventHandler`).
  Discord authenticated the connection, so there is no signature to check.
- **Presses.** `INTERACTION_CREATE` goes to `DiscordInteractivityHandler.handleVerified` with the tenant of the bot, and
  a press or a menu choice for a request of another tenant is told that it cannot be answered there. The answer is a
  POST to the interaction's callback. Discord waits 3 seconds for it. When the application has an Interactions Endpoint
  URL, Discord sends the presses only there, and then the public key is needed.
- **Buttons without a public key.** `answeredThroughTrigger` works as in Telegram, on the agent's own approval and
  question channels.
- **The receipt** is returned for every question with a `questionPersonId`, also when the message has only the link, so
  typing answers it too. A thread has its own channel id, so the receipt has no thread id.
- **Which messages.** `DiscordMessageHandler` offers each message with text and without files once, before it creates a
  thread or starts a run. A repeated try of the same message does not offer it again. A message that is passed on starts
  a run as usual. A reply to the bot is offered anywhere, also in a channel without a mention or in a thread that the
  bot does not own. Such a reply only answers and never starts a run.
- **Thread or channel.** Discord may leave `channel_type` out of a message. The handler then asks Discord for the type
  of the channel before it offers the message, and remembers it for a day.
- **Which connection.** Per stored question: the bot id in the token of its connection must be the bot that received the
  message.
- **Which question.** A reply to the message of a stored question narrows the choice to it. In a direct message or a
  thread any other message can answer too, except a reply to another message of the bot. In a channel only a reply
  answers. Message ids are compared as unsigned numbers. Only message type 19 is a reply; a forward is not.
- **Waiting.** Discord does not send a message again. While the result is `RETRY`, the handler tries every second for 60
  seconds, and the later messages of that channel wait. After that a question that is still being posted or a step that
  is not suspended passes on, and a resume that throws drops the message.
- **Known limits:**
  - A message that arrives while ByteChef restarts is lost, as every message to the bot.
  - Without the Message Content intent, a message in a server has no text unless it mentions the bot.

## Questions in a Microsoft Teams conversation

An agent that a message to a Microsoft Teams bot starts asks in that chat or thread, and a typed message there answers
the question. It works as in Slack except for what follows. Not tried with a real bot.

- **The receipt** is returned for every question with a `questionPersonId`, also when the card has only the link, so
  typing answers it too. The conversation id of a channel names the thread, so the receipt has no thread id. The person
  is `from.id`, not the Entra object ID, because a guest can have none.
- **Which messages.** A POST to the `/webhooks/{id}` or `/webhooks/{id}/sse` of a Teams New Message trigger, after
  `MicrosoftTeamsBotInteractivityHandler` found that it is not a card press. The message needs text and no picture or
  file. Teams adds a `text/html` attachment to a formatted message, and that one is ignored. The shared
  `/microsoft-teams/interactivity` address takes no typed answers.
- **Which connection.** The Bot Framework JWT names the bot. Per stored question, the App ID of its connection must
  be that of the message, and so must the Microsoft tenant when both are known and the connection has it as a GUID.
- **Which question.** Teams message ids are not compared, so time decides: the `timestamp` must be after `created_date`.
  A quote (`quotedReply` entity) of the question needs no later time. A quote of another message answers nothing in a
  private or group chat. In a channel it still answers, because the thread already names the place,
  unless the quoted question was itself answered by typing: its row is still found, so the message passes on. While a
  question is still being posted, any quote waits for it.
- **Waiting.** ByteChef does not count on Teams to send a message again. While the result is `RETRY`, the handler tries
  every 500 milliseconds for up to 10 seconds inside the request, and then once more as the last attempt. Then a question
  that is still being posted or a step that is not suspended passes on, and a resume that throws drops the message and
  releases the claim. A lookup that fails before any resume failed passes on at once.
- **After an answer** the card is replaced by `MicrosoftTeamsBotCardUpdater`, which the presses use too.
- **Known limits:**
  - `created_date` is the server's clock and `timestamp` is Microsoft's, so the servers need a synchronised clock. When a
    message from up to 30 seconds before the question passes on, the log says so.
  - In a channel or a group chat the bot sees only messages that mention it. Teams does not deliver document files to it
    there, so the text of such a message is taken as the answer.
  - Only a `quotedReply` entity counts as a quote. To check with a real bot: that its `messageId` is the id that the send
    call returned, and that a quote of an unrelated message carries it too.

## AI-agent approval gate

- **The gate is a cluster element.** `aiAgentUtils/v1/approvalToolGate` (`AiAgentUtilsApprovalToolGate`, TOOLS type, titled
  "Approval Tool Gate") is registered in `AiAgentUtilsComponentHandler` with two child types: `TOOLS` (what it gates)
  and `APPROVAL_CHANNELS` (where requests go). Its properties are `name` (required) and
  `approvalExpiresIn`/`approvalExpiresInUnit` (`ToolConstants`; blank means 60 days). It builds its children through
  `ClusterElementToolCallbacks` and returns them already wrapped in `ApprovalGateToolCallback`, so the agent action
  has no gate special case on the way in. Simulation, observation and suspension-failure wrapping run over the
  flattened list afterwards. An agent may carry several gates, each with its own channels and expiry.
- **`ApprovalGateToolCallback.call`:**
  - In an editor run that is not pausable it returns `EDITOR_ENVIRONMENT_RESULT`. Nothing is delivered and nothing
    suspends. In a pausable one it suspends without delivering (see "Pausable editor test runs").
  - Otherwise it calls `getApprovalLinks(expiresAt)` and delivers to every channel, best-effort, with the same
    server-owned parameters as the approval step (`FORM_TITLE`/`FORM_DESCRIPTION`, which embed the AI-chosen tool
    arguments, `EXPIRES_AT`, `RESUME_ID`, `SHORT_RESUME_ID`, …).
  - An **empty channel list delivers to the chat channel**, which throws outside a `STREAMED_EXECUTION` run.
  - When there are no links or every channel fails, it throws `ToolSuspensionException`, which fails the agent
    rather than letting the model continue.
  - Then it suspends with `GatedToolSuspension.toContinueParameters()`: `GATED_TOOL_NAME`, `GATED_TOOL_INPUT`,
    `formUrl`, `approvalRaisedAt`, `APPROVAL_RESUME=true`, `APPROVAL_FORM_PARAMETERS`. It returns
    `ToolSuspension.suspendedToolResult`, a per-suspend random sentinel, so tool output cannot impersonate a suspend.
  - It records nothing in the external invocation log. The gate call itself is the agent's `SUSPENDED` cluster element call
    record, which the execution view shows.
- **Resume.** `AbstractAiAgentChatAction.buildResumedRequestSpec` reads `GatedToolSuspension.from(continueParameters)`
  and `GateDecision.from(resumeData)`. Only `approved == true` (or `"true"`) is `Approved`, so anything else denies.
  - Denied → `{denied, reason, deniedBy}`. `ClusterElementCallRecorder.callDenied` ends the suspended gate call as
    `DENIED` with that denial (kept even without a listener), streamed as `cluster_element_denied`.
  - Approved (`resolveGatedToolResumeData`) → rebuilds the agent's TOOLS, matches the gated tool by name, unwraps it
    with `DelegatingToolCallback.unwrap` (`ai/llm`), and runs the RAW callback with the stored arguments, honoring
    tool simulations. It returns `{approvedByReviewer, reviewerComment, reviewer, result|error}`.
  - The approved run is observed as its own agent call, nested under the gate call through
    `ClusterElementCallScope.callWith`, and the gate call completes with the resume data above.
  - Gate calls never reach the external invocation log, which covers MCP and embedded API calls only.
  - It throws if the tool is no longer configured.
  - The gate (`ai/agent/utils`) and the agent action (`ai/agent`) couple only through `ToolSuspendConstants`,
    `GatedToolSuspension` and `GateDecision` (`platform-ai-api`).
- **Deferred gated calls.** A gated call that `DeferredToolCallReplay` re-issues on resume raises its own approval in
  turn.
- **MCP Client permissions decide per tool.** `McpToolPermissions` (`platform-component`) resolves Allow, Ask first or
  Block for each remote tool of an `mcpClient/v1/mcpTools` element whose `toolFilterType` is `permissions`.
  `McpClientToolsProvider` drops blocked tools and marks the others through their `ToolMetadata`.
  - `ClusterElementToolCallbacks.build` withholds a callback marked Ask first by default. Only the gate asks for them, so
    a caller that cannot raise an approval (no gate, a subagent, the workspace MCP server) never offers such a tool.
  - The gate wraps Ask first callbacks and returns Allow callbacks unwrapped. Callbacks without a mark, from the older
    All / Include / Exclude modes, are all wrapped as before.
  - A standalone agent puts an element with an Ask first tool in its generated gate, even with Tool approval off.
  - `WorkflowValidator.validateMcpToolPermissions` warns when Ask first has no gate, or when a gate has nothing to ask.
  - A tool is read-only only when the server says so and its name is in `knownReadOnlyTools`, stored when a person saves.
- **Placement rules, enforced twice.** `WorkflowValidator.validateApprovalGatePlacement` reports these as save-time
  errors, attributed to a node. `AiAgentUtilsApprovalToolGate.checkGatableChild` and `AiAgentUtilsTaskTool.checkSubagentTools`
  reject the same cases at run time, before the agent runs. The rules apply recursively through nested task tools:
  - no `requestApproval` under a gate (it already raises its own approval);
  - no gate under a gate;
  - no `askUserQuestionTool` under a gate, because the approved call runs when the approval resolves, outside the
    turn its questions are asked in;
  - no gate and no `requestApproval` under a **subagent**, because the sentinel would be lost in the subagent's own
    ChatClient and the suspend orphaned.
- **Chat-only gate warning.** `validateChatOnlyApprovalChannels` also warns, attributed to the gate node, when a
  workflow with no `chat/` trigger has a gate whose channels are chat-only or **absent** (absent defaults to chat).
- **Client.** `useAiAgentTools` groups tools nested in an `approvalToolGate` into `toolGroups` with the gate's label and
  channel labels. Ungated tools stay in `tools`.
