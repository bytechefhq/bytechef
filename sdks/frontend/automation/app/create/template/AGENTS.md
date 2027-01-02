# Working in this ByteChef app

This app calls external systems only through ByteChef, using the app key in `BYTECHEF_APP_KEY`. An admin decides in
ByteChef which API collections, connections, actions, tools, proxy methods, workflows and data tables this app may use.

## Rules

1. **Pick the first option that fits, and say why when you go past the first.**
   1. **API Platform endpoint** — the default, for logic that answers within a request (`api.call`).
   2. **Call-workflow need** — for long-running runs, approval-waiting runs, and background one-off runs the app
      starts and does not wait for (`workflows.execute` with `waitSeconds: 0`, then poll `getRun`).
   3. **Direct action or tool** — a single operation where a workflow would be overkill, or tools for an app that
      runs its own LLM.
   4. **Proxy** — last resort, for a raw API call no action covers.

   Rows of a data table that the app only shows or changes need none of these: a table need reads and writes them
   directly (`tables.own.list`, `tables.all.list` and so on), without a reason. Logic, checks and side effects stay in a
   workflow behind an API endpoint. Periodic work is a scheduled ByteChef workflow writing to a data table; the app
   reads the results through a table need or an API endpoint. Business logic in a ByteChef workflow can be changed, disabled and reused without redeploying the app;
   the same logic as a chain of actions in this app's code cannot. You write every workflow yourself, as a file in
   this repository: a visual workflow (see "Visual workflow files"), or a code workflow when the logic needs code or
   the human asks for it (step 6 of "Setting up the app with ByteChef"). When a workflow needs an API no ByteChef
   component covers, always ask the human, even if they said
   earlier to just proceed: the HTTP Client component keeps the call inside that one workflow, while a custom component
   is visible to and reusable by every workflow on the instance and needs an admin API key to publish, which this
   app's automation profile does not hold.
2. **Every third-party system goes through `@bytechef/app`.** Never add an API key, OAuth client or vendor SDK for a
   system this app reaches through ByteChef, and never call such a system's API directly.
3. **Discover before building.** Run `npm run -s bytechef:status` and use only the operations it lists. It does not list
   data tables and agents: `bytechef automation app status` lists the tables, `bytechef automation app needs list` the agents. Its
   `apiCollections` give the `v{n}/{contextPath}` path of each collection the app may call, `available` and endpoints (`METHOD path`);
   `api.list()` adds each endpoint's request and response schemas. Action input schemas come from the component's full
   property definition; a field shown as an open object depends on the connection — ask the human what to send.
   `"inputSchema": null` means the schema is unavailable, not that the operation is forbidden.
4. **Only `src/server/` imports the ByteChef client** (`createBytechefClient`, `bytechefRequestMiddleware`), apart
   from `src/start.ts`, the sign-in routes in `src/routes/auth/` and the routes in `src/routes/api/`; types and
   pure helpers such as `isFinished` may be imported anywhere, and `@bytechef/app/files` and `@bytechef/app/chat` are made for
   the browser.
   Components call the server functions declared in `src/server/`, never the client. For files they use the parts in
   `src/components/files/` (see "Files of a row"), and for a chat `<Chat>` (see "A chat with an agent"). Nothing from ByteChef goes under a `VITE_` variable.
5. **Write purpose-built server functions** on `bytechef` from `src/server/bytechef.ts`, with `.validator(...)` and a
   concrete return type, exposing exactly what the page needs. The overview and "Try it" in `src/server/dev.ts` exist
   only in development builds; replace the placeholder page with real features, but keep `src/server/dev.ts`:
   `npm run check` reads it to find the development-only server functions. Do not use the ready-made server
   functions from `@bytechef/app/tanstack-start/server-fns` unless the human asks — each one is a public endpoint.
   `npm run check` fails when they are in the build; if the human asked for them, set
   `"bytechef": {"allowReadyMadeServerFns": true}` in `package.json` and the check only warns.
6. **When something is not allowed, ask; do not work around it.** If an endpoint, operation or need is missing
   from what the app may call, or a call fails with `APP_OPERATION_NOT_ALLOWED` or `APP_API_ENDPOINT_NOT_FOUND`, stop
   and tell the human what to ask a ByteChef admin for: the API collection, or the need's key, the component, and the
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
     callback is registered for one address, and the file routes refuse requests from any other.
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
2. **The app first.** An app belongs to a project: it ships with the project's versions and runs wherever the
   project is deployed. `bytechef automation app create --project <id or name> --name my-app --env-file .env.local`,
   run once in this directory, creates the app in that project (and the project, when no project has that name;
   `bytechef automation project list` shows the projects) and writes `BYTECHEF_URL` and the key of the app's preview,
   its DEVELOPMENT instance, into `.env.local` without printing it (never commit `.env.local`). It prints the
   project's id and the `workflow apply --project-id <id>` command that puts the visual workflow files in that same
   project (step 3): the app ships only with the project it is in. When the app's workflows are code workflows,
   deploy their file first (step 6) and then create the app with `--project <id of that project>`. Then
   `bytechef automation app link --app-id <id>` writes the app's id and the preview's `instanceId` into
   `.bytechef/app.json`; commit that file. The preview is the app under `npm run dev`. It has no URL to set: users
   sign in to it through `http://localhost:3000/auth/callback`, so keep the development server on port 3000. Its
   sign-in mode is set with `bytechef automation app preview set --sign-in NONE` (or `OPTIONAL`, `REQUIRED`).
   On a local ByteChef server, sign-in redirects to the dev `public-url` (`http://127.0.0.1:5173`, the Studio client dev
   server), so that client dev server must be running.
3. **API endpoints, the default.** Write each endpoint workflow as `bytechef/workflows/<project>/<workflow>.json` with
   `"kind": "API_ENDPOINT"` in `project.json` (an `apiPlatform/v1/newApiRequest` trigger, ending in
   `apiPlatform/v1/responseToAPIRequest`) → `bytechef automation workflow apply bytechef/workflows/<project>`, the
   first time with `--project-id <the app's project id>` →
   `bytechef automation project publish bytechef/workflows/<project>`, which prints the published project version →
   then through the MCP server: `createAppApiCollection` (once per app area, with that `projectVersion` and a
   `contextPath`) → `createAppApiEndpoint` per endpoint (method, path, the workflow's `workflowUuid` from
   `project.json`). An `unresolved` result created nothing: call again with `connections` picked from the listed
   candidates. An `arming failed` result (from either tool) saved the collection or endpoint disabled: do not create
   it again; tell the human a person must enable it (`DEPLOYMENT_EDIT` for a collection; `API_PLATFORM_EDIT` on the
   endpoint and `DEPLOYMENT_EDIT` on the collection's deployment for an endpoint). A collection that failed this way
   still gets its endpoints; its calls answer 409 until it is enabled. Declare the collection as an API collection need
   of the app (step 8), with the names of the endpoints the app calls in `endpoints`, and choose it for the preview. The
   app may then call the endpoints the accepted need names, and no others, at `v{collectionVersion}/{contextPath}/{path}`;
   an empty list allows none, and a new endpoint must be added to the need and accepted. To change endpoint logic: edit the
   file → `workflow apply` → `project publish` → `updateAppApiCollectionVersion` with the new `projectVersion`; the
   confirmed need stays valid. `listAppApiCollections` (or `bytechef automation api-collection endpoint list --collection-id <id>`)
   lists the endpoints.
4. **Scheduled work** (the app shows results of periodic work): `createAppDataTable` (on a re-run it refuses an
   existing `baseName`; reuse that table) → a workflow file with `"kind": "SCHEDULED"` (a schedule trigger writing
   with `dataTable/v1/createRecords` or `dataTable/v1/updateRecord`, `table` = the table's `baseName`) and one with
   `"kind": "API_ENDPOINT"` for the endpoint that reads it with `dataTable/v1/findRecords` (leave this one out when the
   app reads the table through a table need, step 8) → `workflow apply` →
   `project publish` → `deployProject` with the scheduled workflow's `workflowUuid` in `enabledWorkflows` →
   collection, endpoint and need as in step 3, or the table need. The app never starts a scheduled workflow.
5. **Workflows, only for long-running, approval or background runs.** A workflow file with `"kind": "APP_CALLABLE"`
   (the `workflow/v1/newWorkflowCall` trigger with an `inputSchema`) → `workflow apply` → `project publish` →
   `deployProject`. Declare the workflow as a workflow need of the app under the key your code passes to
   `workflows.execute`, and choose the deployment that runs it for the preview: `preview set
   --workflow-deployment <project deployment id>` for a workflow of the app's own project, or `--deployment
   <key>=<project deployment id>` for one of another project. To change a workflow: edit the
   file → `workflow apply` → `project publish` → `deployProject`; the confirmed need stays valid.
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
   `.ts`, and never `import` or `export` in the `.ts`. For an app that ships with this project, deploy the file once
   before `bytechef automation app create --project <id>`: a project that `app create` made is not a code project, and
   the deploy refuses it. Pass `--app-commit <full sha> --app-ref <branch>` on later deploys, once the app's needs are
   accepted, to ship the app with the version. The deploy
   publishes a new version; a `401` or `403` means the
   profile's key cannot deploy, so stop and ask a person. Find the ids with `listProjects` (the project `id`),
   `getProject` (the highest `PUBLISHED` entry of `versions`) and `listWorkflows` (each `workflow_uuid`, by label; its
   `version` is not the project version). Then declare the needs as in steps 3 to 5, with these ids in place of `workflow apply`
   and `project publish`: an endpoint gets a collection of its own for this project (`createAppApiCollection` with its own
   `contextPath`), a schedule goes into `deployProject`'s `enabledWorkflows`, and a Call-workflow run is a workflow
   need. To change it, edit the `.ts`, compile and deploy again, and run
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
   `"usable": true` can fill a need. Declare a connection need of the app (for example key `crm`, component `hubspot`,
   actions for this app's code, tools for this app's own AI) and choose the connection for the preview.
8. **The app's needs.** The needs are what the app's code calls, each under a key: workflows, connections,
   API collections and data tables. Write them to a JSON file keyed like the code:

   ```json
   {
     "workflows": {
       "onboard": {
         "projectUuid": "0f7c1c5e-3d0b-4a53-9a0e-6f0f5b0c2d11",
         "workflowUuid": "5b1f7a52-8a0d-4a0e-b1a4-2f8f7f3f9c22"
       }
     },
     "connections": {
       "crm": {
         "componentName": "hubspot",
         "connectionVersion": 1,
         "actionNames": ["getContact", "createContact"],
         "toolNames": []
       }
     },
     "apiCollections": {
       "orders": {
         "name": "Orders",
         "endpoints": ["getOrders"]
       }
     },
     "tables": {
       "requests": {
         "tableName": "requests",
         "columns": {"title": "STRING", "status": "STRING", "owner": "STRING"},
         "operations": ["READ", "CREATE"],
         "ownerColumn": "owner",
         "writableColumns": ["title"]
       }
     }
   }
   ```

   A table need names the columns the app may read, the operations (`READ`, `CREATE`, `UPDATE`, `DELETE`) and the columns
   it may write. As soon as rows belong to a person, name an `ownerColumn` (a `STRING` or `NUMBER` column that is listed in
   `columns` but not in `writableColumns`) and call `tables.own`: ByteChef writes the signed-in person's id into it and shows each person only
   their own rows. That needs sign-in, so it does not work with the sign-in mode `NONE`. Without an `ownerColumn` the
   code calls `tables.all`, and whoever the app lets in can see the rows when the need allows `READ`, and add, change or
   delete them when it allows `CREATE`, `UPDATE` or `DELETE`. Tell the human this, with the table and the operations,
   and wait for their answer before you pass `--accept`. When a table in use gets an owner column later, follow "Data
   tables" in the README of `@bytechef/app`: a second key for the same table avoids a gap. A column that holds files has
   the type `FILE`; who may open them is one more question for the human, see "Files of a row".

   An agent that people chat with is a need of its own, see "A chat with an agent".

   `listAppCallableWorkflows` gives a workflow's `projectUuid` and `workflowUuid`. Set the file on the app's draft with
   `bytechef automation app needs set --file needs.json`. `--connection crm=hubspot:1` declares a connection need without
   actions and tools, which allows no call yet. `bytechef automation app needs list` shows the draft. The needs stay
   unaccepted until they are accepted: show them to the human and pass `--accept` to `needs set` once they agreed, or
   let a person accept them in ByteChef. The preview and the project's next version use only what was
   accepted: an app that was never accepted is left out of the version, and one that changed since stops the publish.
   Then fill each need for the preview, by key, with
   `bytechef automation app preview set --connection crm=<connection id>` and its options `--deployment`
   (a workflow of another project), `--agent-deployment` (an agent of another project), `--api-collection` and `--table` (`bytechef automation data-table list` shows the
   ids); what you do not pass stays as it is. Once the needs are
   accepted, set the commit the next version ships with
   `bytechef automation app commit set --sha <full sha> --ref main`; a commit set before that waits in the draft.
   In each project deployment a person confirms the needs, in ByteChef or with
   `bytechef automation app confirm --app-id <id> --project-deployment <id> --version <project version>`, and then
   switches the app on, on the **Apps** tab of the deployment. No command switches an app on. Outside DEVELOPMENT both
   stay their decision.
9. **Check.** `npm run -s bytechef:status` shows what the app may now call, except data tables and agents; `bytechef automation app
   status` shows the app and its instances as ByteChef sees them, with its data tables and a warning for each one that
   visitors can reach. Pass these warnings on to the human.
10. **Use it from the app** with the recipes below: API endpoints, data tables and workflows from server functions; actions only
   for a single operation; `<Chat>` for a chat with a ByteChef agent; tools, and optionally workflows, for a model that the app
   calls itself, through `toAiSdkTools`.
11. **Loop rules.** Never print or echo `BYTECHEF_APP_KEY`: pass `--env-file .env.local` so the CLI writes the key
    there and never prints it; `bytechef automation app key rotate --preview --env-file .env.local` replaces it the
    same way. Stay in DEVELOPMENT: the app's draft, needs, commit and preview (create, link, `needs set`,
    `commit set`, `preview set`, `key rotate --preview`) change only there, while reads (`app list`, `app status`,
    `app instance list`, `release list`) work in every environment. Publishing and deploying the project, confirming
    needs and switching an app on outside DEVELOPMENT stay a person's decision. Ask a person to create sign-in
    connections. Without a configured CLI, rule 6 under "Rules" applies: ask a ByteChef admin to set the needs.
    `bytechef automation app list` lists the workspace's apps. Where an app has several instances,
    `bytechef automation app instance list --app-id <id>` lists them; a project deployment's instance is picked with
    `--project-deployment <id>`. The linked directory names the app in DEVELOPMENT only: in any other environment
    pass `--app-id <id>` too.

## Visual workflow files

A visual workflow is a JSON definition in `bytechef/workflows/<project>/<workflow>.json`, one directory per project
(its name becomes the project's name when apply creates the project), with `project.json` beside the definitions.
`bytechef/workflows/README.md` describes `project.json` and `.bytechef/applied.json`. Commit the definitions and
`project.json`; `applied.json` is this checkout's apply state and is git-ignored.

- **Writing the file.** Read the definition format with `getWorkflowBuildInstructions` and look up every component,
  action, trigger and property option over the MCP server, as the `bytechef-workflow-builder` skill describes
  (`searchComponents`, `getActionDefinition`, `searchTriggers`, `getTriggerDefinition`, `lookupPropertyOptions`).
  Never guess a name. A workflow's `label` is its name in ByteChef. Before the first apply, write each file's `kind`
  into `project.json`.
- **Applying.** `bytechef automation workflow apply bytechef/workflows/<project>` applies every workflow file of the
  directory to its DEVELOPMENT DRAFT; `--file <name>.json` applies one. The first apply takes
  `--project-id <id>`, the project `app create` printed, and records it in `project.json`; without it the apply creates
  a new project and needs `--workspace-id <id>`, and it refuses a name the workspace already has. It creates each
  workflow and writes the ids into `project.json`. ByteChef validates
  each definition in full, its kind's rules included, so there is no separate validate step. Warnings, such as a
  missing connection, are printed after a successful apply.
- **Exit codes.** `0`: done. `1` ending in `Not applied (refused, fix and apply again: <files>)`: the definition was
  refused, by the CLI (not JSON, an unknown `kind`) or by ByteChef (a 422 with the problems listed: a validation error,
  a kind problem, a component the app may not use); fix the file yourself from the printed problems and apply again.
  `2`: a human must decide, so stop and ask, quoting the printed line, which names the flag or command that continues.
  Exit 2 comes from a first apply without `--project-id` or `--workspace-id` (use the app's project, or ask which
  workspace), a project of the same name in the workspace, a `--project-id` other than the one `project.json` holds or
  of a code project, a leftover workflow with the same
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
`BytechefAppError` is thrown only for errors ByteChef itself answers: `APP_API_ENDPOINT_NOT_FOUND` (no endpoint the
app may call matches), `APP_API_COLLECTION_UNAVAILABLE` (the collection is disabled), `APP_EXECUTION_FAILED`,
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

### Rows of a data table

For rows the app shows or changes without further logic. `tables.own` is for the rows of the signed-in person and needs
an `ownerColumn` in the table need, `tables.all` is for the rows of everybody and needs a table need without one. The
server function decides who may call, so check `context.user` first. Check row ids, column names and conditions that come
from the browser before you pass them on.

```ts
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

interface RequestSummary {
    id: string;
    title: string;
}

export const listMyRequests = createServerFn({method: 'GET'})
    .middleware([bytechef])
    .handler(async ({context}): Promise<RequestSummary[]> => {
        if (!context.user) {
            throw new Error('Sign in to see your requests');
        }

        const {rows} = await context.bytechef.tables.own.list('requests', {
            limit: 50,
            sorts: [{column: 'title', direction: 'ASC'}],
        });

        return rows.map((row) => ({id: String(row.id), title: String(row.title ?? '')}));
    });

export const addRequest = createServerFn({method: 'POST'})
    .middleware([bytechef])
    .validator((input: unknown) => ({title: String((input as {title?: unknown}).title ?? '')}))
    .handler(async ({context, data}): Promise<{id: string}> => {
        if (!context.user) {
            throw new Error('Sign in to add a request');
        }

        const row = await context.bytechef.tables.own.insert('requests', {title: data.title});

        return {id: String(row.id)};
    });
```

All visitors without a sign-in share one limit of calls per minute. Keep the rows a public page shows for a while in this
server instead of asking ByteChef for each visitor. A call over the limit throws `APP_CALL_LIMIT_EXCEEDED`, and
`error.retryAfterSeconds` says how long to wait.

### Files of a row

A File column holds one file per row, or `null`. This app has every part it needs, so never write an upload route, an
`<input type="file">` or a link to a file yourself:

- `src/routes/api/files/`: the two routes that carry the bytes. The app key stays on the server.
- `src/server/files.ts`: the list of the columns these routes open. It is empty in a new app, and everything that is not
  in it answers 404.
- `src/components/files/`: `FileInput` to add a file, `Picture` to show one, `FileButton` to download one. Do not
  change these three files: they hold the form while a file is on its way and ask again for pictures that failed. Put your
  own look and texts around them.

**1. The need.** List the column as `FILE` in `columns`, and also in `writableColumns` when people add files:

```json
{
  "tables": {
    "requests": {
      "tableName": "requests",
      "columns": {"title": "STRING", "photo": "FILE", "owner": "STRING"},
      "operations": ["READ", "CREATE", "UPDATE"],
      "ownerColumn": "owner",
      "writableColumns": ["title", "photo"]
    }
  }
}
```

**2. Decide who may open the files.** The routes know a table, a column and a row id, but not what your pages show. Row ids
are easy to guess, so a page that hides a row does not protect its file. Answer these questions for each column, and ask
the human when the task does not say it:

- **Whose rows?** `rows: 'own'` when the need has an `ownerColumn`: ByteChef gives each person only the files of their own
  rows. `rows: 'all'` when it has none.
- **With `'all'`, which rows does this person see in the app?** Write that as `mayRead`. It gets `context` and `rowId`, and
  returns `true` only for a row that the app shows to this person. Make the same check as the server function that lists the
  rows.
- **Is every row really for everybody?** Only then write `everyRow` as `mayRead`. It opens the file of each row that the need
  covers, also of rows that no page shows, to every signed-in person, and with `visitors` to anyone. Tell the human this
  first and wait for the answer.
- **May people open it who are not signed in?** `visitors: true` allows that, for `'all'` and in an app with the sign-in mode
  `OPTIONAL` or `NONE`. `mayRead` is still asked. Without it, reading needs a sign-in, so with `NONE` nobody can read.
- **May people add files?** `upload: true`. It always needs a signed-in person: with `NONE` nobody can upload, and
  `visitors` does not change that.

Never open a column with `everyRow` or `visitors` only to make an error go away. This is `src/server/files.ts` for the need
above. Each person adds and opens the photos of their own requests:

```ts
import type {FileRouteOptionsI} from '@bytechef/app/tanstack-start';

import {authOptions} from './bytechef';

export const fileOptions: FileRouteOptionsI = {
    appUrl: authOptions.appUrl,
    columns: [{column: 'photo', rows: 'own', tableKey: 'requests', upload: true}],
};
```

Keep only the lines for columns this app has. Each line opens files. This one lets signed-in people open the pictures of
published articles. Put it into `columns` of `fileOptions`; on its own it opens nothing:

```ts
import type {FileColumnI, FileReadI} from '@bytechef/app/tanstack-start';

async function isPublished({context, rowId}: FileReadI): Promise<boolean> {
    const {rows} = await context.bytechef.tables.all.list('articles', {
        conditions: [
            [
                {column: 'id', operation: 'EQUALS', value: rowId},
                {column: 'published', operation: 'EQUALS', value: true},
            ],
        ],
        limit: 1,
    });

    return rows.length === 1;
}

export const articlePicture: FileColumnI = {
    column: 'picture',
    mayRead: isPublished,
    rows: 'all',
    tableKey: 'articles',
};
```

This one, also for `columns`, opens the manual of every product to everybody, signed in or not:

```ts
import {everyRow, type FileColumnI} from '@bytechef/app/tanstack-start';

export const productManual: FileColumnI = {
    column: 'manual',
    mayRead: everyRow,
    rows: 'all',
    tableKey: 'products',
    visitors: true,
};
```

- The need lists each column that `mayRead` compares, here `published`. A file that answers 502 means that `mayRead` or
  ByteChef failed; the code is in the log of the app. Do not catch errors of ByteChef in `mayRead`.
- `mayRead` runs once for each picture of a list, so keep it to one quick call. Its `rowId` is always text. Keep answers in
  this server only when they are the same for everybody, and for a short time.
- All visitors without a sign-in share one limit of calls, and each picture counts. A public page with many pictures needs a
  route of its own that keeps copies of those that everybody may see. That route makes the same check as `mayRead`, keeps
  only pictures (`isPicture`) and sends the headers of `getFile` along unchanged.

**3. Save the row.** The file is uploaded as soon as a person chooses it, and belongs to no row yet. The field then holds an
upload with an `uploadId`, and an insert or an update puts it into the row. The server function takes the whole value of the
field and checks it. A stored file, which has an `id`, did not change, so its column is left out. The page gets `undefined`
when the sign-in has ended: with `REQUIRED` by itself, with `OPTIONAL` from these functions.

```ts
import type {TableFile, TableRow} from '@bytechef/app';
import {createServerFn} from '@tanstack/react-start';

import {bytechef} from './bytechef';

export interface RequestRow {
    id: string;
    photo: TableFile | null;
    title: string;
}

type RequestValues = {
    photo?: {uploadId: string} | null;
    title: string;
};

function toRequestInput(input: unknown): {id?: string; values: RequestValues} {
    const {id, photo, title} = Object(input) as {id?: unknown; photo?: unknown; title?: unknown};
    const values: RequestValues = {title: String(title ?? '')};
    const file = Object(photo) as {id?: unknown; uploadId?: unknown};

    if (photo === null) {
        values.photo = null;
    } else if (typeof file.uploadId === 'string') {
        values.photo = {uploadId: file.uploadId};
    } else if (id === undefined || file.id === undefined) {
        throw new TypeError('photo must be null, an upload or the stored file of the row');
    }

    return {id: id === undefined ? undefined : String(id), values};
}

function toRequestRow(row: TableRow): RequestRow {
    return {id: String(row.id), photo: (row.photo ?? null) as TableFile | null, title: String(row.title ?? '')};
}

export const listRequestsWithPhotos = createServerFn({method: 'GET'})
    .middleware([bytechef])
    .handler(async ({context}): Promise<RequestRow[] | undefined> => {
        if (!context.user) {
            return undefined;
        }

        const {rows} = await context.bytechef.tables.own.list('requests', {
            limit: 50,
            sorts: [{column: 'id', direction: 'DESC'}],
        });

        return rows.map(toRequestRow);
    });

export const saveRequest = createServerFn({method: 'POST'})
    .middleware([bytechef])
    .validator(toRequestInput)
    .handler(async ({context, data: {id, values}}): Promise<RequestRow | undefined> => {
        if (!context.user) {
            return undefined;
        }

        const {own} = context.bytechef.tables;

        return toRequestRow(
            id === undefined ? await own.insert('requests', values) : await own.update('requests', id, values)
        );
    });
```

The list is the newest 50 rows. `offset: 50` gives the next 50, and the answer also has the `total`.

With `tables.all`, ByteChef does not check whose row it is. Before an update, read the row in the server function and refuse
unless `context.user` may change it. Never take the owner from the browser.

**4. The page.** After the save, the returned row goes back into the form, because an upload can be used once. So a form that
stays open after a save edits the saved row. Give the form for new rows another `key` after each save.

```tsx
import type {TableFile, TableFileUpload} from '@bytechef/app/files';
import {useRouter} from '@tanstack/react-router';
import {type SubmitEvent, useState} from 'react';

import {FileButton} from '@/components/files/file-button';
import {FileInput} from '@/components/files/file-input';
import {Picture} from '@/components/files/picture';
import {Button} from '@/components/ui/button';
import {type RequestRow, saveRequest} from '@/server/requests';

interface RequestFormProps {
    autoFocus?: boolean;
    onSaved: () => void;
    onStatusChange: (status: string) => void;
    request?: RequestRow;
}

export function RequestForm({autoFocus, onSaved, onStatusChange, request}: RequestFormProps) {
    const [id, setId] = useState(request?.id);
    const [isSaving, setIsSaving] = useState(false);
    const [photo, setPhoto] = useState<TableFile | TableFileUpload | null>(request?.photo ?? null);
    const [problem, setProblem] = useState<'signedOut' | 'unknown'>();
    const [title, setTitle] = useState(request?.title ?? '');

    const handleSubmit = async (event: SubmitEvent) => {
        event.preventDefault();

        if (isSaving) {
            return;
        }

        setIsSaving(true);
        setProblem(undefined);
        onStatusChange('Saving');

        try {
            const savedRequest = await saveRequest({data: {id, photo, title}});

            if (savedRequest) {
                setId(savedRequest.id);
                setPhoto(savedRequest.photo);
                onSaved();
            } else {
                setProblem('signedOut');
            }

            onStatusChange(savedRequest ? 'Saved' : '');
        } catch {
            setProblem('unknown');
            onStatusChange('');
        } finally {
            setIsSaving(false);
        }
    };

    return (
        <form className="flex flex-col gap-4" onSubmit={handleSubmit}>
            <label className="flex flex-col gap-2 text-sm font-medium">
                Title
                <input
                    autoFocus={autoFocus}
                    className="rounded-md border border-input px-3 py-2"
                    onChange={(event) => setTitle(event.target.value)}
                    readOnly={isSaving}
                    required
                    value={title}
                />
            </label>

            <FileInput
                column="photo"
                disabled={isSaving}
                label="Photo"
                onChange={setPhoto}
                pictures
                tableKey="requests"
                value={photo}
            />

            <Button aria-disabled={isSaving} type="submit">
                Save
            </Button>

            {problem === 'signedOut' && (
                <p role="alert">
                    Your sign-in has ended, so nothing was saved.{' '}
                    <a className="underline" href="/auth/login?returnTo=/" rel="noopener" target="_blank">
                        Open the sign-in in a new tab
                    </a>
                    , then click Save here again.
                </p>
            )}

            {problem === 'unknown' && (
                <p role="alert">
                    The request may not have been saved.{' '}
                    <a className="underline" href="/requests" rel="noopener" target="_blank">
                        Look at the list
                    </a>{' '}
                    before you try again. If your changes are not there, choose the photo again.
                </p>
            )}
        </form>
    );
}

export function RequestsPage({requests}: {requests: RequestRow[]}) {
    const [formNumber, setFormNumber] = useState(0);
    const [status, setStatus] = useState('');

    const router = useRouter();

    const handleSaved = () => {
        setFormNumber(formNumber + 1);

        void router.invalidate();
    };

    return (
        <main className="mx-auto flex max-w-2xl flex-col gap-6 p-8">
            <RequestForm
                autoFocus={formNumber > 0}
                key={formNumber}
                onSaved={handleSaved}
                onStatusChange={setStatus}
            />

            <p role="status">{status}</p>

            <ul className="flex flex-col gap-4">
                {requests.map(({id, photo, title}) => (
                    <li className="flex flex-wrap items-center gap-4" key={id}>
                        <Picture
                            alt={`Photo of ${title}`}
                            column="photo"
                            file={photo}
                            rowId={id}
                            size="small"
                            tableKey="requests"
                        />

                        <span className="min-w-0 wrap-anywhere">{title}</span>

                        {photo && (
                            <FileButton column="photo" rowId={id} tableKey="requests">
                                Save {photo.name}
                            </FileButton>
                        )}
                    </li>
                ))}
            </ul>
        </main>
    );
}
```

The route of the page, here `/requests`, calls `listRequestsWithPhotos()` in its loader and passes the rows on. When it gets
`undefined`, the sign-in has ended, and the loader sends the person to sign in:
`throw redirect({href: '/auth/login?returnTo=/requests', reloadDocument: true})`, from `@tanstack/react-router`.
Only in an app with a sign-in: with `NONE`, `/auth/login` comes straight back and the page would load forever. `tableKey`
and `column` are those of `src/server/files.ts`. "Saved" is outside the form, because the new form replaces the old one. The
button has `aria-disabled` instead of `disabled`, so that it keeps the focus.

To know when you build with these parts:

- **A form waits for its file by itself.** While a file is on its way, and after an upload that failed, the form of the
  field can't be sent, and the field says why. A save without a submit event, such as a button with `onClick`, is not held,
  and in a form with steps or tabs the person may not see the field. In both cases use `onBusyChange`: keep one state for
  each field, join them with `||`, disable the save with it and say why beside it.
- An upload ends when its field leaves the page. Hide the steps or tabs that are not in use instead of removing them.
- To disable the field, use its `disabled`. In a `<fieldset disabled>` its buttons **Cancel** and **Try again** are off too.
- A form that edits rows needs `key={request.id}`, so that another row starts with a new form.
- `value` is `null`, the stored file of the row or what `onChange` gave. `null` in an update removes the file.
- `Picture` and `FileButton` need a row that is saved. `Picture` shows nothing for `null`, for an upload and for a file
  that is no picture. When a grid needs a box there, draw your own. Offer every file with a `FileButton`, and never decide
  by the `type` or the name of a file what it is: only `isPicture` says so.
- A stored picture above 5 MB isn't shown, only its `alt`. Put a `FileButton` beside a `Picture`, so it can still be
  downloaded.
- `FileInput` makes JPEG, PNG and WebP pictures smaller and removes the place where they were taken. HEIC, AVIF, GIF and
  TIFF pictures are refused in every field; on an iPhone, choose the photo from the photo library instead of from Files.
  Everything else, videos too, is sent as it is and keeps its place, and so does a photo that your server code sends.
- The parts show their errors themselves, also a link to sign in again. When the field says "The file does not exist", its
  column is not in `src/server/files.ts` with `upload: true`. When no picture and no file of a column opens, the column is
  not in that list at all. The log of the development server names the column in both cases, and the error of a `mayRead`.
- ByteChef does not check files for viruses, and members who may see the data table in ByteChef can open all its files. Tell
  the human both before you pass `--accept`.
- The largest file is the limit of the ByteChef server, 10 MB by default. On Vercel it is 4 MB, because a function there
  takes no more than 4.5 MB. `maxFileSizeBytes` in `fileOptions` replaces the 4 MB. A higher value helps only when the host
  takes such files, and never goes above the limit of ByteChef.
- When uploads and reads answer 403 behind a proxy, set `APP_URL` (rule 9).
- `Error: aborted` in the log of the app is a browser that went away during an upload. Nothing is wrong then.

### Show results of scheduled work

A scheduled ByteChef workflow writes its results to a data table. The app reads them with `tables.all.list` through a
table need with `READ` alone, as above, or through an endpoint whose workflow reads the table with
`dataTable/v1/findRecords`, as here. It never starts the schedule.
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
through a table need or an API endpoint instead.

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

### A chat with an agent

People chat with an agent that was built in ByteChef. Its model, tools and instructions stay there, so the app needs no model
key. This app has every part, so never write a chat, a chat route or an upload for it yourself:

- `src/routes/api/chat/$.ts`: the route that passes the chat on. The app key stays on the server.
- `src/server/chat.ts`: the list of the agents this route opens. It is empty in a new app, and every agent that is not in it
  answers 404.
- `src/components/chat/`: `Chat` beside a page, and `openChat`. Its look comes from the colors in `src/styles.css`.

**1. The need.** Add the agent under `agents`. The tool `listAppAgents` of the ByteChef MCP server lists the agents with
their `projectUuid` and `workflowUuid`; without it, ask the human for them:

```json
{
  "agents": {
    "support": {"projectUuid": "...", "workflowUuid": "...", "label": "Support"}
  }
}
```

**2. Tell the human who can use it,** and wait for the answer: everybody who can sign in to the app can talk to the agent, and
through it use all its tools, also those added later. A chat needs a signed-in person. With the sign-in mode `NONE` there is no
chat, and with `OPTIONAL` a visitor is asked to sign in.

**3. Open the route** for the key of the need, in `src/server/chat.ts`:

```ts
import type {ChatRouteOptionsI} from '@bytechef/app/tanstack-start';

import {authOptions} from './bytechef';

export const chatOptions: ChatRouteOptionsI = {agents: ['support'], appUrl: authOptions.appUrl};
```

**4. Put `Chat` around the page:**

```tsx
import {useRouter} from '@tanstack/react-router';

import {Chat} from '@/components/chat/chat';
import {openChat} from '@/components/chat/open-chat';
import {Button} from '@/components/ui/button';

export function Orders() {
    const router = useRouter();

    return (
        <Chat agent="support" onAnswered={() => router.invalidate()} side="right" suggestions={['Which orders are late?']}>
            <main className="p-8">
                <Button onClick={() => openChat({draft: 'What happened to order 1042?'})}>Ask about this order</Button>
            </main>
        </Chat>
    );
}
```

- `side` is `left` (default), `right` or `full`; `full` covers the page while the chat is open. `width` is the first width in
  percent, from 25 to 75. People can change it, close the chat and open it again. On a phone the chat starts closed.
- `suggestions` (at most 4, up to 200 characters each) and the `draft` of `openChat` only fill the message box. The person
  presses Send. Never send a message for them.
- `onAnswered` runs when an answer ended: load the data again that the agent may have changed. The page gets no text of the chat.
- One `Chat` per page, with nothing below it: on a wide screen it fills the rest of the window, and the page scrolls inside it.
- People can add pictures (JPEG, PNG, WebP) and `.txt`, `.md` and `.csv` files. On Vercel a file has at most 4 MB.
- When the agent needs an approval or asks a question, the chat shows it with buttons or a form, and the answer goes on after the
  person decided. When somebody else has to decide, the chat says so and the answer waits, for days if needed.

### An AI chat with ByteChef tools

Use this only for something that `Chat` can't do, for example a text that the app writes in one step. For a chat with people take
"A chat with an agent". This one needs `ai`, `zod`, a provider package (for example `@ai-sdk/anthropic`) and a model API key. That key is the app's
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
  sign-in callback is registered for one address and the file routes refuse any other. Files have up to 4 MB there (see
  "Files of a row").
- **Self-host:** `docker build -t my-app .`; run it with `BYTECHEF_URL`, `BYTECHEF_APP_KEY` and
  `BYTECHEF_SESSION_SECRET` set, and `APP_URL` (an absolute URL such as `https://crm.example.com`) behind a reverse
  proxy.
- The URL of the app in its project deployment must be the app's public URL: sign-in returns to
  `<that URL>/auth/callback`, and until it is set `/auth/login` answers 503 saying so. Set it in ByteChef or with
  `bytechef automation app instance update --app-id <id> --project-deployment <id> --url <url>`.
- After the key is rotated in ByteChef, update the host's variable and redeploy.
- **Record the release.** CI records it with `bytechef automation app release record --commit <sha> --url <url>`,
  adding `--app-id` and `--project-deployment` when there is no linked directory or outside DEVELOPMENT. It works in
  every environment and needs `APP_DEPLOY` there. The app's versions are written when its project is published, with the
  accepted commit of the draft (`bytechef automation app commit set`, or `--app-commit <full sha>` and `--app-ref <branch>`
  on `bytechef automation project publish`). A release on Vercel needs the ref. `bytechef automation app release list`
  shows the releases, `release retry` releases the deployed version again on the connected host, and `release cancel`
  cancels the release in progress.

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
  token. In ByteChef, open the app on the **Apps** tab of the project deployment. Its hosting target must be
  **Self-hosted**, which a new app starts with (**Edit** changes it). Under **Deployment settings**, select the connection
  and set the deploy URL, `deployUrl` in the CLI (for example `https://deploy.crm.example.com/`). `statusUrl` and `cancelUrl` are optional templates containing `{id}`, on the
  same scheme, host and port as `deployUrl`; they default to `{deployUrl}/{id}` and `{deployUrl}/{id}/cancel`. Never
  put the token in the deployment settings.
