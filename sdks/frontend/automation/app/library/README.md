# @bytechef/app

`@bytechef/app` is the SDK for ByteChef Apps. It runs on the server of your app; only `@bytechef/app/files` and
`@bytechef/app/chat` are made for the browser. Each instance of an app holds one key that works only against ByteChef, and an instance can sign its users in
through ByteChef. An administrator allow-lists what the app may do: the API collections it can call, the workflows it can
start, the connections it can use and the actions, tools and proxy requests on each connection. Everything else is refused
by ByteChef, whatever the app asks for. The key stays on your server and never reaches the browser.

- **Core client** - API Platform endpoints, workflows, actions, tools, data tables, and a proxy for raw API calls, from any
  server-side JavaScript, plus `context` (the instance's settings) and `auth` (the sign-in flow).
- **TanStack Start** - a middleware (`@bytechef/app/tanstack-start`) and ready-made server functions
  (`@bytechef/app/tanstack-start/server-fns`).
- **Files in the browser** - `@bytechef/app/files` uploads a file, loads a picture and downloads a file through two routes of
  your app.
- **Chat with an agent** - one route of your app and the hook of `@bytechef/app/chat` give a page a chat with an agent that
  was confirmed for the app.
- **Vercel AI SDK** - one call turns the app's tools and workflows into tools for `generateText`.

## Install

```bash
npm install @bytechef/app
```

Keep it under `dependencies`, not `devDependencies`: TanStack Start compiles server functions from the app's
dependencies when it builds. For the AI SDK adapter, also install `ai`, a model provider package (the example below uses `@ai-sdk/anthropic`) and `zod`, which `ai`
itself requires (`@bytechef/app` does not use it):

```bash
npm install ai @ai-sdk/anthropic zod
```

`@tanstack/react-start`, `ai` and `react` (18 or later, for `@bytechef/app/chat`) are optional peer dependencies; install the
ones you use.

## Environment

| Variable                  | Value                                                                                                                          |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| `BYTECHEF_URL`            | The ByteChef server URL, for example `https://app.example.com`: http or https, without a user, a password or a query.          |
| `BYTECHEF_APP_KEY`        | The app's key.                                                                                                                 |
| `BYTECHEF_SESSION_SECRET` | Seals the sign-in cookies (TanStack Start sign-in only). At least 32 random characters, for example `openssl rand -base64 48`. |

Create the key on the app instance in ByteChef with **Rotate key** (or `bytechef automation app key rotate`), and set
`BYTECHEF_URL` and `BYTECHEF_APP_KEY` in the server environment.

> **Never prefix these variables with `VITE_`** (or any other prefix your bundler exposes to the browser). A prefixed
> variable is compiled into the client bundle and the key would be public. The client refuses to be created when it
> detects a browser (`window` is defined).

The variables are read when the first request is made. Options passed to `createBytechefClient` (`url`, `appKey`,
`timeoutMs`, `contextTtlMs`, `userToken`, `fetch`) take precedence over the environment. The SDK reads no variable for
the app's public URL: pass `appUrl` to the TanStack Start sign-in options (the scaffolded app reads `APP_URL` itself).
A `fetch` of your own must honor `redirect: 'manual'`, or it may send the key and the user token to another server.

## Core client

```ts
import {BytechefAppError, createBytechefClient} from '@bytechef/app';

const bytechef = createBytechefClient();
// or: createBytechefClient({url: 'https://app.example.com', appKey: process.env.MY_KEY, timeoutMs: 30_000});

// Which call to use: an API Platform endpoint by default; a workflow for long-running, approval-waiting or background
// runs; an action or tool for a single operation or an app's own LLM; the proxy only for a raw call no action covers.

// API collections bound to the app. `path` is v{version}/{contextPath}/{endpointPath}. A status the workflow chose
// (a 400 included) comes back as data; an error ByteChef itself answers (an unknown endpoint, an unavailable
// collection, a disabled app, a failed or timed-out workflow) throws.
const collections = await bytechef.api.list();
const reply = await bytechef.api.call<{id: number}>({
    body: {name: 'Ada'},
    method: 'POST',
    path: 'v1/crm/contacts',
    query: {dryRun: 'true'},
});

console.log(reply.status, reply.headers, reply.body);

// Workflows bound to the app.
const workflows = await bytechef.workflows.list();

const controller = new AbortController();

const run = await bytechef.workflows.execute(
    'onboard-customer',
    {email: 'ada@example.com'},
    {signal: controller.signal, wait: true}
);

const sameRun = await bytechef.workflows.getRun(run.runId);

// A background run: answered at once with a running run; poll getRun for the result.
const started = await bytechef.workflows.execute('export-contacts', {listId: '7'}, {waitSeconds: 0});

// Connections bound to the app and what each one allows.
const bindings = await bytechef.connections.list();
const actions = await bytechef.actions.list(); // allowed actions with input JSON Schemas

// Run an allowed action through a binding. `componentVersion` is optional.
const created = await bytechef.actions.execute('crm', 'createContact', {email: 'ada@example.com'});

// Tools, shaped for LLM function calling. `name` is the binding key upper-cased, `__`, then the tool name in UPPER_SNAKE.
const tools = await bytechef.tools.list();
const found = await bytechef.tools.execute('crm', 'searchContacts', {query: 'ada'});
const sameTool = await bytechef.tools.executeByName('CRM__SEARCH_CONTACTS', {query: 'ada'});

// A raw HTTP request through a binding, when the app's proxy allows it.
const response = await bytechef.proxy('crm', {
    body: {name: 'Ada'},
    method: 'POST',
    path: '/v1/contacts',
    query: {dryRun: ['true']},
});

console.log(response.status, response.json());
```

Every call also accepts `{signal}` to cancel it. Results are typed through a generic you supply
(`actions.execute<Contact>(...)`, `tools.execute<T>`, `tools.executeByName<T>`); the SDK does not validate them.

`tools.executeByName` maps the flat name through the tool listing, cached for 60 seconds (`TOOL_LISTING_TTL_MS`) and
fetched once more on a miss. Concurrent calls share one listing request: a call's `signal` stops only that call's
wait, the shared request is bounded by `timeoutMs`, and a failed listing request is not cached.

Every request carries the key as a bearer token. The client times out a request after 70 seconds by default
(`timeoutMs`, which must be positive), and the two calls for [files](#files) after at least 130; the timeout covers
reading the response body as well as the headers. Nothing is retried. A workflow's `waitSeconds` must be shorter than
`timeoutMs` - raise `timeoutMs` to hold longer.

### Proxy results

`bytechef.proxy(bindingKey, request)` resolves to a `ProxyResult`:

| Member         | Meaning                                                                        |
| -------------- | ------------------------------------------------------------------------------ |
| `status`       | The upstream HTTP status.                                                      |
| `headers`      | The upstream headers, each name mapped to a list of values.                    |
| `body`         | The body as received: text for `UTF8`, base64 for `BASE64`; `null` when empty. |
| `bodyEncoding` | `'UTF8'` or `'BASE64'`.                                                        |
| `text()`       | The body as a string (a base64 body is decoded as UTF-8 on the first call).    |
| `json<T>()`    | The body parsed as JSON; throws when it is not JSON.                           |
| `bytes()`      | The body as a `Uint8Array`; every call returns a fresh copy.                   |

A proxy request is `{method, path, query?, headers?, body?, contentType?}`. A request `body` is a string, a plain
object or array (sent as JSON), or binary data - an `ArrayBuffer`, any typed
array, a `DataView` or a Node `Buffer` - sent as base64 (only the bytes the view covers). A response body marked
`BASE64` that is not base64 rejects the call with `INVALID_RESPONSE`. The upstream status is data: a `404` from the
upstream API is a `ProxyResult` with `status: 404`, not an exception.

### Workflows

`workflows.execute(key, input, options)` starts a run. The options:

| Option         | Meaning                                                                                                                                                                                                                                                                                                                                                                      |
| -------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `wait`         | `false` (default) returns the run as the server first reports it. `true` polls until the run is `COMPLETED`, `FAILED` or `CANCELLED`, and stops at `APPROVAL_REQUIRED`. `'approval'` keeps polling through approvals.                                                                                                                                                        |
| `signal`       | Aborts the wait.                                                                                                                                                                                                                                                                                                                                                             |
| `waitSeconds`  | How long the server holds the first request before answering with a running run. Must be shorter than the client's `timeoutMs`; otherwise `execute` throws a `RangeError` and sends nothing. When omitted and the server's 30-second default would not end at least 5 seconds before `timeoutMs`, `execute` sends `timeoutMs` in whole seconds minus 5 (at least 0) instead. |
| `pollDelaysMs` | Delays between polls; the last one repeats. Defaults to 1, 2, 3, 4, 5, 5, ... seconds; each delay is at least 100 ms.                                                                                                                                                                                                                                                        |

**Waiting has no time limit of its own** - only `signal` stops it, so pass one when the run might take long.

An aborted wait throws `ABORTED` carrying the run's `runId`, and a poll that fails keeps its code, message and status
and gains the `runId`. In both cases the run keeps going on ByteChef; resume watching it with `getRun`:

```ts
try {
    await bytechef.workflows.execute('onboard-customer', input, {signal: AbortSignal.timeout(30_000), wait: true});
} catch (error) {
    if (error instanceof BytechefAppError && error.runId) {
        const run = await bytechef.workflows.getRun(error.runId);
    }
}
```

A run's `status` is `RUNNING`, `APPROVAL_REQUIRED`, `COMPLETED`, `FAILED` or `CANCELLED`. A run's `result` is set when it
completed, `error.message` when it failed, and `approvalFormUrl` (when the server has a public URL) when it waits for a
person.

### Data tables

`bytechef.tables` reads and writes the ByteChef data tables that were confirmed for the app. Every call says whose rows
it means: `tables.own` for the rows of the signed-in person, `tables.all` for the rows of everybody. There is no
`tables.list`, so the choice can't be forgotten, and ByteChef refuses a choice that does not fit the table.

```ts
const tables = await bytechef.tables.describe(); // keys, columns, operations, `available`, `needsUser`; no rows

const {rows, total} = await bytechef.tables.all.list('products', {
    conditions: [[{column: 'price', operation: 'LESS', value: 100}]],
    limit: 20,
    offset: 0,
    sorts: [{column: 'name', direction: 'ASC'}],
});

const {groups} = await bytechef.tables.all.summarize('products', {
    groupBy: [{column: 'created', unit: 'MONTH'}, {column: 'category'}],
    measures: [{column: 'price', function: 'AVERAGE', name: 'averagePrice'}],
    timeZone: 'Europe/Zagreb',
});
// groups[0]: {keys: {created: '2026-12-01', category: 'Office'}, values: {averagePrice: 49.5}}

// `own` needs the token of the signed-in person: one client per person, never shared.
const signedIn = createBytechefClient({userToken});

const {options} = await signedIn.tables.own.options('requests', {column: 'customer', search: 'Ana'});
const [customer] = options;

if (!customer) {
    throw new Error('No customer found');
}

const request = await signedIn.tables.own.insert('requests', {customer: customer.id, title: 'New laptop'});

await signedIn.tables.own.update('requests', request.id, {title: 'New laptop, 16 inches'});
await signedIn.tables.own.delete('requests', request.id);
```

`userToken` is the person's access token: the [auth](#sign-in-context-and-auth) calls give it to you. With the TanStack Start
[sign-in](#sign-in) middleware, `context.bytechef` is already such a client.

| Call                              | Resolves to                                                                               |
| --------------------------------- | ----------------------------------------------------------------------------------------- |
| `list(tableKey, query?)`          | `{rows, total}`: one page of rows, 50 unless `limit` says otherwise (at most 200)         |
| `insert(tableKey, values)`        | the new row                                                                               |
| `update(tableKey, rowId, values)` | the row after the update; columns you leave out keep their value                          |
| `delete(tableKey, rowId)`         | nothing                                                                                   |
| `summarize(tableKey, query)`      | `{groups, isTruncated, timeZone}`: a count, sum, average, minimum or maximum per group    |
| `options(tableKey, query)`        | `{options, isTruncated}`: the rows a link column may point to, for a choice in a form     |
| `tables.describe()`               | the tables the app may use, one entry per key and kind of rows; needs no signed-in person |

`conditions` is a list of groups: a row fits when it fits every condition of at least one group. No conditions means
every row. A link column comes as `null` or `{id, label, values}`; to write it or to compare with it, send only the
`id`. When the app may not read a table, `insert` and `update` resolve to a row with only its `id`.

`summarize` returns 100 groups unless `limit` says otherwise (at most 500). `timeZone` is the zone in which the days,
weeks and months of a date and time column start. Without it, or with a name the server doesn't know, they start in UTC;
the `timeZone` of the answer says which one was used. ByteChef computes at most 4 summaries of an app instance at the
same time, and 10 on one server. A call that finds no free place in time throws `APP_CALL_LIMIT_EXCEEDED` (429), so keep
a result for a while instead of asking for each visitor.

`options` returns at most 50 rows, with an `offset` of up to 10,000; narrow the choice with `search`. `isTruncated` says
that there are more.

Dates come as text, `2026-12-24` for a date and `2026-12-24T10:15:30Z` for a date and time, and are written as ISO text
the same way. A JavaScript `Date` is sent as its UTC time, so a date column stores its UTC day, which can be the day before
or after the local one.

A server function that lists the requests of the signed-in person, in an app with the [sign-in](#sign-in) middleware.
`src/start.ts` must import this `requestMiddleware` and register it, instead of creating its own as shown there:

```ts
import {bytechefRequestMiddleware} from '@bytechef/app/tanstack-start';
import {createServerFn} from '@tanstack/react-start';

export const requestMiddleware = bytechefRequestMiddleware();

const [, withUser] = requestMiddleware;

interface RequestSummary {
    id: number | string;
    title: string;
}

export const listMyRequests = createServerFn({method: 'GET'})
    .middleware([withUser])
    .handler(async ({context}): Promise<RequestSummary[]> => {
        if (!context.user) {
            throw new Error('Sign in to see your requests');
        }

        const {rows} = await context.bytechef.tables.own.list('requests', {
            sorts: [{column: 'title', direction: 'ASC'}],
        });

        return rows.map((row) => ({id: row.id, title: String(row.title ?? '')}));
    });
```

Before you publish an app that uses data tables:

- **Your server decides who may call.** A server function that lists rows is open to everyone who can reach the app,
  unless it checks who is signed in.
- **Use `own` for rows that belong to a person.** It needs the token of that person (`userToken`); without one it throws
  `APP_USER_REQUIRED` (401), for which `isSignInRequired` is true. An app whose sign-in is switched off can't use `own`
  at all: nobody can sign in there, so look at `userAuthMode` from `context.get()` before you send someone to sign in.
  `all` also needs a signed-in person when ByteChef stores the caller's id in new rows; `needsUser` in `describe()`
  says so.
- **When a new version adds an owner column, change the code from `all` to `own` in the same commit.** Until that
  version is live in ByteChef, `own` is refused (`APP_DATA_TABLE_REQUEST_INVALID`), and from then on `all` is. That is
  on purpose: the new code never shows everybody's rows.
- **Without a deployment connection, adding or removing an owner column on a table in use stops its calls** between the
  two steps, new code and new version. To avoid the gap, add a second key for the same table with the owner column,
  switch the version in ByteChef first, then the code, and remove the old key in a later version. The old key must not
  write the owner column, or its callers could choose the owner of a row. It still opens all rows until the version
  without it is live.
- **Rows written before a table got its owner column have no owner,** so nobody sees them through `own` until somebody
  fills the column.
- **`own.options` returns all rows of the linked table,** not only those of the person.
- **All visitors without a sign-in share one limit of calls per minute,** 600 for each app instance unless your ByteChef
  server sets another; a signed-in person has a limit of their own. Keep what a public page shows for a while instead of
  asking for each visitor. A call over the limit throws `APP_CALL_LIMIT_EXCEEDED` (429), and `error.retryAfterSeconds`
  says how long to wait.
- **Call `tables.describe()` once and keep the answer for a while,** for example in a variable of the server module. It
  changes when another version of the app goes live, a need is confirmed, connected to another table or withdrawn, or a
  data table changes, so load it again from time to time. Each call reads the tables from the database, so don't call it
  for every visit.
- **Check column names, conditions and row ids that come from a browser** before you pass them on. The app may ask for
  everything that was confirmed for it, so ByteChef does not refuse them for you.

**Large ids and numbers.** JavaScript holds whole numbers exactly only up to 9007199254740991. A larger id or number
comes as text, so an `id` is a number or a string. A decimal number with more digits than JavaScript can hold comes as
text too, such as `"1234567890.123456789"`, so any number in a row can be a string. Keep it as it came: don't call
`Number(id)`, and compare ids as `String(first) === String(second)`. Pass it back the same way, as a row id, as the
value of a link or in a condition; text is accepted for number columns too. A number that JavaScript can't hold exactly,
`NaN` and `Infinity` throw a `RangeError`, and nothing is sent.

Nothing is retried. After a `TIMEOUT`, `NETWORK_ERROR`, `INVALID_RESPONSE` or `HTTP_ERROR` a row may have been written all
the same, so look before you insert it again.

#### Files

A File column holds one file per row. `own` and `all` have two calls for it:

| Call                                           | Resolves to                                                                       |
| ---------------------------------------------- | --------------------------------------------------------------------------------- |
| `uploadFile(tableKey, column, file, options?)` | `{uploadId, name, size, type, isPicture}`: a file that no row has yet             |
| `getFile(tableKey, rowId, column, options?)`   | a `Response` with the whole file, as an attachment, that a route can return as is |

```ts
const signedIn = createBytechefClient({userToken});

// `photo` is a File, for example from `await request.formData()`; a Blob needs the option `name`
const upload = await signedIn.tables.own.uploadFile('requests', 'photo', photo);
const request = await signedIn.tables.own.insert('requests', {photo: upload, title: 'Broken screen'});

const response = await signedIn.tables.own.getFile('requests', request.id, 'photo');
```

- **`uploadFile` sends the bytes as they are, so a photo keeps the place where it was taken.** Remove it before the call
  when others should not see it. `uploadFile` of [`@bytechef/app/files`](#files-in-the-browser) does that in the browser for
  JPEG, PNG and WebP pictures.
- **Only a signed-in person can upload,** with `own` and with `all`, also in an app that is open to visitors. Without a
  `userToken` the call throws `APP_USER_REQUIRED` (401). `getFile` needs one only where `list` does.
- **An upload belongs to a row only after an `insert` or an `update` took it,** by the same person. Pass the answer of
  `uploadFile` as the value of the column; the SDK sends only its `uploadId`. An upload that no row takes is removed after
  a day. `null` in an `update` removes the file of the cell.
- In a row the column comes as `null` or `{id, name, size, type, isPicture}` (`TableFile`).
- **Your server decides who may read a file.** `tables.all.getFile` opens the file of every row the app may read, so check
  a row id that comes from a browser.
- **Return the `Response` of `getFile` with its headers.** They are `Content-Type`, `Content-Disposition`,
  `Content-Security-Policy`, `X-Content-Type-Options`, `Cache-Control` and `Cross-Origin-Resource-Policy`, and they keep
  an uploaded web page with a script from running as a page of your app. Never set `Content-Disposition` to `inline`. An
  answer that comes without this protection is refused as `INVALID_RESPONSE`.
- **Show a file inside a page only when its `isPicture` is `true`,** never by its `type`, because the type can come from
  the file's name. Never open a file from a `blob:` or `data:` URL in a tab or a frame; save it with a download link.
- `getFile` lists each read in the activity of the app. Pass `{purpose: 'SHOW'}` when the app only shows a picture.
- Both calls hold the file in the memory of your server and wait 130 seconds, or `timeoutMs` when that is longer. The
  largest file is `maxFileSizeBytes` of `context.get()`: `0` means that uploads are off, and an older ByteChef leaves it
  out. Compare `file.size` with it before you upload: ByteChef can refuse a large file before it has read all of it, and
  the call then sometimes throws `NETWORK_ERROR` instead of `APP_FILE_TOO_LARGE` or `APP_CALL_LIMIT_EXCEEDED`.
- ByteChef limits how many files are sent and read at the same time and in a minute. A call above that throws
  `APP_CALL_LIMIT_EXCEEDED` (429) with `error.retryAfterSeconds`.

### Agents

`bytechef.agents` talks to the agents that were confirmed for the app, for the signed-in person. In an app with TanStack Start
the [chat route](#chat-with-an-agent) does this for you.

```ts
const {agentLabel, conversation, maxMessageLength, remembers} = await bytechef.agents.getChat('support');

const conversationId = conversation?.id ?? crypto.randomUUID();

await bytechef.agents.sendMessage('support', conversationId, {clientMessageId: crypto.randomUUID(), text: 'Hello'});

const {id} = await bytechef.agents.uploadFile('support', new File(['a;b'], 'list.csv')); // goes into fileIds of a message

const events = await bytechef.agents.openEvents('support', conversationId, {signal}); // a ReadableStream of bytes
```

- Every conversation belongs to one person, one agent and one instance of the app. So the client needs a `userToken`; without
  one a call throws `APP_USER_REQUIRED`, also in an app with the sign-in `OPTIONAL` or `NONE`.
- `sendMessage` starts a conversation when its id, a UUID, is new. It resolves with the answer while that is still empty. The
  same `clientMessageId` again gives the same answer and does not run the agent a second time, so send the same one when you
  don't know whether a message arrived.
- `openEvents` follows the last answer as [server-sent events](https://developer.mozilla.org/docs/Web/API/Server-sent_events):
  `snapshot` with the text so far, `text` with an `offset` and more text, `working` about every 15 seconds, and `done` or
  `failed` with the finished answer. `timeoutMs` covers only the time until the stream opens; after that your `signal` ends it.
  ByteChef ends it soon after the access token was renewed or has expired: open it again with a client that has the new token.
- `getConversation`, `listConversations` (the last 50), `deleteConversation` and `stopAnswer` do what they say.
- An answer that waits for a person stays `RUNNING` and has an open request in `requests`. `answerRequest('support',
  conversationId, requestId, {approved: true})` answers an approval, and `{answers: [{optionIndexes: [0]}]}` answers questions,
  one entry for each question in its order, with `other` for a text of the person. See
  [approvals and questions](#approvals-and-questions).

### Sign-in: `context` and `auth`

Both are on the client and run on the server only.

```ts
const context = await bytechef.context.get();
// context.userAuthMode: 'NONE' | 'OPTIONAL' | 'REQUIRED'; also appId, appName, appInstanceId, appInstanceName,
// environment, configuration, issuer, clientId, authorizationEndpoint, tokenEndpoint, maxFileSizeBytes

const {codeVerifier, state, url} = await bytechef.auth.createAuthorizationRequest({redirectUri});
// redirect the browser to `url`; keep `state` and `codeVerifier` on the server until the callback

const tokens = await bytechef.auth.exchangeCode({code, codeVerifier, redirectUri});
const refreshed = await bytechef.auth.refresh({refreshToken: tokens.refreshToken ?? ''});

const signedIn = createBytechefClient({userToken: tokens.accessToken});
const user = await signedIn.auth.getCurrentUser(); // GET /me
```

- `context.get()` is `GET /context`. It is kept per client for `contextTtlMs` (default 60 seconds, `DEFAULT_CONTEXT_TTL_MS`;
  `0` fetches on every call after an answer). Concurrent callers share one fetch and a failed fetch is not kept;
  `context.invalidate()` drops the entry. The endpoints and client id come from it: nothing is hardcoded and ByteChef
  serves no OpenID discovery document.
- `auth.createAuthorizationRequest` builds an authorization code request with PKCE S256 and the scope
  `openid profile app:use`. `exchangeCode` and `refresh` post form-encoded to the token endpoint with the `client_id` and
  no `Authorization` header, and never follow a redirect. Refresh tokens rotate: store the returned `refreshToken`, the one
  you sent is spent. The instance key is never sent to the authorization server, and the ID token is neither decoded nor
  returned.
- A client created with `userToken` sends it as `X-ByteChef-User-Token` on every request, next to the key; ByteChef
  checks that the user may use the instance on every call. `getCurrentUser()` returns the user's `id`, `login`, `email`,
  `firstName`, `lastName`, `workspaceRole` and `scopes`, and throws `APP_USER_REQUIRED` without a request when the client
  has no `userToken`.
- `isSignInRequired(error)` is true for `APP_USER_REQUIRED`, `APP_USER_TOKEN_INVALID` and `SESSION_ENDED`, not for
  `APP_USER_FORBIDDEN`. `isSameState(expected, received)` compares the `state` in constant time.
- There is no `revoke`: signing out clears your own session only, and the tokens live until they expire or an
  administrator revokes the grant.

## Errors

Every failure is a `BytechefAppError` with `code`, `message`, and, when known, `status` (the HTTP status), `runId` and
`retryAfterSeconds` (how long to wait, when the answer named it in whole seconds; the token requests of `auth` do not set
it).

Codes the client raises itself:

| Code                    | Meaning                                                                                                                                                                                                                                                              |
| ----------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `NETWORK_ERROR`         | ByteChef could not be reached, or reading its answer failed.                                                                                                                                                                                                         |
| `TIMEOUT`               | ByteChef did not answer within `timeoutMs`.                                                                                                                                                                                                                          |
| `ABORTED`               | The `signal` you passed was aborted. Carries `runId` when a workflow wait was aborted.                                                                                                                                                                               |
| `HTTP_ERROR`            | An error status without a ByteChef error body (a proxy or gateway in between); `status` is set.                                                                                                                                                                      |
| `INVALID_RESPONSE`      | A success status whose body is empty, not JSON, or not the JSON array or object the endpoint returns, or a proxy body marked `BASE64` that is not base64; check that `BYTECHEF_URL` points at the ByteChef server.                                                   |
| `INVALID_PATH`          | An API path has a `.` or `..` segment, or a table key, a row id, an agent key or the id of a conversation is empty, `.` or `..`; nothing was sent.                                                                                                                   |
| `REDIRECTED`            | ByteChef's address answered with a redirect. The SDK follows none, so the key and the user token reach no other server: correct `BYTECHEF_URL`, for example https instead of http. From `api.call` it can also be a redirect the endpoint's workflow answers itself. |
| `APP_TOOL_NOT_FOUND`    | `tools.executeByName` found no tool of that name that the app may use.                                                                                                                                                                                               |
| `SIGN_IN_UNAVAILABLE`   | The instance has no OAuth2 client (no URL, or sign-in off), so `auth` cannot start a sign-in.                                                                                                                                                                        |
| `SESSION_ENDED`         | The authorization server refused the code or the refresh token (`invalid_grant`): the user signs in again.                                                                                                                                                           |
| `SIGN_IN_MISCONFIGURED` | The token endpoint refused the client or the request (`invalid_client`, a redirect URI mismatch, ...) or answered with a redirect, which is never followed. Signing in again does not help.                                                                          |
| `RATE_LIMITED`          | The token endpoint answered 429.                                                                                                                                                                                                                                     |

Refusals and failures from ByteChef arrive with the server's own `code`, `message` and `status`:

- `APP_*` codes such as `APP_DISABLED`, `APP_OPERATION_NOT_ALLOWED` (the allow-list refuses the call),
  `APP_CONNECTION_UNAVAILABLE`, `APP_WORKFLOW_INPUT_INVALID`, `APP_WORKFLOW_NOT_FOUND`, `APP_WORKFLOW_RUN_NOT_FOUND`,
  `APP_WORKFLOW_UNAVAILABLE`, `APP_EXECUTION_TIMEOUT`, `APP_EXECUTION_FAILED` (an API endpoint's workflow failed) and
  the `APP_PROXY_*` family.
- `APP_USER_REQUIRED` (401, the instance requires a signed-in user), `APP_USER_TOKEN_INVALID` (401, the token is
  expired, revoked or not for this instance) and `APP_USER_FORBIDDEN` (403, the user may not use the instance).
- For data tables: `APP_DATA_TABLE_NOT_FOUND` (no table under this key), `APP_DATA_TABLE_ROW_NOT_FOUND` (no such row, or
  with `own` a row of someone else), `APP_DATA_TABLE_REQUEST_INVALID` (a column, value, condition or kind of rows that does
  not fit), `APP_CALL_INVALID` and `APP_CALL_TOO_LARGE` (the request itself), `APP_DATA_TABLE_UNAVAILABLE` (the table is gone
  or changed), `APP_DATA_TABLE_LINKED_ROW_NOT_FOUND`, `APP_DATA_TABLE_ROW_IN_USE`, `APP_DATA_TABLE_DELETE_NOT_ALLOWED`,
  `APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED`, `APP_DATA_TABLE_TIMEOUT` and `APP_CALL_LIMIT_EXCEEDED`.
- For [files](#files) in a data table, also from an insert or an update that takes an upload: `APP_FILE_NOT_FOUND` (404, no
  such row, no file in it, or with `own` a row of someone else), `APP_FILE_UPLOAD_NOT_FOUND` (409, the upload is gone, used
  or of someone else), `APP_FILE_TOO_LARGE` (413), `APP_FILE_EMPTY` (400), `APP_FILE_NAME_INVALID` (400),
  `APP_FILE_NOT_RECEIVED` (400, the file did not arrive completely) and `APP_FILE_SPACE_EXCEEDED` (507). When ByteChef can't
  store or read a file, it answers 500 `APP_EXECUTION_FAILED`; the activity of the app then says "The file could not be
  stored" or "The file could not be read". When the sending stops in the middle, the server itself can answer 408, which
  is an `HTTP_ERROR`.
- For [agents](#agents): `APP_AGENT_NOT_FOUND` (404, no confirmed agent under this key), `APP_AGENT_UNAVAILABLE` (409, the
  agent can't run, for example because its project is not deployed), `APP_CONVERSATION_NOT_FOUND` (404, also for a
  conversation of someone else or with another agent), `APP_CHAT_MESSAGE_INVALID` (400), `APP_CHAT_ANSWER_RUNNING` (409),
  `APP_CHAT_DAILY_LIMIT_REACHED` (429), `APP_CHAT_REQUEST_CLOSED` (409, somebody has decided or it has expired),
  `APP_CHAT_REQUEST_FAILED` (409, try again), `APP_CHAT_REQUEST_INVALID` (400), `APP_CHAT_REQUEST_NOT_ALLOWED` (403) and
  `APP_CALL_LIMIT_EXCEEDED` (429).
- `UNAUTHORIZED` - ByteChef rejected the app key (`APP_DISABLED` when the app is disabled).
- `COMPONENT_ERROR` - the action or tool itself failed.
- `PROVIDER_ERROR` - the external service behind the connection answered with an error.

An older ByteChef without `/actions` answers 404, which `actions.list` raises as `HTTP_ERROR` with `status` 404.

A workflow run that failed is **data, not an error**: `workflows.execute` resolves with `status: 'FAILED'` and an
`error`. Only failing to start or follow the run throws.

## TanStack Start

`@bytechef/app/tanstack-start` and `@bytechef/app/tanstack-start/server-fns` need `@tanstack/react-start` 1.168.10 or
later (Node 22.12 or later). 1.168.10 is the first version that exports `createCsrfMiddleware`, which
`bytechefRequestMiddleware` builds its CSRF check from; with an older version the app fails to build or start
(a missing export, or the error `bytechefRequestMiddleware` throws under the dev server) instead of running server
functions without that check.

### Your own server functions (recommended)

`bytechefMiddleware(options?)` puts a configured client on the server function's context as `context.bytechef`. Build
server functions on it that expose exactly what your app needs:

```ts
import {bytechefMiddleware} from '@bytechef/app/tanstack-start';
import {createServerFn} from '@tanstack/react-start';

interface ContactSummary {
    email: string;
    name: string;
}

const withBytechef = bytechefMiddleware();
// or: bytechefMiddleware({url: 'https://app.example.com', appKey: process.env.MY_KEY});

export const findContacts = createServerFn({method: 'POST'})
    .middleware([withBytechef])
    .validator((input: unknown) => {
        if (typeof input !== 'object' || input === null || typeof (input as {query?: unknown}).query !== 'string') {
            throw new TypeError('query must be a string');
        }

        return {query: (input as {query: string}).query};
    })
    .handler(({context, data}) =>
        context.bytechef.tools.executeByName<ContactSummary[]>('CRM__SEARCH_CONTACTS', {query: data.query})
    );
```

A server function's handler must return a concrete JSON-serialisable type, not `unknown`; give `executeByName`,
`execute` and the like a type argument that describes the result.

Call it from a component or loader: `await findContacts({data: {query: 'ada'}})`.

Use `.validator(...)`, not `.inputValidator(...)`, which is deprecated. TanStack Start compiles `createServerFn` only
when it is declared at the top level of a module, so a function that builds server functions inside it does not work;
this is also why the ready-made functions below read the environment and cannot take options.

### Ready-made server functions

For quick starts, `@bytechef/app/tanstack-start/server-fns` exports eleven ready-made server functions, configured from
`BYTECHEF_URL` and `BYTECHEF_APP_KEY`. When `bytechefAuthMiddleware()` is registered as request middleware, they use the
client it put on `context.bytechef`, so a signed-in user's calls carry that user's token:

| Server function      | Call                                                                        | Resolves to                             |
| -------------------- | --------------------------------------------------------------------------- | --------------------------------------- |
| `listApiCollections` | `listApiCollections()`                                                      | the bound API collections               |
| `callApi`            | `callApi({data: {method, path, query?, headers?, body?}})`                  | `{body, headers, status}`               |
| `listConnections`    | `listConnections()`                                                         | the bindings                            |
| `executeAction`      | `executeAction({data: {bindingKey, actionName, input, componentVersion?}})` | the action result                       |
| `listTools`          | `listTools()`                                                               | the tools                               |
| `executeTool`        | `executeTool({data: {bindingKey, toolName, input}})`                        | the tool result                         |
| `executeToolByName`  | `executeToolByName({data: {name, input}})`                                  | the tool result                         |
| `proxy`              | `proxy({data: {bindingKey, request}})`                                      | `{body, bodyEncoding, headers, status}` |
| `listWorkflows`      | `listWorkflows()`                                                           | the workflows                           |
| `executeWorkflow`    | `executeWorkflow({data: {workflowKey, input, waitSeconds?}})`               | the run, after the server's hold        |
| `getWorkflowRun`     | `getWorkflowRun({data: {runId}})`                                           | the run                                 |

```ts
import {executeAction} from '@bytechef/app/tanstack-start/server-fns';

const result = await executeAction({
    data: {actionName: 'createContact', bindingKey: 'crm', input: {email: 'ada@example.com'}},
});
```

#### Long-running workflows

The ready-made `executeWorkflow` does not wait for a run to finish. It returns the run after the server's `waitSeconds`
hold - still `RUNNING`, or `APPROVAL_REQUIRED`, for a long run - and the browser polls `getWorkflowRun`:

```ts
import {executeWorkflow, getWorkflowRun} from '@bytechef/app/tanstack-start/server-fns';

let run = await executeWorkflow({
    data: {input: {email: 'ada@example.com'}, waitSeconds: 10, workflowKey: 'onboard-customer'},
});

while (run.status === 'RUNNING') {
    await new Promise((resolve) => setTimeout(resolve, 2_000));

    run = await getWorkflowRun({data: {runId: run.runId}});
}
```

A server-side wait belongs in your own server function, where you can bound it with a signal:
`context.bytechef.workflows.execute(key, input, {signal, wait: true})`.

Things to know about values that cross a server function:

- Results are JSON values. An action or tool that returns nothing resolves to `undefined`.
- `proxy` returns the wire form `{body, bodyEncoding, headers, status}` - a plain object, not a `ProxyResult`. A binary
  body arrives as base64 with `bodyEncoding: 'BASE64'`.
- Inputs must be plain objects, arrays, strings, numbers and booleans - no `Map`, `Date` or typed arrays. A proxy
  request body through a server function is a string, a plain object or an array. To send bytes, use the core client on
  the server.
- When a call fails, the error is rethrown to the browser by TanStack Start and may arrive with its message only: do not
  depend on `error.code` in the browser. Handle codes inside your own server functions.

The `*Handler` functions, the `*Input` validators and their types (`ExecuteActionInput`, ...) are exported from
`@bytechef/app/tanstack-start` if you want to assemble your own server functions from the same parts.

### Trade-off to be aware of

A server function is a public HTTP endpoint of your app. **Anyone who can open the deployed app can call the ready-made
server functions, with any input the app's allow-list permits.** The key still never leaves the server, and ByteChef
refuses anything the allow-list does not cover, but whatever it covers is open to every visitor. Sign-in (below)
protects pages and your own server functions that use `bytechefAuthMiddleware()`; the ready-made server functions do
not require it, though they carry the signed-in user's token when it ran. Prefer server functions of your own that validate and narrow what they accept.

TanStack Start registers every server function declared in a module the app imports, not only the ones it uses.
Importing any one ready-made function from `@bytechef/app/tanstack-start/server-fns` therefore registers all eleven,
`proxy` included. Importing only `@bytechef/app/tanstack-start` - the middleware, handlers and validators - registers
none.

### Sign-in

When the app instance signs its users in (`userAuthMode` `REQUIRED` or `OPTIONAL` in ByteChef), the app's server runs
the OAuth2 flow and keeps the tokens in a sealed, HttpOnly cookie; the browser never holds a token or the key. Set
`BYTECHEF_SESSION_SECRET` and add the three routes and the middleware:

```ts
// src/routes/auth/login.ts (likewise callback.ts with GET: callbackHandler() and logout.ts with POST: logoutHandler())
import {loginHandler} from '@bytechef/app/tanstack-start';
import {createFileRoute} from '@tanstack/react-router';

export const Route = createFileRoute('/auth/login')({server: {handlers: {GET: loginHandler()}}});
```

```ts
// src/start.ts
import {bytechefRequestMiddleware} from '@bytechef/app/tanstack-start';
import {createStart} from '@tanstack/react-start';

export const startInstance = createStart(() => ({
    requestMiddleware: bytechefRequestMiddleware(),
}));
```

`bytechefRequestMiddleware(options)` returns the two request middleware to register: Start's CSRF check for server
function calls, then `bytechefAuthMiddleware(options)`. Register it this way. Start applies its default CSRF check
only while no `requestMiddleware` is set, so registering the auth middleware alone would leave server functions open
to cross-site calls. The CSRF check accepts a server function call only when `Sec-Fetch-Site` is `same-origin`, or,
without it, when `Origin` (then `Referer`) is the app's own (`appUrl`'s when set); page requests are not checked.

The auth middleware puts a per-request client on `context.bytechef`, carrying the signed-in user's token, and the user
(from `GET /me`) on `context.user`; with the middleware in `createStart` both are typed in every server function and
server route. With `REQUIRED` a page request without a session is redirected to `/auth/login?returnTo=<path>`;
a server function call, and any request to a route that is not a `GET` or `HEAD`, gets 401 with
`{code: 'APP_USER_REQUIRED'}` as JSON; with `OPTIONAL` it goes on with `context.user` undefined; with `NONE` the cookie is
never read. An access token close to expiry is refreshed once per request, and earlier (180 seconds before) by a
`GET` of the app itself with the header `X-ByteChef-File-Upload: 1`, which belongs right before an upload. `bytechefAuthMiddleware()` is exported on
its own for an app that composes its own chain; it must then run as request middleware (in `createStart` or a route's
`server.middleware`), and that app keeps its own CSRF check.

`returnTo` only accepts a path on the app's origin. Without `appUrl`, the redirect URI is
`<request origin>/auth/callback` and the cookies are `Secure` unless the request's host is localhost. Behind a reverse
proxy, set `appUrl` to the public URL (for example `https://crm.example.com`): a proxy that forwards
`Host: 127.0.0.1:3000` would otherwise give a wrong redirect URI and cookies without `Secure`. With `appUrl` set, both
come from it. `logoutHandler` only clears the cookie: the tokens stay valid until they
expire, since ByteChef offers apps no revocation endpoint. An answer of the same process that was still on its way does
not bring the session back, but one of another process that renewed the token at that moment can.

#### Session cookies and options

Two sealed cookies, both `HttpOnly; SameSite=Lax`, and `Secure` unless the app URL's host (the request's when `appUrl`
is not set) is localhost, `*.localhost`, `127.0.0.1` or `[::1]`:

| Cookie             | Holds                                                           | Path                 | Lifetime                              |
| ------------------ | --------------------------------------------------------------- | -------------------- | ------------------------------------- |
| `bytechef_session` | The access token and its expiry, the refresh token, the session | `/`                  | `sessionMaxAgeSeconds` (default 3600) |
| `bytechef_login`   | The PKCE verifier, `state`, redirect URI and return path        | `basePath` (`/auth`) | 10 minutes, cleared on every callback |

They are sealed with AES-256-GCM under a key derived from `BYTECHEF_SESSION_SECRET` (at least 32 characters; there is
no fallback, and a missing or short secret throws, only when the instance's mode is not `NONE`). A cookie that cannot be
read counts as no session and is cleared. Options, shared by `bytechefRequestMiddleware`, `bytechefAuthMiddleware` and
the three handlers: `appUrl`, `basePath` (default `/auth`, `DEFAULT_AUTH_BASE_PATH`; keep it, since ByteChef registers
only `<instance url>/auth/callback` as the redirect URI), `sessionMaxAgeSeconds` (keep it no
longer than the refresh token's 60 minutes), `sessionSecret`, and every `createBytechefClient` option; the middleware
also takes `refreshMarginMs` (default 30 000, `DEFAULT_REFRESH_MARGIN_MS`). Concurrent requests in one process share
one refresh. Across processes (serverless functions, replicas), ByteChef answers a refresh token presented again
within 10 seconds of its rotation with the same new tokens, so parallel requests of one session near the access
token's 5-minute expiry keep the session. That is also why the middleware refreshes once when ByteChef refuses an access
token: another process may have renewed it a moment before. A spent refresh token presented later than that is refused
(`invalid_grant`, `SESSION_ENDED`) and that request's session is cleared.

### File routes

The browser never holds the app key, so files of a data table go through two routes of your app. Three handlers do the
work:

| Route                                  | Handler             | Answer                                               |
| -------------------------------------- | ------------------- | ---------------------------------------------------- |
| `GET /api/files/uploads`               | `fileLimitHandler`  | `{maxFileSizeBytes, uploadStatus}`                   |
| `POST /api/files/uploads?key=&column=` | `uploadFileHandler` | 201 and `{uploadId, name, size, type, isPicture}`    |
| `POST /api/files/content`              | `readFileHandler`   | the file of `{key, rowId, column, purpose}` in a row |

```ts
// src/server/files.ts
import type {FileRouteOptionsI} from '@bytechef/app/tanstack-start';

export const fileOptions: FileRouteOptionsI = {
    appUrl: process.env.APP_URL || undefined,
    columns: [
        {column: 'photo', rows: 'own', tableKey: 'requests', upload: true},
        {
            column: 'manual',
            mayRead: ({context, rowId}) => isPublished(context.bytechef, rowId), // your own check
            rows: 'all',
            tableKey: 'products',
            visitors: true,
        },
    ],
};
```

```ts
// src/routes/api/files/uploads.ts (likewise content.ts with POST: readFileHandler(fileOptions))
import {fileLimitHandler, uploadFileHandler} from '@bytechef/app/tanstack-start';
import {createFileRoute} from '@tanstack/react-router';

import {withUser} from '../../../server/bytechef';
import {fileOptions} from '../../../server/files';

export const Route = createFileRoute('/api/files/uploads')({
    server: {
        handlers: {GET: fileLimitHandler(fileOptions), POST: uploadFileHandler(fileOptions)},
        middleware: [withUser],
    },
});
```

They need `bytechefRequestMiddleware()` in `src/start.ts`. `withUser` is the second of the two middleware it returns, the
same object that `src/start.ts` registers: `export const [, withUser] = requestMiddleware`. Start runs it once per request.
List it in the route, because the handlers need the types of its `context`: the command `tsr generate` writes a route tree
without the types of `src/start.ts`, and the route then does not compile without it.

- **`columns` opens the routes.** Everything that is not in the list answers 404, and so does everything while the list is
  empty. Outside of production the log of the app says once which column took no upload, and which one was read without
  being in the list. `rows` is `own` or `all`, as in `tables.own` and `tables.all`. `upload: true` lets signed-in people add
  a file.
- **With `rows: 'all'` you say who may read the file of a row.** ByteChef opens every row the app may read, and row ids
  are easy to guess. So `mayRead({context, rowId})` must return `true` only for a row that this person sees in the app;
  otherwise the answer is the 404 of a missing file. `everyRow` as `mayRead` opens the files of all rows. With
  `rows: 'own'` ByteChef checks the person, and `mayRead` is optional. When `mayRead` throws, no file is given out, and
  outside of production the log of the app shows the error.
  Let errors of ByteChef through: "too many calls" and "sign in again" reach the browser as 429 and 401.
- **`rowId` is always text,** so compare it with `String(row.id)`. `mayRead` runs for every file, so for each picture of a
  list: keep it quick.
- **`visitors: true` lets people read who are not signed in,** in an app with the sign-in `OPTIONAL` or `NONE`. Nobody can
  upload without a sign-in; `uploadStatus` in the answer of the limit says `ALLOWED`, `SIGN_IN_NEEDED` or `NO_SIGN_IN`.
- A list with a mistake (`rows: 'all'` without `mayRead`, `visitors` with `own`, a column listed twice) throws when the
  handler is made.
- **An upload** is the file itself as `application/octet-stream`, with its name percent-encoded in
  `X-ByteChef-File-Name`. The bytes are passed on as they are, so a photo keeps the place where it was taken unless the
  browser removes it before, as [`@bytechef/app/files`](#files-in-the-browser) does.
- **Renew the sign-in right before each upload** when you don't use `@bytechef/app/files`, which does it: call
  `GET /api/files/uploads` with the header `X-ByteChef-File-Upload: 1`, and let it finish. A token that ended during a long
  upload would sign the person out.
- **A file always comes as an attachment of the type `application/octet-stream`,** so an uploaded web page never runs as a
  page of your app. With the purpose `SHOW` only JPEG, PNG and WebP pictures are given out, because ByteChef does not list
  these reads in the activity of the app.
- **Behind a proxy that changes the host, set `appUrl`** (`APP_URL` in the example) to the public URL, here and in
  `bytechefRequestMiddleware({appUrl})`, with the same value. The handlers accept a `POST` only from the app's own origin,
  so every file call is 403 without it, and the log of the app says so once, also when `appUrl` is not the address people
  use. With `appUrl` set, a preview deployment under another address refuses file calls.
- **The largest file** is ByteChef's limit, and 4 MB when the variable `VERCEL` is set, since a Vercel function takes
  4.5 MB. `maxFileSizeBytes` in the options replaces the 4 MB, but never goes above ByteChef's limit. If your Vercel
  project hides its system variables, set it yourself.
- **Each file is in the memory of your server while it passes,** for a moment twice. One process takes 10 uploads at once
  (2 per person) and 20 reads (4 per person, and 12 for all visitors together): up to about 600 MB with files of 10 MB. That
  grows with the limit of your ByteChef, and `maxFileSizeBytes` in the options lowers it for uploads only: a file that is
  already in a row is read whole, whatever its size. More files answer 429 with `Retry-After`.
- Errors are `{code, message}`. Those a person can act on keep ByteChef's code, which begins with `APP_`, and its text.
  The handlers add these of their own:

| Code                     | Status | Meaning                                                                                                    |
| ------------------------ | ------ | ---------------------------------------------------------------------------------------------------------- |
| `NO_SIGN_IN`             | 401    | The app has no sign-in, and this needs one                                                                 |
| `ORIGIN_NOT_ALLOWED`     | 403    | The request does not come from the app itself                                                              |
| `REQUEST_INVALID`        | 400    | The JSON of a read is not valid                                                                            |
| `REQUEST_NOT_RECEIVED`   | 408    | The JSON of a read did not arrive completely                                                               |
| `REQUEST_TOO_LARGE`      | 413    | The JSON of a read has more than 1 KB                                                                      |
| `UNSUPPORTED_MEDIA_TYPE` | 415    | The `Content-Type` is another than `application/octet-stream` or, for a read, `application/json`           |
| `FILE_SERVICE_FAILED`    | 502    | Everything else that goes wrong at ByteChef, or a `mayRead` that throws; the code is in the log of the app |

The log of the app names the table, the column and the code of a call that failed. Apart from what your own `mayRead`
throws during development, it never names the person, the row or the file.

An upload that did not arrive completely within two minutes answers 408 `APP_FILE_NOT_RECEIVED`, and one that the server of
your host stops with its own 413 answers 413 with a `message` but no `code`, so that the browser part can tell it from the
limit of the app. When a browser goes away during a call, TanStack Start writes `Error: aborted` to the log of the app;
nothing is wrong then.

### Files in the browser

`@bytechef/app/files` holds the browser's part of the file routes. It has no React and no secrets, and importing it on the
server does no harm. An app made with `create-bytechef-app` has a field, a picture and a download button built on it, so use
those there.

| Function                                                                | Result                                                                                    |
| ----------------------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `uploadFile({tableKey, column, file, pictures?, onProgress?, signal?})` | The upload, `{uploadId, name, size, type, isPicture}`, which an insert or an update takes |
| `loadPicture({tableKey, column, rowId, signal?})`                       | A `Blob` with a JPEG, PNG or WebP picture, for an `<img>`                                 |
| `downloadFile({tableKey, column, rowId, signal?})`                      | Nothing; the browser downloads the file under its cleaned name                            |
| `formatFileSize(bytes)`                                                 | A text such as `79 KB`                                                                    |
| `getBusyFileMessage(label)`, `getFailedFileMessage(label, canRetry)`    | Texts for a form that waits for its file                                                  |

```ts
import {FileError, uploadFile} from '@bytechef/app/files';

export async function sendPhoto(file: File, showMessage: (message: string) => void) {
    try {
        return await uploadFile({
            column: 'photo',
            file,
            onProgress: (state, percent) =>
                showMessage(state === 'sending' ? `Uploading ${percent}%` : 'Getting ready'),
            pictures: true,
            tableKey: 'requests',
        });
    } catch (error) {
        showMessage(error instanceof FileError ? error.message : 'The file was not uploaded');

        return undefined;
    }
}
```

- **The addresses are fixed:** `/api/files/uploads` and `/api/files/content`, with the three handlers above behind them. What
  a person may add or open is decided there, never in the browser.
- **A JPEG, PNG or WebP picture is drawn again before it is sent.** It loses the place where it was taken, has at most 2,048
  pixels on the longer side, and is made smaller until it fits the limit. The original is not stored. HEIC, AVIF, GIF and
  TIFF files are refused in every field, and so are pictures of the three formats that can't be read. Every other file is
  sent as it is, so a video keeps its place. With `pictures: true` only the three formats are taken.
- **A `FileError` has a text for the person** in `message`. `canRetry` says whether the same can work again, `needsSignIn`
  that the person has to sign in first; open the sign-in in a new tab when a filled form should stay. `code` is that of the
  route, when it gave one. After you abort the `signal`, the call fails with the reason of the signal instead.
- **The calls wait for each other,** because ByteChef limits them: one upload, one download and three pictures at a time.
  After a 429 they wait and ask again by themselves.
- **Show the `Blob` of `loadPicture` only in the `src` of an `<img>`,** and release its address when the picture goes away.
  Never open a file from a `blob:` address in a tab or a frame. The type of the `Blob` comes from its bytes: a file that is no
  JPEG, PNG or WebP fails, whatever its name or type says.
- **A host that takes less than the limit you gave** answers 413 without a code. A picture above 4 MB is then made smaller
  and sent once more, and later pictures are made to fit 4 MB at once. For another file the error says that the host does
  not accept a file of this size.
- **What can sign a person out:** the sign-in is renewed during a request, and the browser gets the new session with the
  answer. When a person leaves the page, or your code ends a server function, at that moment, the answer is lost, and the
  old session can end. The functions here avoid it: they let a request that is still waiting for its answer finish, for up
  to 30 seconds, while the page is open.

### Chat with an agent

A page can have a chat with an agent that was confirmed for the app. One route of your app passes the calls on, so the key and
the token of the person stay on your server, and a hook holds the state of the chat. You draw the chat.

```ts
// src/routes/api/chat/$.ts
import {chatHandler} from '@bytechef/app/tanstack-start';
import {createFileRoute} from '@tanstack/react-router';

import {withUser} from '../../../server/bytechef';

const handleChat = chatHandler({agents: ['support'], appUrl: process.env.APP_URL || undefined});

export const Route = createFileRoute('/api/chat/$')({
    server: {
        handlers: {DELETE: handleChat, GET: handleChat, POST: handleChat},
        middleware: [withUser],
    },
});
```

```tsx
import {getEndText, useAgentChat} from '@bytechef/app/chat';
import {useState} from 'react';

export function SupportChat() {
    const {agent, error, isWorking, messages, needsSignIn, send, stop} = useAgentChat('support');
    const [text, setText] = useState('');

    return (
        <section aria-label={agent?.label ?? 'Chat'}>
            {messages.map((message) => (
                <article key={message.id}>
                    <p style={{whiteSpace: 'pre-wrap'}}>{message.text}</p>
                    <small>{getEndText(message)}</small>
                </article>
            ))}
            {error && <p role="alert">{error}</p>}
            {needsSignIn && <a href="/auth/login?returnTo=%2Fsupport">Sign in</a>}
            <form
                onSubmit={async (event) => {
                    event.preventDefault();

                    if (await send(text)) {
                        setText('');
                    }
                }}
            >
                <textarea aria-label="Message" onChange={(event) => setText(event.target.value)} value={text} />
                {isWorking ? (
                    <button onClick={stop} type="button">
                        Stop
                    </button>
                ) : (
                    <button type="submit">Send</button>
                )}
            </form>
        </section>
    );
}
```

As for the [file routes](#file-routes), the route needs `bytechefRequestMiddleware()` in `src/start.ts`, and `withUser` is the
second of the two middleware it returns.

- **`agents` opens the route.** An agent that is not in the list answers 404, and outside of production the log of the app says
  so once. Everybody who is signed in to the app can talk to every agent in the list.
- **A chat needs a signed-in person.** In an app without a sign-in the hook says so in `error`. For a visitor of an app with the
  sign-in `OPTIONAL`, and for a person whose session ended, `needsSignIn` is true.
- **The text of an answer comes from an AI model.** Show it as text, or as Markdown with a library that lets no HTML through.
  Think about links and pictures too: a picture in an answer can tell another server something about the conversation.
- **The hook** opens the last conversation of the person and goes on with an answer that still runs, also after a reload or in a
  second tab. `newChat` starts another conversation, `loadConversations` fills `conversations`, and `openConversation` and
  `deleteConversation` take an id from there. `send` resolves with `false` when the message was not sent; keep the text then.
  `getEndText(message)` says why an answer ended early.
- **After an answer** the agent may have changed data that your page shows. `useAgentChat('support', {onAnswered})` calls
  `onAnswered` when an answer ended, also when it failed or was stopped, so the page can load its data again.
- **Files** go with a message. Give `addFiles` the files of an `<input accept={ACCEPTED_FILES} multiple type="file">`: JPEG, PNG and
  WebP pictures, which are made smaller when they are too large, and `.txt`, `.md` and `.csv` files. They are sent at once, one after
  the other. `files` lists them with `percent`, an `error` of their own, and `storedFile` once they are ready; `removeFile(key)`
  takes one out, but not while the message is being sent. `send` takes the files along and does nothing while one is not ready or has an error, which `fileError` says.
  `message.files` are the files of a sent message, and `downloadFile(file)` saves one. `agent.fileLimits` has the limits.
- **A person reads only their own files,** through every agent of the app that they may use. ByteChef deletes a file that was not
  sent, and the files of a conversation with it.
- **The largest file** is ByteChef's limit, never above 10 MB, and 4 MB when the variable `VERCEL` is set. `maxFileSizeBytes` in the options of
  `chatHandler` replaces the 4 MB. The files share the memory and the places of the [file routes](#file-routes).

#### Approvals and questions

When the agent needs an approval or asks a question, the last message gets an open request and the answer waits, for days if
necessary. `isWaiting` is true then. Show the request, or the person sees a chat that never goes on:

```tsx
import {findOpenRequest, getRequestNote, getRequestTitle, useAgentChat} from '@bytechef/app/chat';

export function SupportRequest({chat}: {chat: ReturnType<typeof useAgentChat>}) {
    const request = findOpenRequest(chat.messages.at(-1));

    if (!request) {
        return null;
    }

    const canApprove = request.kind === 'APPROVAL' && request.decider === 'PERSON' && !request.needsForm;

    return (
        <section aria-label="The agent needs you">
            <p>{getRequestTitle(request)}</p>
            <p style={{whiteSpace: 'pre-wrap'}}>{request.description}</p>
            <p>{getRequestNote(request)}</p>
            {request.formUrl && (
                <a href={request.formUrl} rel="noreferrer" target="_blank">
                    Open the form
                </a>
            )}
            {canApprove && (
                <>
                    <button
                        disabled={chat.isAnswering}
                        onClick={() => chat.answerRequest(request.id, {approved: true})}
                        type="button"
                    >
                        Approve
                    </button>
                    <button
                        disabled={chat.isAnswering}
                        onClick={() => chat.answerRequest(request.id, {approved: false})}
                        type="button"
                    >
                        Reject
                    </button>
                </>
            )}
        </section>
    );
}
```

- **Questions** are in `request.questions`, each with `text`, `options` and `multiple`. Send `{answers}` with one
  `{optionIndexes, other}` for each question. `createEmptyAnswers`, `chooseOption`, `typeOther` and `hasAnswer` keep these answers
  for a form.
- **`decider`** says who can decide. Only `PERSON` can do it in this chat. ByteChef checks that again when the answer arrives.
- **`formUrl`** is there when the request needs a form, or when somebody else has to decide and was not asked yet. Whoever has
  the link can open the form, so show it only to the person.
- **Somebody can decide in another place.** The request closes then, and `getClosedRequestText` gives a line for it.
- **Title, description and options** can come from an AI model. Show them as plain text.

The chat of an app made with `create-bytechef-app` has all of this in `src/components/chat/chat-request.tsx`.
- **A host that ends long requests** does no harm: the hook connects again and shows the text so far. If the host holds the
  answer back until its end, the hook reads the conversation every five seconds instead.
- **Each running answer keeps one request open** for every tab that shows it. One process of your app takes 200 of them, and 5
  for one person; more answer 429, and the hook tries again.
- **Another path** than `/api/chat` goes into `basePath` of both: `chatHandler({agents, basePath: '/api/help'})` and
  `useAgentChat('support', {basePath: '/api/help'})`.
- **Behind a proxy that changes the host, set `appUrl`,** as for the file routes. Without it every message is 403.
- Errors are `{code, message}`. Those a person can act on keep ByteChef's code, which begins with `APP_`. The handler adds these
  of its own:

| Code                           | Status | Meaning                                                                                                                       |
| ------------------------------ | ------ | ----------------------------------------------------------------------------------------------------------------------------- |
| `NO_SIGN_IN`                   | 401    | The app has no sign-in, and a chat needs one                                                                                  |
| `ORIGIN_NOT_ALLOWED`           | 403    | The request does not come from the app itself                                                                                 |
| `NOT_FOUND`                    | 404    | The chat has no such address                                                                                                  |
| `METHOD_NOT_ALLOWED`           | 405    | The address takes another method, which the header `Allow` names                                                              |
| `REQUEST_INVALID`              | 400    | The JSON of a message is not valid                                                                                            |
| `REQUEST_NOT_RECEIVED`         | 408    | The JSON of a message did not arrive completely                                                                               |
| `REQUEST_TOO_LARGE`            | 413    | The JSON of a message has more than 64 KB                                                                                     |
| `UNSUPPORTED_MEDIA_TYPE`       | 415    | The `Content-Type` of a message is another than `application/json`, or that of a file another than `application/octet-stream` |
| `APP_CHAT_FILES_NOT_SUPPORTED` | 404    | This version of ByteChef takes no files from an app on its own host                                                           |
| `CHAT_SERVICE_FAILED`          | 502    | Everything else that goes wrong at ByteChef; the code is in the log of the app                                                |

The log of the app never holds a message, an answer, the name of a file or the name of a person.

## Vercel AI SDK

`@bytechef/app/ai-sdk` needs `ai` (Node 22.12 or later), which in turn needs `zod`. `toAiSdkTools` turns the app's component tools - and,
if you ask, its workflows - into tools for `generateText` and `streamText`:

```ts
import {createBytechefClient} from '@bytechef/app';
import {toAiSdkTools} from '@bytechef/app/ai-sdk';
import {anthropic} from '@ai-sdk/anthropic';
import {generateText, stepCountIs} from 'ai';

const bytechef = createBytechefClient();

export async function reply(request: Request): Promise<string> {
    const {text} = await generateText({
        abortSignal: request.signal,
        model: anthropic('claude-sonnet-5-5'),
        prompt: 'Find Ada in the CRM and start her onboarding.',
        stopWhen: stepCountIs(5),
        tools: await toAiSdkTools(bytechef, {
            include: ['crm', 'onboard-customer'],
            waitForWorkflows: true,
            workflows: true,
        }),
    });

    return text;
}
```

| Option             | Meaning                                                                                                                                                                                                                             |
| ------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `include`          | Restrict the tools. Entries match flat tool names (`CRM__SEARCH_CONTACTS`), binding keys (`crm`) and workflow keys (`onboard-customer`) or their flat names (`ONBOARD_CUSTOMER`); unmatched entries are ignored. Omitted means all. |
| `workflows`        | Also add one tool per available workflow, named by the workflow key in upper case with every run of non-alphanumeric characters replaced by `_`. Default `false`.                                                                   |
| `waitForWorkflows` | How a workflow tool waits for its run: `true` (default) until it finishes or needs approval, `'approval'` through approvals, `false` returns at once.                                                                               |

Each tool's input schema is the tool's own JSON Schema; one that does not describe an object at its root is replaced by
an open object.

A workflow tool waits for its run without a time limit unless the generation passes an `abortSignal` (as in the example
above), or use `waitForWorkflows: false`.

How outcomes reach the model:

- A completed workflow returns its result. A workflow that needs approval returns a text saying a person must decide
  (with the approval form URL when there is one), a failed or cancelled one returns a text saying so, and a run still
  going (`waitForWorkflows: false`) returns a text with its run id. None of these throws.
- A refusal from ByteChef returns `Error <CODE>: <message>` as the tool result, so the model can explain or adapt, for
  example `Error APP_WORKFLOW_INPUT_INVALID: ...`.
- An HTTP 401 (a rotated or disabled app key) and a 403 `APP_DISABLED` or 403 without a code are rethrown, so they
  reach you instead of the model. A 403 `APP_OPERATION_NOT_ALLOWED` reaches the model, since its message lists the
  allowed operations.
- When ByteChef cannot be reached (`NETWORK_ERROR`, `TIMEOUT`, `HTTP_ERROR`, `INVALID_RESPONSE`, `REDIRECTED`), the original error is
  logged with `console.error` and the model sees only `Error <CODE>: ByteChef is unavailable`, with no host details. A
  workflow tool's `TIMEOUT` instead tells the model the run may already have started (with its run id when known) and
  must not be retried blindly.
- Aborting the generation aborts the tool call: `ABORTED` is rethrown, so a cancelled generation stops instead of
  continuing with an error text. Other unexpected errors are thrown too.

The model call itself is not governed by ByteChef. The model provider, the model you choose and what you send to it are
your app's decisions; ByteChef governs only what the tools can do.

## Runtimes

The core needs Node 20.19 or later. TanStack Start and the AI SDK need Node 22.12 or later, which is what their own packages
require. `@bytechef/app/files` and `@bytechef/app/chat` run in browsers. The core uses only `fetch`, `AbortController`, `TextEncoder`/`TextDecoder`
and `atob`/`btoa`, so it should run on any runtime that provides them; CI runs it on Node 22.

## License

MIT
