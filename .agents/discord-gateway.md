# Discord agent channel

`server/libs/platform/platform-discord-gateway/` (`-api`, `-impl`). Discord sends messages only over a WebSocket that
the bot opens, the Gateway, so the trigger `discord/v1/newAgentMessage` has no public address of its own. The module
runs where webhooks run (`@ConditionalOnWebhook`): server-app and webhook-app.

There is deliberately no database table. The list of bots comes from the published workflows, the claim lives in the
shared cache and the session lives in memory.

## Which bots

`DiscordBotFacade.getDiscordBots()` reads, in all tenants: Discord connections, enabled deployment workflows that use
them, enabled trigger `discord/v1/newAgentMessage`. The bot id is the first part of the token. A workflow or tenant
that cannot be read puts the tenant into `unreadableTenantIds`: the readable bots are listed, and a bot whose workflow
is missing from the list keeps its last entry. In webhook-app the list comes over gRPC from configuration-app
(`RemoteDiscordBotFacadeClient`).

`DiscordBotManager` reads the list at start, every 60 seconds, and at once after a publish or a switch: the
configuration side sends `DiscordBotsChangedEvent` on a `CONTROL` route, which reaches every server. With SQS and the
default `bytechef.message-broker.aws.control-provider=sqs` it reaches one server, and the others wait for the next
read. A failing read keeps the last list.

One bot serves one workflow. `BotGuard` refuses the second at publish (`DISCORD_BOT_IN_USE`), within a tenant. The
list can still hold a bot twice, because a connection can be edited after the publish and the bot id is read from the
token without asking Discord. Then the connected workflow keeps the bot, a workflow whose token Discord refused comes
last, and otherwise the first by tenant and workflow wins. The others are logged. Embedded and the editor test refuse
the trigger (`DiscordBotErrorType`).

## One server per bot

- Every 10 seconds each server calls `DiscordBotClaims.claimOrRenew` for each bot. The claim lives 30 seconds in the
  shared cache.
- The holder closes its connection 25 seconds after the start of the last successful renewal. The check runs every
  second on a different thread than the claims, so it also works while Redis hangs. 25 is below 30 on purpose: the old
  holder is gone before another server can win.
- With `bytechef.cache.provider=caffeine` (the default) each server has its own cache, so several servers would all
  answer. `redis` shares it, and works only in the Enterprise Edition. In the Community Edition only one server may
  have `bytechef.webhook.enabled=true`.
- The threads `discord-claims` and `discord-timer` are plain schedulers, not `AsyncConfiguration.createExecutor`
  executors, because those cannot schedule. Work of a tenant runs on `discordGatewayExecutor`.
- On shutdown the manager closes the bots, waits up to 10 seconds for received messages, then releases the claims, so
  another server takes over at its next pass.

## The connection

`DiscordGatewayConnection` does hello, heartbeat, identify, resume and reconnect. A lost connection resumes, and
Discord sends what was missed. The session is never stored, so a restart starts a new session and **messages sent
during the restart are lost**. The user accepted this.

A connection that Discord does not confirm with READY or RESUMED within 30 seconds is closed and tried again. After 8
unconfirmed resumes the session is dropped. From the fifth try in a row each try logs a warning.

Java's WebSocket client loses a hang-up without a close code when it arrives while a message is still being handled
(JDK 25: `TransportImpl` reaches the end of the stream without demand, and `acknowledgeReception` throws before the
loss is reported). The next unanswered heartbeat finds it, so never remove that check. A test drops a connection with
`FakeDiscord.Client.drop()`, which hangs up at the next heartbeat, when the client is idle.

Close codes: 4004 (token refused), 4010, 4011 (the bot is in too many servers for one connection, which is not
supported), 4012 and 4013 stop the bot until the token changes (checked every minute), the list entry changes, or an
hour has passed. 4014 means that Message Content is off in the Developer Portal: the client connects again without it,
and a second 4014 stops the bot. The setting is read only for a new session, so switching it on for a connected bot
needs the workflow to be switched off and on. 1000, 1001, 4007 and 4009 start a new session. Every other code resumes.

## Presses and answers

`DiscordEventHandler` (`-api`) is implemented in `platform-webhook-rest-impl` and looked up lazily, because this module
does not depend on it. `onInteraction` returns the answer to a button press, and `DiscordInteractionHandler` posts it.
Presses do not wait in `DiscordConversationQueue`, because Discord drops a press that is not answered within 3 seconds.
`onMessage` returns whether a message was taken as the answer to an open question. A handler that throws counts as "not
taken". See "Questions in a Discord conversation" in `.agents/hitl-approvals.md`.

## From message to run

`DiscordMessageFilter` decides without network calls: direct message, mention, or any message in a thread. In a thread
without a mention, `DiscordThreadOwners` asks Discord whether the bot started it. A reply to the bot passes the filter
anywhere, but without a mention in a channel, or in a thread of somebody else, it can only answer a question.
`DiscordMessageHandler` then checks that the workflow is enabled, offers the message as an answer, creates the thread,
and starts the run through `WebhookWorkflowExecutor.executeAsync`
with a request marked as validated. `webhookValidate` refuses every post, so no public address can start a run:
`/webhooks/{id}` answers 401, `/sse` and the WebSocket fail with an error.

Messages of one channel start in order (`DiscordConversationQueue`). A failing step is tried again for up to 10
minutes after the message arrived; a thread that exists is not created twice, and a run that started is not started
again. `executeAsync` only publishes a Spring event, so a message that the broker does not take is lost, as with every
asynchronous webhook. The same message sent twice by Discord would start two runs; a resume sends only what the client
has not seen.

Never log the token, the message text, a person's name, the session id, the resume address or an interaction token.
