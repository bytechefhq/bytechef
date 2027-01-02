---
name: ByteChef App Builder
description: This skill should be used when the user asks to "create a ByteChef app", "set up my app with ByteChef", "give my app a connection", "give my app a workflow", "put the ByteChef app key in .env.local", "call a ByteChef API endpoint", "run something on a schedule", "run a background job", or works in an app made from the create-bytechef-app template and wants Claude to create the app, declare what it needs, and write, apply and deploy the workflows it calls.
transports:
  required: [cli]
  optional: [mcp]
---

# ByteChef App Builder

An app made from the `create-bytechef-app` template reaches third-party systems only through ByteChef, with one app
key. An app belongs to a project: it ships with the project's versions and runs wherever the project is deployed.
This skill runs the loop that sets it up: create the app in its project and put its preview key in `.env.local`, write
the workflows behind the API endpoints the app calls as files in the app's repository, apply them to ByteChef, and
declare and fill what the app needs. Everything runs in ByteChef's DEVELOPMENT environment; staging and production
stay a person's decision, and outside DEVELOPMENT the CLI reads, confirms needs, rotates keys and records, retries and
cancels releases.
The template's own `AGENTS.md` carries the same loop for agents without this plugin.

Once an administrator activates the app and turns on "Show in App Portal" in Studio (there is no CLI command for
that), workspace members who may use an instance find the app in the App Portal and launch it from there.

This skill is not for an app that runs inside ByteChef, which has no repository. Its page is one source file that the
management MCP server reads and saves: use `listApps`, `getApp`, `getAppSource`, `saveAppSource` and
`getAppPreviewErrors`, always with environment DEVELOPMENT, and follow the instructions of that server. When the person
speaks of a part they selected in the preview, `getAppSelection` says which one it is. `createApp` makes
such an app and `proposeAppNeeds` changes what it uses. Both only propose: a person accepts the needs in ByteChef before
the app uses them and before the source can be saved, so ask before you create an app and stop to wait for the decision.

## How the app reaches ByteChef

For each thing the app needs, take the first option that fits:

1. **API Platform endpoint**: the default, for logic that answers within a request.
2. **Call-workflow need**: for long-running runs, approval-waiting runs, and background one-off runs the app
   starts and does not wait for (`waitSeconds: 0`, then poll the run).
3. **Direct action or tool**: a single operation where a workflow would be overkill, or tools for an app that runs
   its own LLM.
4. **Proxy**: last resort, for a raw API call no action covers. Inside a workflow, an API no component covers is a
   question for the person; see [An API no component covers](#an-api-no-component-covers).

Going past option 1 states why, in the reply to the user. An endpoint keeps the logic in a ByteChef workflow an admin
can see, change, disable and reuse; an action called from app code hard-wires it into the app.

Rows of a data table that the app only shows or changes need no endpoint: a table need reads and writes them directly,
and that needs no reason. As soon as there is logic, a check or a side effect, such as an email for each new row, it
belongs in a workflow behind an endpoint again.

| The app needs… | Build | App uses |
|---|---|---|
| Logic answering within a request | `apiPlatform/v1/newApiRequest` workflow → collection endpoint, an API collection need | `api.call` |
| A long or approval-waiting run | Call-workflow workflow, a workflow need | `workflows.execute` + poll |
| A one-off job it starts and doesn't wait for | Call-workflow workflow, a workflow need | `workflows.execute` with `waitSeconds: 0` + poll |
| Rows of a data table that the app shows or changes, without further logic | a table need | `tables.own.list`, `tables.all.list`, `insert`, `update`, `delete`, `summarize`, `options` |
| Periodic work | Schedule-triggered workflow writing to a data table + a table need, or an API endpoint reading it | `tables.all.list`, or `api.call` on the read endpoint |
| One operation, nothing else | a connection need | action |
| Its own local LLM calling tools | a connection need | tools |
| A raw API call no action covers | (none) | proxy |

Scheduled work runs on its own; the app never starts it. A background run is started by the app, once, on demand.

Every workflow is a file in the app's repository, which is the workflows' source of truth: a
[visual workflow](#visual-workflow-files), a JSON definition you write and apply with the CLI, or a
[code workflow](#code-workflows), a project written as code and deployed with the CLI. Write a code workflow when the
logic needs code or the person asks for code.

## Who does what

The CLI handles what touches the repository or a secret: the app, its needs and keys, the code workflow bundle, and
applying, exporting and publishing visual workflows (it keeps `project.json` and `.bytechef/applied.json`).
Everything else goes through the management MCP server, exactly as in the `bytechef-workflow-builder` skill: looking
up components and property options, `deployProject`, `saveWorkflowTestConnection`, `createAppApiCollection` and its
endpoint tools, and `updateAppApiCollectionVersion`.

That is one of two ways to build ByteChef workflows. This skill is the app loop: the repository holds the workflows
and the CLI writes their effect. Without the CLI, any MCP client builds workflows with the MCP write tools, and
ByteChef holds them (`bytechef-workflow-builder`). Never mix the two for one workflow: a file this repository applies
is changed in the file, never with `updateWorkflow`.

## One-time setup, by a person

- The CLI needs an automation API key created in DEVELOPMENT, stored in a profile with `bytechef configure`. The
  commands read the key from the profile; never pass `--token` on a command line yourself.
- The management MCP server signs in with OAuth2, so its calls run as that person; an admin API key is only for
  admins. The client sends the header `X-ENVIRONMENT: DEVELOPMENT` (see the **ByteChef Management MCP Setup** skill).
- Sign-in (OAuth) connections are created by a person in the ByteChef UI; Claude cannot create them.

## The app

<!-- transport: cli uses: configure, automation app create, automation app link, automation app list, automation app instance list, automation app status, automation connection list, automation data-table list, automation app key rotate, automation app needs set, automation app needs list, automation app commit set, automation app preview set, automation app confirm -->
Configure the CLI once with the DEVELOPMENT automation API key, then run the app commands in the app's directory.
The commands that change an app's draft, needs, commit or preview (`create`, `link`, `needs set`,
`commit set`, `preview set`, `key rotate --preview`), `needs list` and `automation connection list` refuse any
environment but DEVELOPMENT before sending a request; the server refuses the same changes there too. `list`,
`instance list` and `status` read in every environment.

```bash
bytechef configure --profile dev --host https://bytechef.example.com --token <AUTOMATION_API_KEY> \
  --environment DEVELOPMENT --workspace-id 1
bytechef automation app create --project Orders --name my-app --env-file .env.local --profile dev
bytechef automation app link --app-id 42 --profile dev
bytechef automation connection list --component-name hubspot --profile dev
bytechef automation app needs set --file needs.json --accept --profile dev
bytechef automation app preview set --connection crm=12 --api-collection orders=9 --profile dev
bytechef automation app status --profile dev
```

- `create` puts the app in the project `--project` names, by id or by name, and creates the project when no project in
  the workspace has that name (`bytechef automation project list` shows them; a number is always an id, and a name
  several projects have is refused with their ids). When `create` fails part way, its message names what was already
  created: go on from there instead of running it again. It prints the project's id and the matching
  `workflow apply --project-id <id>` command: use it for the first apply, so the workflows and the app are in one
  project. For code workflows deploy the project first, then run `app create --project <id>` with its id. A standalone
  app gets its preview, its DEVELOPMENT instance, and the preview's key: printed once, or with `--env-file .env.local`
  written there with `BYTECHEF_URL` (owner-only, other lines kept) and never printed. Always pass `--env-file`; never
  print or echo the key yourself.
- `link --app-id <id>` writes `.bytechef/app.json` (`id`, `instanceId` of the preview, no secret; commit it). It always
  links the preview, also after the project is deployed, unless `--project-deployment <id>` names a deployment. Later
  commands find the app through it, walking up from the current directory, or take `--app-id`.
  `bytechef automation app list` lists the workspace's apps.
- The preview is the app under `npm run dev`. It has no URL and no deployment settings: users sign in to it through
  `http://localhost:3000/auth/callback`, so keep the development server on port 3000.
- An app has its preview in DEVELOPMENT and one instance in every deployment of its project. The key, the
  filled needs and the sign-in mode belong to an instance; a deployment's instance also has a URL. `bytechef automation app instance list --app-id 42` lists
  the instances in the profile's environment; commands that address a deployment's instance take
  `--project-deployment <id>`, and `--app-id <id>` too outside DEVELOPMENT, since the linked directory names the app in
  DEVELOPMENT only.
- `key rotate --preview` rotates the preview's key, in DEVELOPMENT; `key rotate --app-id <id> --project-deployment <id>`
  rotates the key of the app in that deployment, in its environment. Both print the new key once unless `--env-file`
  names the file to write it to.

**The app's needs.** The needs are what the app's code calls, each under the key the code uses: `workflows`,
`connections`, `apiCollections` and `tables`, or for an app that runs in ByteChef only `workflows` and `tables`. They
live on the app's draft and ship with the project's next version.

- `bytechef automation app needs set --file needs.json` replaces the draft's needs with the file's (`-` reads standard
  input). A workflow need holds `projectUuid` and `workflowUuid`, both listed by `listAppCallableWorkflows`; an API
  collection need holds the collection's `name` and its `endpoints` by name, and an empty list allows none. For example:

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
    }
  }
  ```

- `agents` in the needs names AI agents that exist, by `projectUuid` and `workflowUuid`, both listed by `listAppAgents`.
  Everyone who can open the app can use the agent's tools through it, so add one only when the user asks for it. An app
  that ByteChef runs shows a chat with an agent, one at a time, when its source has `<Chat agent="helper" />` from
  `@bytechef/app`, where `helper` is the agent's key in the needs. A standalone app shows its own chat with
  `useAgentChat` from `@bytechef/app/chat`; an app made with `create-bytechef-app` has a finished one, and its
  `AGENTS.md` says how to switch it on. Both chats ask for approvals and show questions of the agent. A file without
  `agents` keeps them and the command names them; an empty `agents` object removes them.
- A table need names the data table, the columns the app may read with their types, the operations (`READ`, `CREATE`,
  `UPDATE`, `DELETE`) and the columns it may write. For example, requests that each belong to the person who made them:

  ```json
  {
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

  - **Rows that belong to a person get an `ownerColumn`,** a `STRING` or `NUMBER` column that is listed in
    `columns` but not in `writableColumns`. ByteChef writes the signed-in person's id into it and shows each person only their own rows. The
    code then calls `tables.own`. Leave `ownerColumn` out only for rows that are the same for everybody, and call
    `tables.all`. ByteChef refuses the call that does not fit the need.
  - `tables.own` needs a signed-in person, so it does not work in an app whose sign-in mode is `NONE`.
  - **Ask before you pass `--accept` for a table without an `ownerColumn`.** In an app on its own host, whoever the app
    lets in can see its rows when the need allows `READ`, and add, change or delete them when it allows `CREATE`,
    `UPDATE` or `DELETE`. With sign-in mode `NONE` or `OPTIONAL` that can be anyone who reaches the app. Say this to the
    person with the name of the table and the operations, ask whether that is meant, and wait for the answer.
  - Call `tables` only from the app's server code, never from the browser, and never put the app key under a `VITE_`
    variable. Your server functions decide who may call: one that lists rows is open to everyone who can reach the app
    unless it checks `context.user`.
  - All visitors without a sign-in share one limit of calls per minute. Keep the rows a public page shows for a while in
    the app's server instead of asking ByteChef for each visitor.
- **Adding an owner column to a table the app already uses.** Change the code from `all` to `own` in the same commit as
  the need. Without a deployment connection, the calls for that table stop between the new code and the new version. To
  avoid the gap, add a second key for the same table with the `ownerColumn`, move the deployment to that version first,
  then release the code that calls the new key with `own`, and remove the old key in a later version. The old key must
  not write the owner column, and it still opens all rows until the version without it is live. Rows written before have
  no owner, so nobody sees them through `own` until somebody fills the column. Tell the person.
- A table need lists a link to another data table in `columns` as `LINK` and in `links`, with the columns of the linked
  table the app may show and the text column it shows as the name:

  ```json
  {
    "tables": {
      "requests": {
        "tableName": "requests",
        "columns": {"item": "STRING", "customer": "LINK"},
        "operations": ["READ", "CREATE"],
        "writableColumns": ["item", "customer"],
        "links": {
          "customer": {"tableName": "customers", "columns": {"name": "STRING"}, "labelColumn": "name"}
        }
      }
    }
  }
  ```

  A link in `writableColumns` lets everyone who can use the app search and read these columns of every row of the linked
  table, also when the need has an `ownerColumn`. Tell the person before you pass `--accept`.
- A table need lists a column that holds files in `columns` as `FILE`, and also in `writableColumns` when people add
  files. A `FILE` column can't be the `ownerColumn`, a server-set value or a column of a linked table. An app that
  ByteChef runs uses the blocks `FileInput`, `Picture` and `FileButton` for them. An app on its own host that was made
  from the template has parts with the same names. Follow the recipe "Files of a row" in the app's `AGENTS.md`: it opens
  only the columns you list, and you decide for each one who may open its files. Never open a column to everybody only to
  make an error go away.

  ```json
  {
    "tables": {
      "requests": {
        "tableName": "requests",
        "columns": {"title": "STRING", "photo": "FILE", "owner": "STRING"},
        "operations": ["READ", "CREATE"],
        "ownerColumn": "owner",
        "writableColumns": ["title", "photo"]
      }
    }
  }
  ```

  - Without the template, call `uploadFile` and `getFile` of `tables.own` or `tables.all` in the SDK. Without the SDK, call
    `POST /api/app/v1/tables/{key}/uploads?rows=OWN&column=photo` (the file as `application/octet-stream`, its name
    percent-encoded in `X-ByteChef-File-Name`) and `POST /api/app/v1/tables/{key}/files?rows=OWN` (JSON with `rowId`,
    `column` and, when the app only shows the file, `"purpose": "SHOW"`) from the app's server, with
    `Authorization: Bearer <app key>` and the person's token in `X-ByteChef-User-Token`. `rows` is `OWN` for a need with an
    `ownerColumn`, else `ALL`.
  - An upload always needs a signed-in person and gives an `uploadId`. An insert or an update takes the file with
    `{"photo": {"uploadId": "..."}}`; `null` in an update removes it. By default a file has up to 10 MB, and on Vercel an app
    made from the template takes up to 4 MB.
  - A route of your own checks who may see the row before it gives out its file, and copies these four headers of
    ByteChef's answer unchanged: `Content-Type`, `Content-Disposition`, `X-Content-Type-Options` and
    `Content-Security-Policy`. Never use `inline` in `Content-Disposition`. An uploaded file can be a web page with a
    script, and without these headers it runs as a page of the app.
  - Show a file inside a page, for example in an `<img>`, only when `isPicture` in the row or in the upload's answer is
    `true`. Never decide by `type`: it can come from the file's name. Offer every other file as a download.
  - Never open a file from a `blob:` or `data:` URL in a tab or a frame: it runs as a page of the app, without those
    headers. Save it with a download link.
  - `FileInput` removes the place where a JPEG, PNG or WebP photo was taken. Videos and other files keep it, and so does
    every file that an app's own code sends to ByteChef. Tell the person, and remove it before the upload when others
    should not see it.
  - Both answer 429 with `Retry-After` over their limits. All visitors without a sign-in share one limit for reads, 4 at
    once and 600 per minute. Keep copies of the pictures of a public page on the app's server.
  - Files are not checked for viruses, and whoever may see a row may open its file. Tell the person before you pass
    `--accept`.
- `--connection crm=hubspot:1` declares a connection need without a file. It names no actions and tools, so it allows no
  call until a file names them. A connection need names its component,
  connection version, the actions for the app's code (`actionNames`), the tools for the app's own AI (`toolNames`)
  and, rarely, the proxy (`proxyEnabled`, `proxyAllowedMethods`). `needs list` shows the draft, whether its needs
  are accepted and its commit.
- The needs stay unaccepted until someone who may manage apps accepts them: `--accept` on `needs set`, or a person
  in ByteChef. `preview set` fills accepted needs only. The project's next version leaves out an app that was never
  accepted, and an app that changed since it was accepted stops the publish. Show the person the needs and pass `--accept` once they agreed.
- `bytechef automation app preview set` fills the needs for the preview, by key: `--table requests=<data table id>`
  (`bytechef automation data-table list` shows the ids; filling a table of an app on its own host needs
  `DATA_TABLE_VIEW`, and `DATA_TABLE_EDIT` when the need writes),
  `--connection crm=<connection id>`, `--api-collection orders=<collection id>` and `--deployment
  onboard=<project deployment id>` for a workflow of another project. Workflows of the app's own project need no
  choice; `--workflow-deployment <project deployment id>` names the deployment the preview runs them in. What
  you do not pass stays as it is. `--sign-in NONE`, `OPTIONAL` or `REQUIRED` sets the preview's sign-in mode; pass `NONE` only when the person asked for an app without
  sign-in.
- `bytechef automation app commit set --sha <full sha> --ref main` sets the commit the next version ships with. Accept
  the needs first: a commit set before that waits in the draft. A release on Vercel needs the ref.
- In a project deployment, a person confirms the needs for the deployed version, in ByteChef or with
  `bytechef automation app confirm --app-id <id> --project-deployment <id> --version <project version>` and the same
  `--table`, `--connection`, `--api-collection` and `--deployment` options as `preview set`. Then a person switches the
  app on, on the **Apps** tab of the deployment; no command does that. Both stay their decision outside DEVELOPMENT.
- Then `npm run -s bytechef:status` in the app shows the endpoints, connections, actions, tools and workflows it may
  call. It does not list data tables: `bytechef automation app status` shows those, whether each is filled, and a
  warning for each one that visitors can reach or that needs sign-in while it is off. Pass these warnings on to the
  person. `not checked` (in JSON `"checked": false`) means that your key may not see the data tables, so nobody knows
  whether that table still exists.
<!-- /transport -->

## Publishing and releases

<!-- transport: cli uses: automation project publish, automation app release record, automation app release list, automation app release retry, automation app release cancel, automation app instance update, automation app instance deployment-settings set, automation app instance deployment-settings get, automation app instance deployment-settings clear -->
A version of the app is written when its project is published, with the commit set on the draft; there is no command
that creates one. `bytechef automation project publish` takes `--app-commit <full sha>` and `--app-ref <branch>` to set it in the same run.

An app that was never accepted is left out of the version, and the command names it. Publishing stops when an app
changed since it was accepted, or when an app needs a workflow or an agent the version does not have. `--allow-outdated-content` and `--allow-missing-workflows` read the project's publish review,
print each app affected and acknowledge exactly those apps; pass them only when the person agreed. With
`--allow-outdated-content` the version gets the app as it was last accepted: the changes made since are left out.
An app whose source the AI Hub assistant wrote and nobody has read (`SOURCE_UNREAD`) also stops the publish, and no option
acknowledges it: ask the person to read the source and publish the project in ByteChef.
`--app-commit` works in DEVELOPMENT only, for an app of the project being published. The commit stays set when the
publish is refused afterwards.

When the project's deployment moves to a version, each app that is switched on there is released: ByteChef starts the
app's host for the version's commit, unless that commit is already online, or CI records the release itself. An app that
runs in ByteChef has no releases. The release commands work in every environment and write no file.

- `bytechef automation app release record --commit <sha> [--url https://my-app.example.com]` records that the app was
  released to an instance and makes it the current one.
- `bytechef automation app release list [--limit <n>]` shows an instance's releases, newest first (1 to 200, default
  50). `release retry` releases the deployed version again on the connected host, and
  `release cancel [--release-id <id>]` cancels the one in progress.

In CI, and in every environment but DEVELOPMENT, `.bytechef/app.json` does not name the app: pass `--app-id` and
`--project-deployment`. Recording needs `APP_DEPLOY` in the
environment.

**Deployment settings.**

The hosting target of the instance says how ByteChef reaches the host: `VERCEL` through Vercel, `SELF_HOSTED` through
a deploy hook on your own server. A new app in a deployment starts with `SELF_HOSTED`. A person changes it in ByteChef,
with **Edit** in the app's panel on the deployment's **Apps** tab; no command does. Changing it clears the settings, so
set it first. The settings belong to the app in a project deployment, never to the preview: pass
`--app-id <id> --project-deployment <id>`. `instance deployment-settings set`, `get` and `clear` work in every
environment, but outside DEVELOPMENT they are a person's decision. `bytechef automation app instance update --app-id
<id> --project-deployment <id> --url <url>` sets where that deployed app runs.

- Vercel: `bytechef automation app instance deployment-settings set --app-id <id> --project-deployment <id>
  --connection-id <vercel connection> --setting
  projectId=<id or name> --setting repository=<owner/name> [--setting teamId=<id>] [--setting target=preview]`. The
  repository is on GitHub. A PRODUCTION instance deploys to production unless `target=preview`; any other environment
  always deploys a preview.
- Self-hosted: `--connection-id <HTTP Client connection with the agent's token> --setting
  deployUrl=https://deploy.example.com/ [--setting statusUrl=<url with {id}>] [--setting cancelUrl=<url with {id}>]`.
  `https` is required outside DEVELOPMENT, and the status and cancel URLs must share the deploy URL's origin. The app
  template carries a reference deploy agent for one server (`npm run deploy-agent`, described in its `AGENTS.md`).

Settings are plain values, not secrets: the token lives in the connection. They cannot be changed while a release is
in progress.
<!-- /transport -->

## Signing users in

An app made from the template already signs users in; there is no sign-in code to write. Who may open the app is the
instance's sign-in mode (`userAuthMode` in `bytechef automation app status` and `npm run -s bytechef:status`).

- Sign-in needs the OAuth2 authorization server on (`bytechef.oauth2.authorization-server.enabled`) and the
  address of the app. The preview accepts `http://localhost:3000/auth/callback`, the address of `npm run dev`, and
  needs no setup. The callback of a deployed app is `<instance url>/auth/callback`, so its URL must be set, with
  `instance update --url` or in ByteChef; until then its `/auth/login` answers 503 saying the URL is missing.
- `src/start.ts` registers `bytechefRequestMiddleware` (through `requestMiddleware` in `src/server/bytechef.ts`), and
  `src/routes/auth/` holds the login, callback and logout routes. Do not remove or replace that registration, do not
  read the session cookie yourself, and never pass a token or the whole user to the browser.
- The signed-in user is `context.user` on the server, undefined when no one is signed in. Read it in a server function
  and return only what the page shows, such as a display name.
- Sign-out is a POST to `/auth/logout`. It clears the app's own session only; the user's tokens in ByteChef stay valid
  until they expire.
- Two server-only environment variables belong to sign-in. `BYTECHEF_SESSION_SECRET` seals the session cookie: the
  scaffolder generates it into `.env.local`, and every deployment needs its own value. `APP_URL` is the app's public
  URL, needed behind a reverse proxy. The CLI writes neither.
- An instance's configuration is visible to everyone who can view the instance. It must not hold secrets.

## Visual workflow files

A visual workflow is a JSON definition in `bytechef/workflows/<project>/<workflow>.json`, one directory per project
(the directory name becomes the project's name when apply creates the project), with
`bytechef/workflows/<project>/project.json` beside the definitions. Commit both. `.bytechef/applied.json`, at the
repository root (the nearest directory holding `.git`), is this checkout's apply state and is git-ignored; the
template's `.gitignore` already leaves it out, and the CLI warns when it is not ignored.

```json
// bytechef/workflows/<project>/project.json (committed)
{"bytechefUrl": "http://localhost:8080", "environment": "DEVELOPMENT", "projectId": 12,
 "workflows": {"orders.json": {"workflowUuid": "1f0c...", "kind": "API_ENDPOINT"}}}
// .bytechef/applied.json (git-ignored)
{"workflows": {"1f0c...": {"version": 4, "workflowId": "9a3e..."}}}
```

**Writing the file.** The definition format and discovery are those of the `bytechef-workflow-builder` skill: read
`getWorkflowBuildInstructions`, and look up every component, action, trigger and property option over the MCP server
(`searchComponents`, `getActionDefinition`, `searchTriggers`, `getTriggerDefinition`, `lookupPropertyOptions`).
Never guess a name. The definition's `label` is the workflow's name in ByteChef. Before the first apply, write only
the `kind` of each file into `project.json` (`API_ENDPOINT`, `SCHEDULED` or `APP_CALLABLE`; leave it out for a
workflow without one); the CLI writes `bytechefUrl`, `environment`, `projectId` and each `workflowUuid` itself, and
nothing else edits them, except as a command's message says. `applied.json` is the CLI's alone.

<!-- transport: cli uses: automation workflow apply, automation workflow export, automation project publish -->
The loop for a visual workflow replaces the workflow builder's save and publish steps; everything else stays MCP:

1. Edit the file.
2. Apply it: `bytechef automation workflow apply bytechef/workflows/<project>` applies every workflow file of the
   directory to its DEVELOPMENT DRAFT, and `--file <name>.json` applies one. The first apply takes
   `--project-id <id>`, the project `app create` printed: it checks that the workspace has the project and records the
   id in `project.json`. Without it the apply creates a new project, needs `--workspace-id <id>`, and refuses a name
   the workspace already has. Each workflow is created the first time with its label alone, its uuid
   written into `project.json`, then its definition applied with the same checks as every later apply. A later apply
   sends the DRAFT id and version recorded in `applied.json` and records the ones it gets back.
3. Read the exit code:
   - `0`: applied. Warnings, such as a missing connection, are printed after a successful apply.
   - `1` ending in `Not applied (refused, fix and apply again: <files>)`: the definition was refused, by the CLI
     (not JSON, an unknown `kind`) or by ByteChef (a 422 with the problems listed: validation errors, a kind problem,
     a component the app may not use). Fix the file yourself from the printed problems and apply again. There is no
     separate validate step.
   - `2`: a human must decide. Stop and ask, quoting the printed line, which names the flag or command that continues.
     The causes: a first apply without `--project-id` or `--workspace-id` (use the app's project, or ask which
     workspace); a project of the same name in the workspace (the line names its id); a `--project-id` that is not the
     one `project.json` holds, or that is a code project; a leftover workflow with the same label
     that `project.json` does not list (an earlier failed attempt); a uuid ByteChef no longer has; a fresh clone (this
     checkout never applied or exported an existing workflow, so applying would replace the ByteChef version); a version
     conflict (the workflow changed in ByteChef since this checkout last applied it, or the project was published
     since); any other refusal of the save (a 409, such as a workflow that is not the project's DRAFT); an
     authentication failure; a profile mismatch (`project.json` holds ids of another host or environment, or the profile
     is not DEVELOPMENT). The workflow and publish commands exit 2 on a non-DEVELOPMENT profile, while the app commands
     exit 1 on the same mistake.
   - Exit 1 after a server error (the CLI prints `Request failed (HTTP <status>)`, for example a 5xx) or any other
     non-zero exit code (`3` is `Not found (HTTP 404)`): stop and tell the human, and do not edit the file.
4. Publish: `bytechef automation project publish bytechef/workflows/<project>` (`--description <text>` describes the
   version). It prints the new project version and each workflow's new DRAFT, and records their ids and versions in
   `applied.json`. It publishes nothing (exit 2) while a workflow changed in ByteChef, or the project was published,
   since this checkout applied or exported it.
5. Deploy over the MCP server with that version, per kind: `deployProject` for a scheduled or Call-workflow workflow,
   `updateAppApiCollectionVersion` (or a new collection) for endpoints.

The flags a human's answer may call for, each acting on one file:

- `--create-new` creates the workflow anyway: beside a leftover, or again when ByteChef no longer has it.
- `--replace` overwrites the ByteChef version, discarding the edits made there to that workflow; it also overrides a
  version conflict.
- Both need `--file <name>.json` when the directory holds more than one workflow file; the CLI refuses otherwise.
- `bytechef automation workflow export bytechef/workflows/<project> --file <name>.json` goes the other way: it writes
  the ByteChef version into the file and records its version. It refuses (exit 2) to overwrite a file that differs
  from that version unless `--overwrite` is passed. Export only on the human's word. It is also how a workflow
  someone built in ByteChef reaches the repository, for example one built with `buildWorkflow`, which is for people
  without a coding agent.

A deleted file is never applied as a deletion: apply prints a notice, and the workflow in ByteChef stays until the
person decides; never delete it there yourself. Two applies at once in one repository race on `applied.json`, and
the last one to write it wins. That fails safe: a version the file lost makes a later apply report a version conflict
instead of overwriting.
<!-- /transport -->

Test connections, API collections and endpoints stay the MCP steps of the `bytechef-workflow-builder` skill and the
sections below. `saveWorkflowTestConnection` takes the DRAFT's workflow id: `listWorkflows` lists it as `id` next to
each `workflow_uuid`, and `project publish` prints each new DRAFT.

## API endpoints, the default

An app's code calls ByteChef through API Platform endpoints first; a Call-workflow need, a direct action or tool,
or the proxy only when an endpoint does not fit, and the reason is stated. An endpoint's workflow is triggered by
`apiPlatform/v1/newApiRequest` and ends in `apiPlatform/v1/responseToAPIRequest`. The app calls it with
`api.call({method, path: 'v{collectionVersion}/{contextPath}/{endpointPath}'})`. The app tools run in DEVELOPMENT
only.

1. Write each endpoint workflow as a file with `"kind": "API_ENDPOINT"` in `project.json`, apply the directory and
   publish it, as in [Visual workflow files](#visual-workflow-files). Publish prints the project version.
2. Create the collection with `createAppApiCollection` (`projectId` from `project.json`, `projectVersion` = the
   published version, `name`, `contextPath`), once per app area.
   - `deployed`: the collection is enabled; the result carries `apiCollectionId`.
   - `arming failed`: the collection is saved but disabled. Do not create it again: keep creating its endpoints, and
     tell the user that a person holding `DEPLOYMENT_EDIT` must enable it. Calls to its endpoints answer 409 until
     then.
3. Add each endpoint with `createAppApiEndpoint` (`apiCollectionId`, `name`, `httpMethod`, `path`, the `workflowUuid`
   from `project.json`).
   - `deployed`: the endpoint is live. Its `url` is `/api/app/v1/api/v{n}/{contextPath}/{path}`; the app passes the
     part after `/api/app/v1/api/` as `api.call`'s `path`.
   - `unresolved`: nothing was created. Pick from the listed candidates (`listAppConnections` shows every connection
     with `usable`) and call again with `connections: [{workflowNodeName, key, connectionId}]`.
   - `arming failed`: the endpoint is saved but disabled. Do not call `createAppApiEndpoint` again for it; tell the
     user that a person holding `API_PLATFORM_EDIT` on the endpoint and `DEPLOYMENT_EDIT` on the collection's
     deployment must enable it.
4. Declare the collection as an API collection need of the app under the key its code uses, with the names of the
   endpoints the app calls: `"apiCollections": {"orders": {"name": "Orders", "endpoints": ["listOrders"]}}`. The app can
   list and call only the endpoints the accepted need names; an empty list allows none. Fill it for the preview with `preview set --api-collection <key>=<apiCollectionId>` ([The app's needs](#the-app)).

To change endpoint logic: edit the file → `workflow apply` → `project publish` → `updateAppApiCollectionVersion`
(`apiCollectionId`, the new `projectVersion`). It keeps the collection version and the endpoints, refuses when an
endpoint's workflow is missing from the new version unless `removeMissingEndpoints: true`, and reports
`removedEndpointNames`, `disabledEndpointNames`, `missingConnections` and `missingInputs`; resolve what disabled an
endpoint before relying on it. The app's need stays filled. New endpoints in the new version are added with
`createAppApiEndpoint` and named in the need, which is then accepted again. `listAppApiCollections` lists the collections with their endpoints (method, path,
`workflowUuid`, `enabled`, `url`).

## Scheduled work

Periodic work runs on a schedule trigger and writes its results to a ByteChef data table. The app reads them through a
table need with `READ` alone, or through an API endpoint whose workflow queries that table when the results need logic
first. The app never starts a scheduled workflow.

1. Create the table with `createAppDataTable` (`baseName` in snake_case, `columns: [{name, type}]`; types `STRING`,
   `NUMBER`, `INTEGER`, `DATE`, `DATE_TIME`, `BOOLEAN`, `FILE`). It refuses a `baseName` that already exists; on
   a re-run, reuse that table. Only an app can add files to a `FILE` column, a workflow cannot.
2. Write the scheduled workflow as a file with `"kind": "SCHEDULED"`: a schedule trigger, then
   `dataTable/v1/createRecords` or `dataTable/v1/updateRecord` with `table` = the `baseName`.
3. With a table need, declare and fill it ([The app's needs](#the-app)) and skip step 6. With an endpoint, write the read
   workflow as a file with `"kind": "API_ENDPOINT"`, reading with `dataTable/v1/findRecords`.
4. Apply the directory and publish it.
5. Deploy with `deployProject`, passing the scheduled workflow's `workflowUuid` in `enabledWorkflows`, so only the
   schedule you meant starts. `deployProject` does not touch API endpoint workflows; they run on the collection's own
   deployment.
6. For an endpoint, create the collection with `createAppApiCollection` (or reuse the app's collection) and the read endpoint with
   `createAppApiEndpoint`, then declare and fill the collection need as in the API endpoint steps. On `arming failed` do not
   create it again; a person must enable it, as in the API endpoint steps.

To change a scheduled workflow: edit the file → `workflow apply` → `project publish` → `deployProject` with the
scheduled workflow's uuid still in `enabledWorkflows`. A changed read workflow follows the endpoint change loop
(`updateAppApiCollectionVersion`).

Schedules are enabled only in DEVELOPMENT by this loop; staging and production stay a person's decision.

## Long-running, approval and background runs

Use a Call-workflow need when an API endpoint does not fit: a run that takes long, waits for an approval, or runs in
the background, started by the app, which does not wait (`workflows.execute(key, input, {waitSeconds: 0})` answers at
once with a `runId`; the app polls `workflows.getRun`). A result that is large or must outlive run retention is also
written to a data table and read through a table need or an API endpoint. An app calls a ByteChef workflow only when the workflow is
app-callable: its trigger is the Call-workflow trigger (`workflow/v1/newWorkflowCall`) with an `inputSchema` (a string
holding a JSON Schema) describing every value the app sends. A final `workflow/v1/responseToWorkflowCall` task with an
`outputSchema` (also a string holding a JSON Schema) describes what the app gets back; without it the app receives
the job outputs. The app tools refuse any `environment` but DEVELOPMENT.

1. Write each workflow as a file with `"kind": "APP_CALLABLE"`; apply checks the app-callable rules and names what is
   missing.
2. Apply the directory and publish it. `deployProject` refuses a project with unpublished changes.
3. Deploy with `deployProject`. It keeps one DEVELOPMENT deployment per project, picks a connection for each slot
   when exactly one usable candidate exists and otherwise lists the candidates (pass them in `connections`;
   `listAppConnections` shows every connection with `usable` and `aiProvider`), and enables the app-callable workflows.
   Its result gives the `projectDeploymentId` and each workflow's `workflowUuid`.
4. Declare a workflow need of the app under the key the app's code passes to `workflows.execute` (the workflow's
   `projectUuid`, `workflowUuid` and optional schemas), and choose the deployment that runs it for the preview:
   `preview set --workflow-deployment <projectDeploymentId>` for a workflow of the app's own project, or
   `preview set --deployment <key>=<projectDeploymentId>` for one of another project ([The app's needs](#the-app)).
5. To change a workflow: edit the file → `workflow apply` → `project publish` → `deployProject`. The app's need
   stays filled. `listAppCallableWorkflows` lists what is deployed and callable.

## Code workflows

A code workflow is an automation project written as a file and deployed as a whole. Write one when the logic needs
code or the person asks for code: in TypeScript, the app's language, or in Python when the person asks. Before
writing it, read the **ByteChef Code Workflow Builder** skill: its file contract, its "Component tasks" section and its
"Reading the trigger and the call input" section.

**The file.** `bytechef/workflows/<project>.ts` (or `.py`), committed with the app. One project per file.

- TypeScript: the file is a bare `({ ... })` expression. Never `import` or `export` anything: either one makes the
  file a module, and an `export` in the deployed file makes deploy answer HTTP 400 with a `SyntaxError`.
- Compile it before every deploy with `npm run build:workflows` (`tsc -p bytechef/workflows`), which writes
  `bytechef/workflows/dist/<project>.js`. Deploy that `.js`, never the `.ts`: the server runs JavaScript. An app
  without the script gets the template's `bytechef/workflows/tsconfig.json` and the script. The config doesn't
  require types on `input` and `context`, because `@bytechef/workflow-api` is not published; once it is installed
  from a ByteChef checkout, add `/// <reference types="@bytechef/workflow-api" />` and end the object in
  `satisfies ByteChef.ProjectDefinition`.
- Python: the definition is a `dict`, with the variable alone on the last line.
- Every workflow has a `label`, unique in the project; the lookup below finds workflows by it.

**Per kind.**

- An endpoint workflow has the `apiPlatform/v1/newApiRequest` trigger and ends in an
  `apiPlatform/v1/responseToAPIRequest` component task. Nothing checks for that task: without it the endpoint
  answers 200 with an empty body, so never leave it out.
- A scheduled workflow has a schedule trigger. Read its parameters with `getTriggerDefinition`: deploy does not check
  trigger or action parameters. `dataTable/v1/createRecords` takes `records: {values: [...]}`, a list of column
  maps, although its definition shows `records` as an open object.
- A Call-workflow workflow has the `workflow/v1/newWorkflowCall` trigger, with `inputSchema` as a string. The run's
  result is the workflow's `outputs` (`[{name, value: "${task}"}]`); without them it is `{}`.

A code project is a project deployed from a file with `bytechef automation project deploy`, and it is a project of its
own. An app that ships with a code project is created after the first deploy, with
`bytechef automation app create --project <id>`: a project `app create` made is not a code project, and the deploy
refuses it. Before its first deploy, run `listProjects` and pick a project `name` no other project in the workspace
uses. Deploy matches that name case-insensitively. When the match is a visual project, one not deployed from a file,
deploy refuses it with a name clash and writes nothing: pick another name and deploy again. On a later deploy of the
same file, `listProjects` shows the project under that name: that match is this file's own project, so keep the name.
Afterwards that `name`, and each workflow's `name`, stay fixed. A renamed workflow gets a new uuid, which breaks the
endpoint or need that points at it.

<!-- transport: cli uses: automation project deploy -->
Deploy the file in DEVELOPMENT. Each deploy publishes a new version of the project:

```bash
npm run build:workflows
bytechef automation project deploy --project-file bytechef/workflows/dist/orders.js --profile dev
```

- For an app in this project, pass `--app-commit <full sha> --app-ref <branch>` once the app's needs are accepted: the version the deploy
  publishes then ships the app with that commit. The app must be in the project the file defines.
- A deploy error that names a task: fix the file and deploy again.
- `401`: the profile's key is not an automation API key created in DEVELOPMENT. `403`: its user may not create or
  publish projects in the workspace. Stop and ask a person in both cases.
<!-- /transport -->

After a deploy, find the ids:

1. `listProjects` (pass `workspaceId`): the project `id`, matching its `name`.
2. `getProject`: the highest entry of `versions` whose `status` is `PUBLISHED`. That is the project version.
3. `listWorkflows`: each workflow's `workflow_uuid`, matching `name`, which carries the workflow's label. Its `version`
   field is not the project version.

Then declare the needs with these ids, in place of `workflow apply` and `project publish`:

- **An endpoint**: create a collection for this project with `createAppApiCollection` and its own `contextPath`; a
  collection serves only one project, so never add a code workflow to the visual project's collection. Then add the
  endpoint with `createAppApiEndpoint` and declare and fill the collection need. An `unresolved` or `arming failed`
  result is handled as in the API endpoint steps.
- **A schedule**: `deployProject` with the scheduled workflow's uuid in `enabledWorkflows`.
- **A Call-workflow run**: `deployProject`, then declare and fill the workflow need.

To change a code workflow: edit the file, deploy again, and take the new `PUBLISHED` version from `getProject`. Then run
`updateAppApiCollectionVersion` for an endpoint, or `deployProject` for a schedule or a Call-workflow run. If
`updateAppApiCollectionVersion` refuses because an endpoint's workflow is missing, a workflow `name` changed: restore it
in the file and deploy again. Never pass `removeMissingEndpoints` to get past that refusal, since it deletes the
endpoint the app calls. Never change a code project with a workflow tool (`updateWorkflow`, `createProjectWorkflow`,
`deleteWorkflow`, `updateScriptComponentCode` or `publishProject`), or with `workflow apply` and `project publish`,
even when a `deployProject` result suggests `draftWorkflowId`. The next deploy overwrites or publishes that edit, so
the file is the only source.

## An API no component covers

When a workflow needs an API no ByteChef component covers, never pick the way alone, even if the person said earlier
to just proceed. Name the API and ask which they want:

- **The HTTP Client component** inside this workflow. The call stays in this one workflow.
- **A custom component**, written in JavaScript (Python on request). Every workflow on the instance can see and reuse
  it. Publishing it needs an admin API key, which the app's automation profile does not hold: a person creates a
  second CLI profile with one.

Wait for the answer. On "custom component", build it with the **ByteChef Custom Component Builder** skill, then call
its action from a component task or from `context.component` in a `perform`.
