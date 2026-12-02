# Working in this ByteChef app

This app calls external systems only through ByteChef, using the app key in `BYTECHEF_APP_KEY`. An admin decides in
ByteChef which API collections, connections, actions, tools, proxy methods and workflows this app may use.

## Rules

1. **Pick the first option that fits, and say why when you go past the first.**
   1. **API Platform endpoint** — the default, for logic that answers within a request (`api.call`).
   2. **Call-workflow binding** — for long-running runs, approval-waiting runs, and background one-off runs the app
      starts and does not wait for (`workflows.execute` with `waitSeconds: 0`, then poll `getRun`).
   3. **Direct action or tool** — a single operation where a workflow would be overkill, or tools for an app that
      runs its own LLM.
   4. **Proxy** — last resort, for a raw API call no action covers.

   Periodic work is a scheduled ByteChef workflow writing to a data table; the app reads the results through an API
   endpoint. Business logic in a ByteChef workflow can be changed, disabled and reused without redeploying the app;
   the same logic as a chain of actions in this app's code cannot. You write every workflow yourself, as a file in
   this repository: a visual workflow (see "Visual workflow files"), or a code workflow when the logic needs code or
   the human asks for it (step 6 of "Setting up the app with ByteChef"). When a workflow needs an API no ByteChef
   component covers, always ask the human, even if they said
   earlier to just proceed: the HTTP Client component keeps the call inside that one workflow, while a custom component
   is visible to and reusable by every workflow on the instance and needs an admin API key to publish, which this
   app's automation profile does not hold.
2. **Every third-party system goes through `@bytechef/app`.** Never add an API key, OAuth client or vendor SDK for a
   system this app reaches through a ByteChef binding, and never call such a system's API directly.
3. **Discover before building.** Run `npm run -s bytechef:status` and use only the operations it lists. Its
   `apiCollections` give each bound collection's `v{n}/{contextPath}` path, `available` and endpoints (`METHOD path`);
   `api.list()` adds each endpoint's request and response schemas. Action input schemas come from the component's full
   property definition; a field shown as an open object depends on the connection — ask the human what to send.
   `"inputSchema": null` means the schema is unavailable, not that the operation is forbidden.
4. **Only `src/server/` imports the ByteChef client** (`createBytechefClient`, `bytechefRequestMiddleware`), apart
   from `src/start.ts` and the sign-in routes in `src/routes/auth/`; types and pure helpers such as `isFinished` may be
   imported anywhere. Components call the server functions declared in `src/server/`, never the client. Nothing from
   ByteChef goes under a `VITE_` variable.
5. **Write purpose-built server functions** on `bytechef` from `src/server/bytechef.ts`, with `.validator(...)` and a
   concrete return type, exposing exactly what the page needs. The overview and "Try it" in `src/server/dev.ts` exist
   only in development builds; replace the placeholder page with real features, but keep `src/server/dev.ts`:
   `npm run check` reads it to find the development-only server functions. Do not use the ready-made server
   functions from `@bytechef/app/tanstack-start/server-fns` unless the human asks — each one is a public endpoint.
   `npm run check` fails when they are in the build; if the human asked for them, set
   `"bytechef": {"allowReadyMadeServerFns": true}` in `package.json` and the check only warns.
6. **When something is not allowed, ask; do not work around it.** If an endpoint, operation or binding is missing
   from what the app may call, or a call fails with `APP_OPERATION_NOT_ALLOWED` or `APP_API_ENDPOINT_NOT_FOUND`, stop
   and tell the human what to ask a ByteChef admin for: the API collection, or the binding key, the component, and the
   action or tool names. Never fall back to the proxy, a direct API call or a new credential. Use the proxy only where
   the status output shows it enabled, with the listed methods.
7. **Do not retry actions, endpoint calls or workflow starts automatically;** they can have side effects. Show
   `BytechefAppError` codes meaningfully.
8. **Who sees a page is decided by the app instance's sign-in mode in ByteChef** (`userAuthMode` in
   `npm run -s bytechef:status`). With `REQUIRED`, pages and server functions are visible only to signed-in users the
   instance allows; a visitor is sent to sign in. With `OPTIONAL`, they render with or without a user. With `NONE`,
   anyone who can open the app sees them. `context.user` in a server function is who is signed in (undefined when no
   one is), so write every page for the case of no user unless the mode is `REQUIRED`. Read the user only on the
   server, from `context.user`, and send the browser only what the page displays, such as a display name. Never send
   a token, the `x-bytechef-user-token` header, the session cookie's value, `BYTECHEF_SESSION_SECRET` or the whole
   `context.user` to the browser, never put them in loader data, and never log them. Show a workflow's approval link
   only to its intended approver; ask the human before putting it on a page. Never expose `npm run dev` beyond
   localhost (no `--host` with public port forwarding): "Try it" executes any allowed action with the real key.
9. **Keep `src/start.ts` as it is.** It registers `requestMiddleware` from `src/server/bytechef.ts`: the CSRF check
   for server functions followed by the sign-in middleware. Do not replace or remove that registration, and do not
   register the sign-in middleware alone: TanStack Start drops its default CSRF protection for server functions as
   soon as any request middleware is registered, and the composed one puts it back. Add your own request middleware
   after it in the same list. Keep `@tanstack/react-start` at 1.168.10 or later: older versions have no
   `createCsrfMiddleware`, and the composed middleware refuses to start without it. Sign-in itself needs no code of yours:
   - The routes `src/routes/auth/login.tsx`, `callback.tsx` and `logout.tsx` do it. Routes under `/auth` run without
     a user, so put no page there.
   - Sign-out is a POST (`<form action="/auth/logout" method="post">`), never a link. It clears this app's session
     only: it does not revoke the user's tokens in ByteChef, which stay valid until they expire.
   - `BYTECHEF_SESSION_SECRET` seals the session cookie. The scaffolder writes it to `.env.local`; set it in every
     deployment (a random value of at least 32 characters, for example `openssl rand -base64 48`), only on the
     server, never under a `VITE_` prefix, and never commit or print it.
   - Behind a reverse proxy or a host that rewrites the address, set `APP_URL` to the app's public URL (it becomes
     the SDK's `appUrl` option in `src/server/bytechef.ts`), or the sign-in callback address and the cookie's `Secure`
     flag come out wrong. It must be an absolute URL with its scheme, for example `https://crm.example.com`; an
     invalid value makes every request fail. Reach the app only through the same origin as `APP_URL`: the sign-in
     callback is registered for one address.
   - The app needs ByteChef reachable to serve pages. The SDK reads the app's settings (`GET /context`) on every
     request, cached for about 60 seconds, and when ByteChef is unreachable and the cache is cold, pages answer 500,
     in every sign-in mode including `NONE`.
   - On a local ByteChef server, sign-in redirects to the Studio client dev server, which must be running (step 2
     of "Setting up the app with ByteChef").
10. **Switch at once, and show a spinner in place of the data that is loading.** A click shows its result straight
    away: the clicked item turns selected, and every card whose data it reloads shows `<Spinner />` from
    `src/components/ui/spinner.tsx` instead of its old content until the new data arrives. Never keep stale data on
    screen with a spinner over it, never put a spinner in a button, and never cover the whole page; cards the click
    does not reload keep what they show. For a call a component makes itself (a button, a form, polling a run), keep
    a pending state, disable the control and render the spinner where the result will appear, as the "Run" button in
    `src/components/overview.tsx` does. For a link that reloads a route's loader, read where the router is going and
    render the page from that search while it loads:

    ```tsx
    import {useRouterState} from '@tanstack/react-router';

    export function usePendingSearch() {
        return useRouterState({select: (state) => (state.isLoading ? state.location.search : null)});
    }
    ```

11. **Finish with `npm run check`.** Typecheck, build and the leak check must pass. Vercel deploys run it as their
    build command (`vercel.json`) and the Docker build runs the leak check, but run it locally before you hand work
    back.

## Setting up the app with ByteChef

Everything here runs in ByteChef's DEVELOPMENT environment; staging and production stay a person's decision. This
repository is the source of truth for the app's workflows: you change a file, then apply it. The `bytechef` CLI does
what touches this repository or a secret: the app and instance keys, the code workflow bundle, and applying,
exporting and publishing the visual workflow files. Everything else goes through the ByteChef management MCP server:
looking up components, deploying, test connections, and API collections and endpoints.

1. **One-time setup, by a person.** Connect the management MCP server (`https://<host>/api/management/mcp`) with
   OAuth2 sign-in, so its calls run as that person, and the header `X-ENVIRONMENT: DEVELOPMENT`; an admin API key is
   only for admins. Create an automation API key in DEVELOPMENT and store it in a CLI profile with
   `bytechef configure --host https://bytechef.example.com --token <key> --environment DEVELOPMENT --workspace-id <id>`;
   the commands then read the key from the profile, so never pass `--token` on a command line yourself.
   Create sign-in (OAuth) connections in the ByteChef UI; an agent cannot create them.
2. **The app first.** `bytechef automation app create --name my-app`, run once in this directory, creates the app,
   writes `BYTECHEF_URL` and `BYTECHEF_APP_KEY` into `.env.local` and the app's id into `.bytechef/app.json` (commit
   that file, never `.env.local`). The same file also holds the `instanceId`. The app's first instance requires
   sign-in unless you pass `--user-auth-mode NONE`; with the OAuth2 authorization server off it gets `NONE`, and an
   explicit `OPTIONAL` or `REQUIRED` is refused with a hint to pass `--user-auth-mode NONE`. For an app that already
   exists:
   `bytechef automation app link --app-id <id>`.
   Then set where the app runs, before the first sign-in:
   `bytechef automation app instance update --url http://localhost:3000` (the address of `npm run dev`). An instance
   that requires sign-in gets its sign-in client only once its URL is set; until then `/auth/login` answers 503 saying
   so.
   On a local ByteChef server, sign-in redirects to the dev `public-url` (`http://127.0.0.1:5173`, the Studio client dev
   server), so that client dev server must be running.
3. **API endpoints, the default.** Write each endpoint workflow as `bytechef/workflows/<project>/<workflow>.json` with
   `"kind": "API_ENDPOINT"` in `project.json` (an `apiPlatform/v1/newApiRequest` trigger, ending in
   `apiPlatform/v1/responseToAPIRequest`) → `bytechef automation workflow apply bytechef/workflows/<project>` →
   `bytechef automation project publish bytechef/workflows/<project>`, which prints the published project version →
   then through the MCP server: `createAppApiCollection` (once per app area, with that `projectVersion` and a
   `contextPath`) → `createAppApiEndpoint` per endpoint (method, path, the workflow's `workflowUuid` from
   `project.json`). An `unresolved` result created nothing: call again with `connections` picked from the listed
   candidates. An `arming failed` result (from either tool) saved the collection or endpoint disabled: do not create
   it again; tell the human a person must enable it (`DEPLOYMENT_EDIT` for a collection; `API_PLATFORM_EDIT` on the
   endpoint and `DEPLOYMENT_EDIT` on the collection's deployment for an endpoint). A collection that failed this way
   still gets its endpoints and its `bindCommand`; its calls answer 409 until it is enabled. Run the `bindCommand`
   `createAppApiCollection` returned: `bytechef automation app bind api-collection --api-collection-id <id>`. The app may then call every endpoint of
   the collection at `v{collectionVersion}/{contextPath}/{path}`. To change endpoint logic: edit the file →
   `workflow apply` → `project publish` → `updateAppApiCollectionVersion` with the new `projectVersion`; the binding
   stays valid. `listAppApiCollections` (or `bytechef automation api-collection endpoint list --collection-id <id>`)
   lists the endpoints.
4. **Scheduled work** (the app shows results of periodic work): `createAppDataTable` (on a re-run it refuses an
   existing `baseName`; reuse that table) → a workflow file with `"kind": "SCHEDULED"` (a schedule trigger writing
   with `dataTable/v1/createRecords` or `dataTable/v1/updateRecord`, `table` = the table's `baseName`) and one with
   `"kind": "API_ENDPOINT"` for the endpoint that reads it with `dataTable/v1/findRecords` → `workflow apply` →
   `project publish` → `deployProject` with the scheduled workflow's `workflowUuid` in `enabledWorkflows` →
   collection, endpoint and bind as in step 3. The app never starts a scheduled workflow.
5. **Workflows, only for long-running, approval or background runs.** A workflow file with `"kind": "APP_CALLABLE"`
   (the `workflow/v1/newWorkflowCall` trigger with an `inputSchema`) → `workflow apply` → `project publish` →
   `deployProject`. Then run the
   `bytechef automation app bind workflow --workflow-key … --deployment-id … --workflow-uuid …` command that
   `deployProject` prints; the workflow key is the key your code passes to `workflows.execute`. To change a workflow:
   edit the file → `workflow apply` → `project publish` → `deployProject`; the binding stays valid.
6. **Code workflows, when the logic needs code or the human asks for code.** Write the project in
   `bytechef/workflows/<project>.ts` (TypeScript, or `.py` when the human asks), commit it with the app, and give it a
   project `name` that `listProjects` shows no other project using. Deploy matches that name case-insensitively and
   refuses a visual project, one not deployed from a file, with a name clash that writes nothing (pick another name); on
   a later deploy of the same file the match is this file's own project, so keep the name. Keep that name and every
   workflow's `name` fixed afterwards, because a renamed workflow gets a new uuid. The file is a bare `({ ... })`
   expression (never `export` it: deploy answers HTTP 400 with a `SyntaxError`); every workflow has a unique `label`; a
   task is a `perform(input, context)` function or a component task (`type: "<component>/v<version>/<action>"` with
   `parameters`, where `${task}` reads an earlier task's output); a trigger's output is `input.<triggerName>`; an
   endpoint workflow ends in an `apiPlatform/v1/responseToAPIRequest` component task, which nothing checks for; a
   Call-workflow workflow has the `workflow/v1/newWorkflowCall` trigger with `inputSchema` as a JSON-Schema string, and
   returns only its `outputs` (`[{name, value: "${task}"}]`), else `{}`; `dataTable/v1/createRecords` takes
   `records: {values: [...]}`. Read trigger and action parameters with `getTriggerDefinition` and `getActionDefinition`,
   since deploy does not check them. Deploy with
   `bytechef automation project deploy --project-file bytechef/workflows/dist/orders.js --workspace-id <id>` after
   `npm run build:workflows` compiles the `.ts` to `bytechef/workflows/dist/`; deploy the compiled `.js`, never the
   `.ts`, and never `import` or `export` in the `.ts`. The deploy publishes a new version; a `401` or `403` means the
   profile's key cannot deploy, so stop and ask a person. Find the ids with `listProjects` (the project `id`),
   `getProject` (the highest `PUBLISHED` entry of `versions`) and `listWorkflows` (each `workflow_uuid`, by label; its
   `version` is not the project version). Then bind as in steps 3 to 5, with these ids in place of `workflow apply`
   and `project publish`: an endpoint gets a collection of its own for this project (`createAppApiCollection` with its own
   `contextPath`), a schedule goes into `deployProject`'s `enabledWorkflows`, and a Call-workflow run is bound with the
   command `deployProject` prints. To change it, edit the `.ts`, compile and deploy again, and run
   `updateAppApiCollectionVersion` or `deployProject` with the new version. If `updateAppApiCollectionVersion` refuses
   because a workflow is missing, a workflow `name` changed: restore it and deploy again, and never pass
   `removeMissingEndpoints`, which deletes the endpoint. Never change a code project with a workflow tool
   (`updateWorkflow`, `createProjectWorkflow`, `deleteWorkflow`, `updateScriptComponentCode` or `publishProject`) or
   with `workflow apply` and `project publish`, even when a `deployProject` result suggests `draftWorkflowId`; the
   next deploy overwrites or publishes that edit.

   ```typescript
   // bytechef/workflows/orders.ts
   ({
       name: "Orders API",
       version: "1",
       workflows: [
           {
               name: "listOrders",
               label: "List Orders",
               triggers: [{name: "request", type: "apiPlatform/v1/newApiRequest", parameters: {request: {}}}],
               tasks: [
                   {
                       name: "fetchOrders",
                       perform: function (input, context) {
                           const orders: Array<{id: number; total: number}> = [
                               {id: 1, total: 42},
                               {id: 2, total: 17},
                           ];

                           return {orders: orders, count: orders.length};
                       }
                   },
                   {
                       name: "respond",
                       type: "apiPlatform/v1/responseToAPIRequest",
                       parameters: {responseType: "SUCCESS", response: {success: "${fetchOrders}"}}
                   }
               ]
           }
       ]
   })
   ```
7. **Direct actions, tools and the proxy, only when needed** (say why).
   `bytechef automation connection list --component-name hubspot` lists the connections; those with
   `"usable": true` can be bound.
   `bytechef automation app bind connection --binding-key crm --component-name hubspot --actions createContact --tools searchContacts`
   binds one: actions for this app's code, tools for this app's own AI. The binding becomes exactly what the command
   names, so repeat every action and tool you still want when you change it. With several usable connections, pass
   `--connection-id`.
8. **Check.** `npm run -s bytechef:status` shows what the app may now call; `bytechef automation app status` shows the
   bindings as ByteChef sees them, API collections included.
9. **Use it from the app** with the recipes below: API endpoints and workflows from server functions; actions only
   for a single operation; tools, and optionally workflows, for an in-app agent through `toAiSdkTools`.
10. **Loop rules.** Never print or echo `BYTECHEF_APP_KEY`: the CLI writes it to `.env.local` and never prints it, and
    `bytechef automation app key rotate` replaces it the same way. Stay in DEVELOPMENT: writes (create, link, key
    rotate, bind, unbind, instance create, instance update, `instance deployment-settings set|clear`) work only there,
    while reads (`app list`, `app status`, `app instance list`, `instance deployment-settings get`) and the version and
    deployment commands (`version create|list`, `deployment deploy|rollback|cancel|record|list`) work in every
    environment; deploying outside DEVELOPMENT stays a person's decision. Ask a person to create sign-in connections. Without a configured CLI, rule 6 under "Rules" applies: ask a ByteChef admin for the binding.
    `bytechef automation app unbind api-collection --api-collection-id <id>`,
    `bytechef automation app unbind connection --binding-key crm` and
    `bytechef automation app unbind workflow --workflow-key onboard-customer` remove bindings;
    `bytechef automation app list` lists the workspace's apps. Where an app has several instances,
    `bytechef automation app instance list --app-id <id>` lists them, and `--instance-id <id>` on `app status`,
    `app key rotate`, `app link` and the bind and unbind commands picks one; without it they use the instance in
    `.bytechef/app.json`.

## Visual workflow files

A visual workflow is a JSON definition in `bytechef/workflows/<project>/<workflow>.json`, one directory per project
(its name is the project's name in ByteChef), with `project.json` beside the definitions. `bytechef/workflows/README.md`
describes `project.json` and `.bytechef/applied.json`. Commit the definitions and `project.json`; `applied.json` is
this checkout's apply state and is git-ignored.

- **Writing the file.** Read the definition format with `getWorkflowBuildInstructions` and look up every component,
  action, trigger and property option over the MCP server, as the `bytechef-workflow-builder` skill describes
  (`searchComponents`, `getActionDefinition`, `searchTriggers`, `getTriggerDefinition`, `lookupPropertyOptions`).
  Never guess a name. A workflow's `label` is its name in ByteChef. Before the first apply, write each file's `kind`
  into `project.json`.
- **Applying.** `bytechef automation workflow apply bytechef/workflows/<project>` applies every workflow file of the
  directory to its DEVELOPMENT DRAFT; `--file <name>.json` applies one. The first apply of a new project creates it
  and needs `--workspace-id <id>`; it creates each workflow and writes the ids into `project.json`. ByteChef validates
  each definition in full, its kind's rules included, so there is no separate validate step. Warnings, such as a
  missing connection, are printed after a successful apply.
- **Exit codes.** `0`: done. `1` ending in `Not applied (refused, fix and apply again: <files>)`: the definition was
  refused, by the CLI (not JSON, an unknown `kind`) or by ByteChef (a 422 with the problems listed: a validation error,
  a kind problem, a component the app may not use); fix the file yourself from the printed problems and apply again.
  `2`: a human must decide, so stop and ask, quoting the printed line, which names the flag or command that continues.
  Exit 2 comes from a first apply without `--workspace-id` (ask which workspace), a leftover workflow with the same
  label that `project.json` does not list (an earlier failed attempt), a uuid ByteChef no longer has, a fresh clone
  (this checkout never applied or exported an existing workflow), a version conflict (the workflow changed in ByteChef
  since this checkout last applied it, or the project was published since), any other refusal of the save (a 409, such
  as a workflow that is not the project's DRAFT), an authentication failure, and a profile mismatch (`project.json`
  holds ids of another host or environment, or the profile is not DEVELOPMENT). The workflow and publish commands exit 2
  on a profile that is not DEVELOPMENT, while the app commands exit 1. A deleted file is not an error: the command only
  prints a notice, and you never delete the workflow in ByteChef yourself. Exit 1 after a server error (it prints
  `Request failed (HTTP <status>)`, for example a 5xx) or any other non-zero exit code (`3` is `Not found (HTTP
  404)`): stop and tell the human, and do not edit the file.
- **Flags a human's answer may call for.** `--create-new` creates the workflow anyway: beside a leftover, or again
  when ByteChef no longer has it. `--replace` overwrites the ByteChef version, discarding the edits made there to that
  workflow, a version conflict included. Both act on one file, so pass `--file` when the directory holds more than one
  workflow file; the CLI refuses otherwise. Export works the other way:
  `bytechef automation workflow export bytechef/workflows/<project> --file <name>.json` writes the ByteChef version
  into the file and records its version, and refuses (exit 2) to overwrite a file that differs from it unless you pass
  `--overwrite`. Export only on the human's word. Export is also how a workflow built in ByteChef reaches this
  repository, for example one built with `buildWorkflow`, which is for people without a coding agent.
- **Publishing.** `bytechef automation project publish bytechef/workflows/<project>` publishes the project
  (`--description <text>` describes the version), prints the new project version and each workflow's new DRAFT, and
  records their DRAFT ids and versions. It publishes nothing (exit 2) while a workflow changed in ByteChef, or the
  project was published, since this checkout applied or exported it. Then call `deployProject` or
  `updateAppApiCollectionVersion` over the MCP server with the new version, per kind (steps 3 to 5).
- **Test connections** stay MCP calls, as in the `bytechef-workflow-builder` skill: `listConnections`, then
  `saveWorkflowTestConnection` with the DRAFT's workflow id, which `listWorkflows` lists as `id` next to each
  `workflow_uuid`.
- **Two applies at once** in one repository: the last one to write `applied.json` wins. That fails safe: a later
  apply reports a version conflict instead of overwriting.

## Recipes

All server functions live in `src/server/`. `bytechef` is the sign-in middleware from `src/server/bytechef.ts`, which
`src/start.ts` runs on every request; listing it in `.middleware([...])` gives the server function its context types
and does not run it twice. It puts a client for this request on `context.bytechef`, carrying the signed-in user's
token when there is one, and the user on `context.user`.

### Who is signed in

`context.user` holds the user's `id`, `login`, `firstName`, `lastName`, `email`, `scopes` and `workspaceRole`. Check it
on the server and return only what the page shows. `src/server/user.ts` does this for the header the root route
renders (a display name and whether sign-in is on); a page of your own does the same.

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

export interface Greeting {
    firstName: string;
    signedIn: boolean;
}

export const getGreeting = createServerFn({method: 'GET'})
    .middleware([bytechef])
    .handler(({context}): Greeting => {
        if (!context.user) {
            return {firstName: 'guest', signedIn: false};
        }

        return {firstName: context.user.firstName || context.user.login, signedIn: true};
    });
```

When an endpoint or workflow must know the user, ByteChef already does: `context.bytechef` sends the user's token
with every call it makes. Pass user data in a call only when the endpoint needs it as input.

### Call a ByteChef API endpoint

The default. `path` is `v{collectionVersion}/{contextPath}/{endpointPath}`, built from what `api.list()` lists. The status,
headers and body the endpoint's workflow chose come back as data, a 4xx or 5xx included, so check `status`.
`BytechefAppError` is thrown only for errors ByteChef itself answers: `APP_API_ENDPOINT_NOT_FOUND` (no endpoint of a
bound collection matches), `APP_API_COLLECTION_UNAVAILABLE` (bound but disabled), `APP_EXECUTION_FAILED`,
`APP_EXECUTION_TIMEOUT`, a rejected key, or a transport failure.

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

interface Order {
    id: string;
    total: number;
}

export const listOrders = createServerFn({method: 'GET'})
    .middleware([bytechef])
    .validator((input: unknown) => ({customerId: String((input as {customerId?: unknown}).customerId ?? '')}))
    .handler(async ({context, data}): Promise<Order[]> => {
        const response = await context.bytechef.api.call<Order[]>({
            method: 'GET',
            path: 'v1/shop/orders',
            query: {customerId: data.customerId},
        });

        if (response.status !== 200) {
            throw new Error(`Listing orders failed with status ${response.status}`);
        }

        return response.body;
    });
```

For a `POST`, `PUT` or `PATCH`, pass the validated input as `body`.

### Show results of scheduled work

A scheduled ByteChef workflow writes its results to a data table; an endpoint whose workflow reads the table with
`dataTable/v1/findRecords` serves them. The app calls that endpoint like any other and never starts the schedule.
The data is as fresh as the last scheduled run: have the workflow write a timestamp column and show it.

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

interface DailyReport {
    day: string;
    openTickets: number;
    updatedAt: string;
}

export const getDailyReports = createServerFn({method: 'GET'})
    .middleware([bytechef])
    .handler(async ({context}): Promise<DailyReport[]> => {
        const response = await context.bytechef.api.call<DailyReport[]>({method: 'GET', path: 'v1/reports/daily'});

        if (response.status !== 200) {
            throw new Error(`Loading the reports failed with status ${response.status}`);
        }

        return response.body;
    });
```

### A workflow run

Start the run and return it; poll from the page until it is finished. A server function gets no abort signal, so do
not wait inside it. Return a purpose-built shape, never the whole `WorkflowRun`: pick the result fields the page needs
with a type guard, and leave `approvalFormUrl` out. `getOnboarding` takes any run id a visitor sends, so it refuses a
run of another workflow.

```ts
import type {WorkflowRun} from '@bytechef/app';
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

const WORKFLOW_KEY = 'onboard-customer';

export interface Onboarding {
    customerId: string | null;
    error: string | null;
    runId: string;
    status: WorkflowRun['status'];
}

function customerIdOf(result: unknown): string | null {
    if (typeof result !== 'object' || result === null) {
        return null;
    }

    const {customerId} = result as {customerId?: unknown};

    return typeof customerId === 'string' ? customerId : null;
}

function toOnboarding(run: WorkflowRun): Onboarding {
    return {
        customerId: run.status === 'COMPLETED' ? customerIdOf(run.result) : null,
        error: run.error?.message ?? null,
        runId: run.runId,
        status: run.status,
    };
}

export const startOnboarding = createServerFn({method: 'POST'})
    .middleware([bytechef])
    .validator((input: unknown) => ({email: String((input as {email?: unknown}).email ?? '')}))
    .handler(
        async ({context, data}): Promise<Onboarding> =>
            toOnboarding(await context.bytechef.workflows.execute(WORKFLOW_KEY, data, {waitSeconds: 10}))
    );

export const getOnboarding = createServerFn({method: 'GET'})
    .middleware([bytechef])
    .validator((input: unknown) => ({runId: String((input as {runId?: unknown}).runId ?? '')}))
    .handler(async ({context, data}): Promise<Onboarding> => {
        const run = await context.bytechef.workflows.getRun(data.runId);

        if (run.workflowKey !== WORKFLOW_KEY) {
            throw new Error(`Run ${data.runId} is not an onboarding run`);
        }

        return toOnboarding(run);
    });
```

Poll with a bound: pass an `AbortSignal` (aborted when the page goes away) and a maximum number of attempts. A run
in `APPROVAL_REQUIRED` waits for its approver; its approval link stays in ByteChef (rule 8).

```tsx
import {isFinished} from '@bytechef/app';

import {getOnboarding, startOnboarding, type Onboarding} from '@/server/onboarding';

function delay(milliseconds: number, signal: AbortSignal): Promise<void> {
    return new Promise((resolve, reject) => {
        const timer = setTimeout(resolve, milliseconds);

        signal.addEventListener(
            'abort',
            () => {
                clearTimeout(timer);
                reject(signal.reason);
            },
            {once: true}
        );
    });
}

export async function runOnboarding(email: string, signal: AbortSignal, maxAttempts = 100): Promise<Onboarding> {
    let onboarding = await startOnboarding({data: {email}, signal});

    for (let attempt = 0; attempt < maxAttempts && !isFinished(onboarding.status); attempt++) {
        await delay(3000, signal);

        onboarding = await getOnboarding({data: {runId: onboarding.runId}, signal});
    }

    if (!isFinished(onboarding.status)) {
        throw new Error(`Run ${onboarding.runId} did not finish after ${maxAttempts} attempts`);
    }

    return onboarding;
}
```

### Start a background job

A one-off job the app starts and does not wait for: `waitSeconds: 0` answers at once with the run's `runId`. Return
the id and poll the run as in "A workflow run" above, with a `getRun` server function that refuses runs of other
workflows. A result that is large or must outlive run retention is written by the workflow to a data table and read
through an API endpoint instead.

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

const WORKFLOW_KEY = 'export-contacts';

export const startExport = createServerFn({method: 'POST'})
    .middleware([bytechef])
    .validator((input: unknown) => ({listId: String((input as {listId?: unknown}).listId ?? '')}))
    .handler(async ({context, data}): Promise<{runId: string}> => {
        const run = await context.bytechef.workflows.execute(WORKFLOW_KEY, data, {waitSeconds: 0});

        return {runId: run.runId};
    });
```

### An action

Use an action only for a single operation where a workflow would be overkill, and say why an API endpoint does not
fit. Logic of more than one step belongs in an endpoint's workflow.

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

interface Contact {
    email: string;
    id: string;
}

function createContactInput(input: unknown): {email: string; name: string} {
    if (typeof input !== 'object' || input === null) {
        throw new TypeError('input must be an object');
    }

    const {email, name} = input as Record<string, unknown>;

    if (typeof email !== 'string' || typeof name !== 'string') {
        throw new TypeError('email and name must be strings');
    }

    return {email, name};
}

export const createContact = createServerFn({method: 'POST'})
    .middleware([bytechef])
    .validator(createContactInput)
    .handler(({context, data}) => context.bytechef.actions.execute<Contact>('crm', 'createContact', data));
```

### A tool

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

export const searchContacts = createServerFn({method: 'POST'})
    .middleware([bytechef])
    .validator((input: unknown) => ({query: String((input as {query?: unknown}).query ?? '')}))
    .handler(({context, data}) =>
        context.bytechef.tools.executeByName<{id: string; name: string}[]>('CRM__SEARCH_CONTACTS', data)
    );
```

### The proxy

Only where `bytechef:status` shows `proxy.enabled` and the method is listed.

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

export const getContactRaw = createServerFn({method: 'GET'})
    .middleware([bytechef])
    .validator((input: unknown) => ({id: String((input as {id?: unknown}).id ?? '')}))
    .handler(async ({context, data}) => {
        const response = await context.bytechef.proxy('crm', {
            method: 'GET',
            path: `/crm/v3/objects/contacts/${encodeURIComponent(data.id)}`,
        });

        return {body: response.body, bodyEncoding: response.bodyEncoding, status: response.status};
    });
```

### An AI chat with ByteChef tools

Needs `ai`, `zod`, a provider package (for example `@ai-sdk/anthropic`) and a model API key. That key is the app's
own secret, not governed by ByteChef — ask the human before adding it. A prompt endpoint in an app whose sign-in mode
is not `REQUIRED` is a public executor of every tool it is given, so `include` only read-only tools unless the human
decides otherwise. Workflows given to the model put their approval link into the model's reply, so leave them out.

```ts
import {anthropic} from '@ai-sdk/anthropic';
import {toAiSdkTools} from '@bytechef/app/ai-sdk';
import {createServerFn} from '@tanstack/react-start';
import {generateText, stepCountIs} from 'ai';

import {bytechef} from './bytechef';

export const ask = createServerFn({method: 'POST'})
    .middleware([bytechef])
    .validator((input: unknown) => ({prompt: String((input as {prompt?: unknown}).prompt ?? '')}))
    .handler(async ({context, data}) => {
        const result = await generateText({
            abortSignal: AbortSignal.timeout(60_000),
            model: anthropic('claude-sonnet-5-5'),
            prompt: data.prompt,
            stopWhen: stepCountIs(5),
            tools: await toAiSdkTools(context.bytechef, {include: ['CRM__SEARCH_CONTACTS']}),
        });

        return result.text;
    });
```

## Deploy

- **Vercel:** `vercel env add BYTECHEF_URL production`, `vercel env add BYTECHEF_APP_KEY production` and
  `vercel env add BYTECHEF_SESSION_SECRET production`; when the app is reached through a custom domain, also
  `vercel env add APP_URL production` with that address (an absolute URL such as `https://crm.example.com`); then
  `vercel deploy --prod`. `vercel.json` makes `npm run check` the build command, so a failing check fails the
  deploy. Reach the app only through the origin of `APP_URL` (not through another alias of the deployment), since the
  sign-in callback is registered for one address.
- **Self-host:** `docker build -t my-app .`; run it with `BYTECHEF_URL`, `BYTECHEF_APP_KEY` and
  `BYTECHEF_SESSION_SECRET` set, and `APP_URL` (an absolute URL such as `https://crm.example.com`) behind a reverse
  proxy.
- The instance URL registered in ByteChef must be the app's public URL: sign-in returns to `<that URL>/auth/callback`.
- After the key is rotated in ByteChef, update the host's variable and redeploy.
- **Record the deployment.** CI records it with `bytechef automation app deployment record --version <name> --commit <sha> --url <url>`,
  adding `--app-id` and `--instance-id` when there is no linked directory. It works in every environment and needs
  `APP_DEPLOY` there. A version name is only a label, and recording an existing name with a different commit is refused.

### Deploying from ByteChef to your own server

A `SELF_HOSTED` instance can be deployed from ByteChef through a deploy hook: ByteChef POSTs the version to an HTTP
endpoint on your server (or your CI), polls its status and can cancel it. `scripts/deploy-agent.mjs`
(`npm run deploy-agent`) is a reference implementation for one app on one machine, for testing and small
single-server setups. HTTPS is required for anything other than local testing: the agent itself speaks plain HTTP,
so put it behind a reverse proxy that terminates TLS. ByteChef refuses an `http` deploy URL outside the DEVELOPMENT
environment.

- **Environment variables** (no other configuration):
  - `DEPLOY_AGENT_TOKEN`: required, at least 32 characters (for example `openssl rand -base64 48`). The agent refuses
    to start without it and does not pass it to the command.
  - `DEPLOY_COMMAND`: required, the fixed command that deploys the app.
  - `DEPLOY_AGENT_HOST` (default `127.0.0.1`) and `DEPLOY_AGENT_PORT` (default `8787`). The agent speaks plain HTTP
    and warns at startup when the host is not a loopback address; put a TLS reverse proxy in front of it then.
  - `DEPLOY_AGENT_PUBLIC_URL`: optional, reported as the deployment's URL when the command succeeds.
  - `DEPLOY_AGENT_KILL_GRACE_MS`: how long a cancel waits after SIGTERM before it sends SIGKILL (default `10000`).
- **The command** runs through the shell, one deployment at a time. The version reaches it only as the environment
  variables `BYTECHEF_GIT_REF`, `BYTECHEF_GIT_COMMIT_SHA`, `BYTECHEF_VERSION` and `BYTECHEF_ENVIRONMENT`; any of them
  may be unset. `BYTECHEF_GIT_COMMIT_SHA` is 7 to 64 hexadecimal characters, and `BYTECHEF_GIT_REF` and
  `BYTECHEF_VERSION` never start with `-`. Quote them where the command uses them. For example, with only
  `BYTECHEF_GIT_REF` required:

  ```bash
  DEPLOY_COMMAND='set -e; cd /srv/my-app; git fetch --prune origin; git checkout --detach "${BYTECHEF_GIT_COMMIT_SHA:-origin/$BYTECHEF_GIT_REF}" --; npm ci; npm run build; systemctl restart my-app'
  ```

  The command's output is not reported; a failure is reported as `Exit code <n>` only.
- **Endpoints**, each requiring `Authorization: Bearer <DEPLOY_AGENT_TOKEN>`:
  - `POST /` with `{"environment", "gitRef", "gitCommitSha", "version"}` starts a deployment and answers 202 with
    `{"id", "status"}`.
  - `GET /{id}` answers `{"id", "status", "url"?, "errorMessage"?}`, `status` being `QUEUED`, `BUILDING`, `READY`,
    `FAILED` or `CANCELED`.
  - `POST /{id}/cancel` sends SIGTERM to the command's process group, then SIGKILL after the grace period, and marks
    the deployment `CANCELED`. A deployment that already finished answers 200 with its current state.
  - Other answers: 400 for a body that is not a JSON object or a value that fails the rules above, 401 without the
    token (with an empty body), 404 for an unknown id or path, 405 for a wrong method, 409 for a second deployment
    while one is still running, and 413 for a body over 16 KB.
- **Status lives in memory.** When the agent restarts it forgets every deployment. ByteChef then gets 404 for a
  deployment that was in flight and marks it failed ("The deploy endpoint no longer knows this deployment"). An
  agent stopped with SIGINT or SIGTERM sends SIGTERM to a command that is still running, but one that crashed does
  not, so check the server before you deploy again.
- **Pointing ByteChef at it.** Create an HTTP Client connection with Bearer Token authorization holding the same
  token, and set it as the instance's deployment connection with the deployment setting `deployUrl` (for example
  `https://deploy.crm.example.com/`). `statusUrl` and `cancelUrl` are optional templates containing `{id}`, on the
  same scheme, host and port as `deployUrl`; they default to `{deployUrl}/{id}` and `{deployUrl}/{id}/cancel`. Never
  put the token in the deployment settings.
