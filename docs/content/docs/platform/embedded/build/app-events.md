---
title: App Events
description: Define events your product fires to trigger embedded workflows.
---

![App Events overview](app-events/app-events-overview.png)

---

App Events are named events that originate in **your application** (for example `user.signed_up`, `order.placed` or `record.updated`). You declare each event on the **App Events** page with a JSON schema for its payload, and workflows start on it through the **App Event** trigger. Your application then fires the event by its name.

The flow is one-way: an App Event is the contract, and any number of workflows can subscribe to it. App Events do not return a result. To run a single workflow and get its answer back in the response, use a [Request trigger](/platform/embedded/build/request-triggers) instead.

## Key Features

| Feature | Description |
|---|---|
| Named contract | Each event has a name and a JSON schema describing its payload. |
| One event, many workflows | Firing an event starts every enabled workflow of the connected user that selected this event. Other workflows do not start. |
| Safe to retry | Every request carries a key. Repeat a request with the same key, and a workflow that already started does not start again. |
| Environment awareness | An event is available in every environment. Each request starts workflows in the environment named in its header. |

---

## How to Use

Managing App Events (creating, editing, deleting and listing them, in the UI or through the admin API) requires a tenant admin. The **New App Event** button appears only while the **Development** environment is selected.

### Creating an App Event

1. Click **New App Event** in the top-right corner.
2. Enter a **Name**. Your application uses this name in the address when it fires the event (see [Event names](#event-names)).
3. Enter the event's **Schema** as JSON: the structure of the payload your application sends. It documents the event's contract (see [Firing an App Event](#firing-an-app-event-from-your-application) for how the payload is delivered).
4. Click **Save**.

<!-- TODO screenshot: New App Event dialog showing the Name field and the JSON Schema code editor pre-filled with an example payload -->

The schema is a sample of the payload rather than a formal JSON Schema document. ByteChef derives the trigger's output fields from it, so the workflow editor can offer them as data pills. The dialog starts with this example:

```json
{
  "userId": "12345",
  "email": "user@example.com",
  "name": "John Doe",
  "eventType": "user.signed_up",
  "timestamp": "2026-05-18T10:00:00Z"
}
```

Note that you do **not** select workflows here. Workflows opt in to receive an event by adding an App Event trigger and picking this event's name (see below).

#### Event names

- A name can hold letters (`A` to `Z`, `a` to `z`), digits, `.`, `_` and `-`. It must start with a letter or a digit, and it can have at most 256 characters.
- A name must be unique. Creating or renaming an event with a name that is already used is refused with a `400`.
- Names are case-sensitive: `order.placed` and `Order.placed` are two events.

### Subscribing a workflow to an App Event

1. Open a workflow in the integration editor.
2. Add the **App Event** trigger (component: "App Event", trigger: "New Event").
3. In the trigger's properties, select the event in **App Event Id**. The dropdown lists every App Event defined on the App Events page. The field is required, and it does not accept an expression.
4. Save and publish the integration.

The trigger starts only for the event selected in it. A trigger with no event selected never starts. If a workflow has two App Event triggers with the same event, the event starts two runs, one for each trigger.

An App Event trigger starts only when your application fires its event, as described below. It cannot be started through a webhook address.

### Firing an App Event from your application

Send a `POST` request with the event's name at the end of the address. There are two routes, and both start the same workflows:

| Route | Credential | Use it from |
|---|---|---|
| `POST /api/embedded/v1/{externalUserId}/app-events/{eventName}` | Your API Key, or the JWT of that user | Your server |
| `POST /api/embedded/v1/app-events/{eventName}` | The end user's JWT | The browser |

See the [backend](/openapi/backend/embedded-webhook-app-event-trigger) and [frontend](/openapi/frontend/embedded-webhook-app-event-trigger) API reference.

A request has these parts:

| Part | Required | Description |
|---|---|---|
| `{externalUserId}` | On the long route | The connected user's id in your application, at most 50 characters. On the short route, the user is the JWT's `sub` claim. |
| `{eventName}` | Yes | The name of the App Event, with the same upper and lower case. |
| `Idempotency-Key` header | Yes | 1 to 255 characters, not blank. Names this one occurrence of the event. See [The idempotency key](#the-idempotency-key). |
| `X-Environment` header | No | `DEVELOPMENT`, `STAGING` or `PRODUCTION`. Without it, the event fires in `PRODUCTION`. |
| Body | No | The event's payload as JSON. |

ByteChef starts a run for every enabled workflow of the connected user that has an **App Event** trigger with this event selected: the workflows of their integration instances and the [automations](/platform/embedded/build/automations/automation-hub#copies-and-references) they activated, copies and references alike.

> **Check the external user id.** ByteChef creates a connected user the first time it sees a new id. If you mistype `{externalUserId}`, the request succeeds for a new user who has no workflows, and nothing starts.

#### From your server

```bash
curl -X POST "https://your-bytechef-host.example.com/api/embedded/v1/user-123/app-events/user.signed_up" \
  -H "Authorization: Bearer $API_KEY" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: signup-12345" \
  -H "X-Environment: PRODUCTION" \
  -d '{
    "userId": "12345",
    "email": "jane@example.com",
    "name": "Jane Doe",
    "eventType": "user.signed_up",
    "timestamp": "2026-05-18T10:00:00Z"
  }'
```

#### From the browser

```ts
const response = await fetch(`${baseUrl}/api/embedded/v1/app-events/order.placed`, {
    method: 'POST',
    headers: {
        Authorization: `Bearer ${jwtToken}`,
        'Content-Type': 'application/json',
        'Idempotency-Key': `order-${order.id}`,
        'X-Environment': 'PRODUCTION',
    },
    body: JSON.stringify({orderId: order.id, total: order.total}),
});
```

The short route accepts only the end user's JWT. An API Key does not work there and gets a `401`. Never put an API Key in browser code: anyone who opens the page can read it, and it can act for all of your connected users. The long route does not allow cross-origin requests, so call it from your server.

#### The payload

The body must be JSON, sent with `Content-Type: application/json`. Form data, XML and plain text are refused with a `415`. An empty body counts as an empty object.

The body becomes the **App Event** trigger's output, so later steps read its properties as variables. For the `user.signed_up` example above, a workflow step reads the email address as `${trigger_1.email}`. Shape the body to match the event's schema. ByteChef does not check the payload against the schema.

A JSON array starts one run, with the whole array as the trigger's output. To handle the items one by one, add a [Loop](/reference/flow-controls/loop_v1) to the workflow.

### The idempotency key

The key tells ByteChef whether a request is new or a repeat of an earlier one. Use a value that belongs to the occurrence, such as an order id, so that your application can send the same key again after a restart:

- **New occurrence** - send a new key.
- **Repeated request** - send the same key and the same body.

A key belongs to one connected user, one environment and one event. The same key for another user, another environment or another event is independent. When ByteChef compares two bodies, the order of the object keys and the spacing do not matter, but `1` and `1.0` are different values.

ByteChef keeps a key for at least 24 hours after its last use. After that, the same key starts the workflows again, so do not wait that long before you repeat a request. On a self-hosted server, change the time with [`BYTECHEF_EMBEDDED_APP_EVENT_IDEMPOTENCY_KEY_RETENTION`](/platform/use-bytechef/self-hosted/configuration/environment-variables#embedded-configuration).

> **The key protects the start of the workflows, not the calls that their steps make.** A step that is retried, or a run that you restart, can call an external service twice. See [Failures and Retries](/platform/embedded/monitor/failures-and-retries).

### The response

| Status | Meaning | What to do |
|---|---|---|
| `204`, no body | Every subscribed workflow has a run, from this request or from an earlier one with the same key. You also get `204` when no workflow is subscribed. | Nothing. Follow the runs in [Workflow Executions](/platform/embedded/monitor/workflow-executions). |
| `400` | The `Idempotency-Key` header is missing, blank or longer than 255 characters, or the body is not valid JSON. | Correct the request. |
| `401` | The credential was rejected, or the request has an unknown value in `X-Environment`. | See [Authentication problems](/platform/embedded/monitor/troubleshooting#authentication-problems). |
| `404` | No App Event has this name. | Check the name, including upper and lower case. |
| `409` | This key was already used for this user and event with a different body. | Do not repeat the request. Send a new key for a new occurrence, or the original body for a repeat. |
| `415` | The body is not sent as JSON. | Send JSON with `Content-Type: application/json`. |
| `500` | Some workflows could not be started, or ByteChef could not process the event. | Repeat the request with the same key and the same body. If the `500` does not go away, look at the workflows in `failedWorkflows`. |

When some workflows could not be started, the others still run. The body of the `500` then lists the workflows that did not start in `failedWorkflows`. Treat each entry as an opaque label. It is normally the uuid of the workflow:

```json
{
  "title": "App event dispatch failed",
  "status": 500,
  "detail": "The app event could not be dispatched to workflows: 6f1c2c0e-52b7-4c53-9c0e-0a6f0a3f1d11",
  "instance": "/api/embedded/v1/user-123/app-events/user.signed_up",
  "failedWorkflows": ["6f1c2c0e-52b7-4c53-9c0e-0a6f0a3f1d11"]
}
```

### Repeating a request

Repeat the request after a `500`, and also when no response arrives, for example after a network error or a timeout. Send the same key and the same body, and wait a little longer before each new attempt.

On a repeated request:

- A workflow that this key already started is not started again. This is also true when its run has failed, was stopped or was deleted.
- A workflow that was not started yet is started.
- ByteChef reads the list of subscribed workflows again. A workflow that was enabled after the first request starts too. A workflow that was disabled before it started does not start.

To run a workflow again after its run failed, fire the event with a new key. This starts every workflow that selected the event.

### Managing App Events

- **Edit** - update the event name or schema. After a rename, the triggers that selected the event keep working, but your application must fire the new name. The old name gives a `404`.
- **Delete** - remove the App Event. Firing its name then gives a `404`. A trigger that selected it never starts again until you select another event in it.

---

## After an upgrade

Earlier versions fired an event without its name, and every workflow with an App Event trigger started, whatever event it had selected. If you upgrade from such a version, check the following:

- **The old request forms are gone.** `POST /api/embedded/v1/app-events` and `POST /api/embedded/v1/{externalUserId}/app-events` no longer exist. Add the event's name to the address and send an `Idempotency-Key` header.
- **Triggers with no event selected stop starting.** Select the event in each App Event trigger, then publish the workflow and move your configurations to the new version. Copies that users made of an automation do not follow a new version. Open each copy, select the event in it and publish it. An event that is set by an expression counts as no event, because the trigger needs a fixed one. When an event is fired and ByteChef finds an enabled trigger with no event, it writes a warning with the workflow's id to the server log.
- **Duplicate event names were renamed.** Names are now unique. Of several events with the same name, the one with the lowest id kept its name. The others were renamed to `<name>-duplicate-<id>`, and very long names were shortened first. A trigger keeps the event it had selected, so a trigger on a renamed event no longer starts for the original name. Select the right event in it, or rename the events.
- **Some old names need attention.** An existing name with a space still works when you URL-encode it in the address. A name with a character that the server refuses in an address, such as `/`, `\`, `;` or `%`, cannot be fired until you rename the event.
- **Bodies must be JSON.** Other content types are refused.
- **A JSON array starts one run.** Before, each item of the array started its own run. Add a Loop to workflows that relied on this, also to the copies that users made of an automation.
- **App Event triggers no longer start through a webhook address.**

### Automations used by reference

This applies to [automations that connected users use by reference](/platform/embedded/build/automations/automation-hub#copies-and-references). When a new version of a workflow is rolled out to these users, ByteChef checks the workflow first. If it has an App Event trigger with no event selected, the check fails and the workflow is switched off for them. None of its triggers start it then, not only the App Event trigger. A trigger that is disabled in the workflow counts too.

To avoid this, select an event in every App Event trigger, or remove the triggers you do not use, before you release a new version. If a workflow is already switched off, correct it and release another version. It is then switched on again for the users who had it enabled.

---

## Example use cases

- **User signup** - your app fires `user.signed_up`; workflows sync the new user to the customer's CRM and Mailchimp.
- **Order placed** - your app fires `order.placed`; workflows create an invoice in the customer's accounting tool and post to Slack.
- **Record updated** - your app fires `record.updated`; workflows sync the change to whatever third-party store the customer has connected.

## Related

- [Request Triggers](/platform/embedded/build/request-triggers) - run one workflow and return its result in the response.
- [Automation Code Workflows](/platform/embedded/build/automations/automation-code-workflows) - how automations by reference start on an App Event.
