---
title: Plan Limits
description: Limit how many requests a tenant or one connected user may send per minute, how many workflow runs it may start, and how many may run at the same time.
---

Plan limits cap what one tenant may consume, so that one tenant cannot slow down the others. The
limits that are available today are **request rate limits** and **workflow run limits**. Nothing is
limited by default.

## Request rate limits

A limit is a plain number of requests per minute. It applies to each tenant separately: two tenants
never share a budget. An installation without multi-tenancy has one tenant, so the limit applies to
the whole installation.

| Requests | Counted together as | Limit |
|---|---|---|
| Public API: `/api/automation/v1`, `/api/embedded/v1`, `/api/platform/v1` | `api` | `BYTECHEF_PLAN_LIMITS_API_REQUESTS_PER_MINUTE` |
| Webhook calls that start a workflow (`/webhooks/{id}`, also over SSE and WebSocket), and API Platform endpoints (`/api/o`) | `sync` | `BYTECHEF_PLAN_LIMITS_SYNC_REQUESTS_PER_MINUTE` |
| Tool calls to an MCP server | `mcp` | `BYTECHEF_PLAN_LIMITS_SYNC_REQUESTS_PER_MINUTE` |
| A2A server requests | `a2a` | `BYTECHEF_PLAN_LIMITS_SYNC_REQUESTS_PER_MINUTE` |

Webhook, MCP and A2A requests use the same number, but each has its own budget. An MCP client that
calls many tools does not stop webhooks. On an MCP server only tool calls count. The other messages of an
MCP client do not, for example opening a session, listing the tools and answering an approval.

A webhook call counts as soon as its address belongs to an existing trigger of an enabled workflow, also
when it starts no run: calls with a wrong signature and calls that the trigger ignores use the budget too.

```yaml
bytechef:
  plan:
    limits:
      api-requests-per-minute: 600
      sync-requests-per-minute: 300
      burst-multiplier: 2
```

- An **unset** limit is not enforced. There is no separate switch to turn limits on or off.
- A value of `0` or less is refused: the server does not start. Leave the variable unset for no limit.
- `BYTECHEF_PLAN_LIMITS_BURST_MULTIPLIER` (default `2`) allows short peaks. With 300 requests per
  minute and a multiplier of 2, a tenant that was idle may send 600 requests at once. After that the
  budget refills at 300 requests per minute.

### Requests of one connected user

In an [embedded](/platform/embedded/get-started) deployment all connected users of a tenant share the limits above.
`BYTECHEF_PLAN_LIMITS_CONNECTED_USER_REQUESTS_PER_MINUTE` limits each connected user as well, so that one of them
cannot use up the budget of the others:

```yaml
bytechef:
  plan:
    limits:
      connected-user-requests-per-minute: 60
```

- It counts requests to `/api/embedded/v1` and tool calls to an Embedded MCP server, together in one budget. It does
  not matter whether the connected user sends the request with their own token, or your backend sends it with an API
  key and the external user ID in the path.
- Requests that name no connected user count only towards the limit of the tenant.
- A connected user has a separate budget in each environment.
- A request must fit into both limits. A request that is refused because of the connected user does not use the budget
  of the tenant. A request that is refused because of the tenant does use the budget of the connected user.
- You can set this limit without setting a limit for the tenant.
- Webhook calls and workflow runs are not limited per connected user.

The burst multiplier and the answer to a refused request are the same as for the other limits.

### What a caller receives

A request above the limit is answered with HTTP **429**. The `Retry-After` header says after how many
seconds the next request is accepted, and the body is a problem detail:

```json
{
  "status": 429,
  "title": "Too Many Requests",
  "detail": "Request limit reached. Try again in 3 seconds."
}
```

Over a WebSocket the caller receives an `error` event with the same text.

<Callout type="warn" title="Webhook senders react differently to 429">
    A refused webhook call does not start a workflow, and ByteChef does not keep it. Many services send
    the call again later. Some do not, and some turn the webhook off after repeated failures. Check how
    your senders behave before you set `BYTECHEF_PLAN_LIMITS_SYNC_REQUESTS_PER_MINUTE`, and choose a
    number well above your normal peak.
</Callout>

### What is not limited

- The ByteChef user interface, its internal API and GraphQL, sign-in and account pages, and SCIM.
- Approval links and buttons, including answers that arrive on a webhook address, workflow resume links
  and hosted forms.
- On a webhook address: the verification call that a service sends while a trigger is being enabled,
  `HEAD` requests, and calls to a disabled workflow.
- Calls to a webhook address that does not belong to an existing trigger. They are refused as before
  and do not use the budget of any tenant.
- Requests that are not authenticated on an API that needs authentication.
- Runs started by a schedule or a polling trigger. They send no request, but they count towards the
  [workflow run limits](#workflow-run-limits).

## Workflow run limits

Two limits cap the workflow runs of a tenant:

| What is limited | Limit |
|---|---|
| Runs started per minute | `BYTECHEF_PLAN_LIMITS_ASYNC_REQUESTS_PER_MINUTE` |
| Runs in progress at the same time | `BYTECHEF_PLAN_LIMITS_MAX_CONCURRENT_EXECUTIONS` |

```yaml
bytechef:
  plan:
    limits:
      async-requests-per-minute: 300
      max-concurrent-executions: 50
      stale-execution-after: 25h
```

An unset limit is not enforced, and a value of `0` or less stops the server from starting.
`BYTECHEF_PLAN_LIMITS_BURST_MULTIPLIER` also applies to the runs started per minute.

<Callout type="warn" title="Runs started by a trigger count, but they are never refused">
    A run that is started by a schedule, a polling trigger, an app event or a webhook that does not wait for
    the result has nobody to report a refusal to. ByteChef starts it even when the limit is reached, so no
    event is lost. **A tenant can therefore exceed both limits with trigger runs.** While it does, the starts
    in the table below that can be refused are refused.
</Callout>

| How the run starts | Runs per minute | Runs at the same time |
|---|---|---|
| Manual run of a deployment, in the user interface or through the public API | Counted, can be refused | Counted, can be refused |
| A workflow called as an MCP tool or as an A2A skill | Counted, can be refused | Counted, can be refused |
| A webhook call that waits for the result, also over SSE and WebSocket, and API Platform endpoints (`/api/o`) | Not counted, because the call already counts as a [request](#request-rate-limits) | Counted, can be refused |
| A workflow that an AI agent starts as a tool | Counted, can be refused | Counted, never refused |
| Schedule, polling trigger, app event, webhook that does not wait for the result | Counted, never refused | Counted, never refused |
| Subflow of a running workflow | Not counted | Not counted |
| Restarted run, or a run that continues after a wait or an approval | Not counted as a new start | Counted while it runs, never refused |
| Test run in the workflow editor | Not counted | Not counted |

When a trigger that waits for the result returns several items, only the first run can be refused. The runs of
the other items start even when the limit is reached, so a call is never answered halfway. They take a place
while they run, and they do not count per minute.

A start that is refused because too many runs are in progress does not use up the runs per minute.

### What a caller of a refused run receives

A refused start creates no run. Over HTTP the caller receives **429** with a problem detail, in the same form
as for a refused request. The `Retry-After` header is present when the runs started per minute are the reason.
It is absent when too many runs are in progress, because ByteChef does not know when one of them finishes.
An MCP client receives a tool error, an A2A client a failed task, a WebSocket client an `error` event, and an
AI agent an error it can read, each with the reason.

### Which runs are in progress

A run takes a place from its start until it completes, fails or is stopped. A run that waits, for example for
an approval or in a wait step, takes no place while it waits.

A run that made no progress for longer than `BYTECHEF_PLAN_LIMITS_STALE_EXECUTION_AFTER` (default `25h`) no
longer takes a place, so that a run that was lost in a crash does not block the tenant. A run makes progress when one
of its top-level steps finishes. Keep the value longer than your longest step: the default is one hour longer than the
default task timeout of 24 hours. If you raise `BYTECHEF_WORKER_TASK_DEFAULT_TIMEOUT`, raise this value too.

A run that was created but did not start its first step, for example because the message broker was not reachable, takes
a place for 15 minutes.

## Several nodes

`BYTECHEF_PLAN_ENFORCEMENT_PROVIDER` selects where requests and the runs started per minute are counted:

- `LOCAL` (default) - each node counts on its own, in memory. With N nodes a tenant may send up to N
  times the limit. A restart starts with a full budget.
- `REDIS` - all nodes share one count in Redis, so the limit is exact. It uses the Redis connection from
  `BYTECHEF_REDIS_*`, or from `SPRING_DATA_REDIS_*` in the distributed deployment.

If a request cannot be checked in Redis, it is **allowed** and the server logs a warning at most once per
minute. This covers an outage of Redis and also a wrong password or missing permissions, so check the log
after you turn this on. The server tries Redis again after 5 seconds, and the limits apply again as soon as
Redis answers. The first requests that arrive while a node opens its first connection to Redis are allowed
without a check too.

This setting does not add Redis to the `/actuator/health` status. Redis is part of that status when the
server also uses it for something else, for example as the message broker or the cache, and in the
distributed deployment.

The runs in progress are counted in the database, so that limit is the same for all nodes and does not depend
on this setting.

In the [distributed deployment](/platform/use-bytechef/self-hosted/installation/distributed#request-rate-limits-in-ha)
workflow run limits do not refuse runs that the webhook and configuration apps start.

## Observability

Every refused request increments the `bytechef_plan_limit_rejection` counter. Its `limit` tag is `api`,
`sync`, `mcp`, `a2a` or `connected_user`, and `run` or `concurrent_run` for a refused workflow run. The server also logs a warning with the name of the tenant, at most once per
minute for each tenant and limit.

Every request that was allowed because it could not be checked in Redis increments the
`bytechef_plan_limit_unchecked` counter, with the same `limit` tag. A run start that could not be checked
counts there with the tag `run`. If this counter keeps growing, the
limits are not enforced.

## Coming soon

<Callout type="warn" title="Coming soon">
    The limits in this section are planned and are not available yet.
</Callout>

- **Monthly cost cap** - a limit on what a tenant spends in a calendar month.
- **Quotas** - limits on the number of members and on file storage.

## See also

- [Environment variables](/platform/use-bytechef/self-hosted/configuration/environment-variables#plan-limits-configuration) - every variable and its default.
