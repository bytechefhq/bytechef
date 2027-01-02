---
title: Plan Limits
description: Limit how many API, webhook, MCP and A2A requests a tenant may send per minute.
---

Plan limits cap what one tenant may consume, so that one tenant cannot slow down the others. The
limits that are available today are **request rate limits**. Nothing is limited by default.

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
- Runs started by a schedule or a polling trigger.

## Several nodes

`BYTECHEF_PLAN_ENFORCEMENT_PROVIDER` selects where requests are counted:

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

## Observability

Every refused request increments the `bytechef_plan_limit_rejection` counter. Its `limit` tag is `api`,
`sync`, `mcp` or `a2a`. The server also logs a warning with the name of the tenant, at most once per
minute for each tenant and limit.

Every request that was allowed because it could not be checked in Redis increments the
`bytechef_plan_limit_unchecked` counter, with the same `limit` tag. If this counter keeps growing, the
limits are not enforced.

## Coming soon

<Callout type="warn" title="Coming soon">
    The limits in this section are planned and are not available yet.
</Callout>

- **Workflow runs** - a limit on how many runs a tenant starts, and on how many run at the same time.
- **Monthly cost cap** - a limit on what a tenant spends in a calendar month.
- **Quotas** - limits on the number of members and on file storage.

## See also

- [Environment variables](/platform/use-bytechef/self-hosted/configuration/environment-variables#plan-limits-configuration) - every variable and its default.
