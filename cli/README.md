# ByteChef CLI

A command-line interface for ByteChef. It scaffolds custom components locally and calls the
ByteChef **public REST API** for automation resources.

## Configure a profile

```bash
bytechef configure --host https://app.bytechef.io --token-file - \
  --environment PRODUCTION --workspace-id 1 < token.txt
```

`--token-file` reads the API token from a file, or from standard input when it is `-`, so the token stays out of the
shell history and the process list. `--token <public-api-token>` also works. Pass exactly one of the two. A byte order
mark and surrounding whitespace are dropped from the token; a token, host or profile name that still holds whitespace
or a control character (such as a line break) exits 1, and the message never shows the token.

`--host` must be an absolute `http` or `https` URL, such as `https://app.bytechef.io`; a host without a scheme
(`app.bytechef.io`) or an empty one exits 4.

Credentials are stored in `~/.bytechef/config` (INI format, file mode `600`), one section per named
profile. Select a profile with `--profile <name>` (defaults to `default`). A `--profile` that is not in the file exits
4 and lists the profiles that are; it never falls back to `default`. `configure` replaces the file in one step, so a
failed write leaves the previous file as it was. Trailing slashes are dropped from the host.

Every value can be overridden per command, in this precedence:

1. per-command flag (`--host`, `--token`, `--environment`, `--workspace-id`)
2. environment variable (`BYTECHEF_HOST`, `BYTECHEF_TOKEN`, `BYTECHEF_ENVIRONMENT`,
   `BYTECHEF_WORKSPACE_ID`)
3. the selected profile in `~/.bytechef/config`

An empty or blank flag or environment variable counts as unset, so the next source in the list is used. An unknown
environment, a workspace id that is not a number, a host that is not an absolute `http` or `https` URL, or a config
file that cannot be read exits 4. `configure` also exits 4 when another profile in the file is invalid, and names the
file; fix or remove that profile first.

## Command-line syntax

An option takes its value as the next word or after `=`: `--name orders` and `--name=orders` are the same. A value
that starts with `-`, such as `--description -draft` or a token that begins with a dash, must use the `=` form
(`--description=-draft`, `--token=-abc`): as a separate word it is read as the next option, and the command exits 1
with `requires a value`. A lone `-` for standard input works in both forms. Quote a value that holds spaces in your
shell as usual.

A mistyped command or sub-command exits 1 with `Unknown command '<words>'. Run 'bytechef help'.`, and an option the
command does not have exits 1 with `Unknown option '--name' for '<command>'.`; neither message shows option values.
`bytechef <group>`, such as `bytechef automation project`, lists the commands of the group. Script files
(`bytechef @commands.txt`) are not supported and exit 1.

## Automation commands

```bash
# List workflow executions (uses the profile's workspace-id unless overridden)
# Filters: --status --project-id --project-deployment-id --workflow-id --start-date --end-date --page
# --start-date matches executions that started on that calendar date, --end-date those that ended on it
bytechef automation execution list --status COMPLETED --start-date 2026-01-01T00:00:00Z --output table

# Fetch a single execution with full inputs/outputs/task detail
bytechef automation execution get --id 42

# Write a project skeleton to start from: my-project.js, my-project.py, or a Java Gradle project in my-project/
bytechef automation project init --name my-project --js --output-path .

# Deploy a code-based project archive
bytechef automation project deploy --workspace-id 1 --project-file ./project.zip

# Deploy and make the published version live in the environment
bytechef automation project deploy --workspace-id 1 --project-file ./project.zip --enable true

# Pull a project from its git repository
bytechef automation project pull --id 5

# List, read and delete projects; get shows the versions and the workflows of the draft version
bytechef automation project list --workspace-id 1 --output table
bytechef automation project get --id 5
bytechef automation project delete --id 5

# Deploy a published project version to the API key's environment
bytechef automation project-deployment create --project-id 5 --project-version 2 --workflows-file ./workflows.json --enable
bytechef automation project-deployment list --project-id 5 --output table
bytechef automation project-deployment get --id 7
bytechef automation project-deployment update-version --id 7 --project-version 3
bytechef automation project-deployment enable|disable|delete --id 7

# List and delete the workflows of a project's draft version
bytechef automation workflow list --project-id 5 --output table
bytechef automation workflow delete --id <workflow-id>

# Run a deployed workflow; prints the execution id
bytechef automation workflow run --project-deployment-id 7 --workflow-id <workflow-id>

# Create a connection; the parameters come from a file or from standard input
bytechef automation connection create --name Store --component-name shopify --parameters-file ./parameters.json
bytechef automation connection delete --id 12
```

`--workflows-file` is a JSON list that configures the workflows of a deployment:

```json
[
  {
    "workflowUuid": "<uuid from project get>",
    "inputs": {"limit": 5},
    "connections": [{"connectionId": 12, "workflowNodeName": "crm_1", "workflowConnectionKey": "hubspot"}]
  }
]
```

A workflow that still needs an input or a connection stays disabled in the deployment. `--workflows-file` and
`--parameters-file` accept `-` for standard input, so connection credentials never have to be typed on the command
line or written to disk. Connections that need a sign-in in the browser have to be created in ByteChef. A file with a
field the API does not know, or a value of the wrong type, exits 1 and names the field (such as `[0].workflowUid`),
never its value.

These commands need an automation API key and act in its workspace and environment. `project delete` is refused while
the project is deployed to another environment, and `connection delete` while something uses the connection.

Requests are sent to `<host>/api/automation/v1` with `Authorization: Bearer <token>` and
`X-Environment: <environment>` headers.

The execution commands need an automation API key. `execution list` returns only executions of the API key's own
workspace (`--workspace-id` must be that workspace; without it or a profile workspace it exits 4), and both commands
return only executions of the environment the API key was created in.

## Visual workflow commands

For the visual workflows of an app made from the `create-bytechef-app` template: the files under
`bytechef/workflows/<project>/` are the source of truth, and these commands write their effect to ByteChef's
DEVELOPMENT environment (the template's `AGENTS.md` and `bytechef/workflows/README.md` describe the loop and the
files). A directory holds one `<workflow>.json` per workflow and a committed `project.json`; the DRAFT id and version
this checkout last applied, exported or published are kept in the git-ignored `.bytechef/applied.json` at the
repository root (the nearest directory above that holds `.git`).

```bash
# Apply the workflow files to their DRAFTs; the first apply uses an existing project, such as the one of an app
bytechef automation workflow apply bytechef/workflows/orders --project-id 5
# or creates the project
bytechef automation workflow apply bytechef/workflows/orders --workspace-id 1
bytechef automation workflow apply bytechef/workflows/orders --file orders.json

# Write a DRAFT's definition into its file, on a person's word only
bytechef automation workflow export bytechef/workflows/orders --file orders.json --overwrite

# Publish the project and record the new DRAFT ids and versions
bytechef automation project publish bytechef/workflows/orders --description "Order API"
```

- Exit codes differ from the table below: 0 done; 1 ending in `Not applied (refused, fix and apply again: ...)`, a
  definition was refused (not JSON, an unknown kind, or a 422 with the problems printed: fix the file and apply again;
  there is no separate validate step); 2 a person must decide: a first apply without `--project-id` or
  `--workspace-id`, a project of the same name in the workspace, a `--project-id` that cannot be used, a leftover
  workflow with the same label, a workflow ByteChef no longer has, a fresh clone applying onto an existing workflow, a
  version conflict (the workflow changed in ByteChef, or the project was published, since this checkout saw it), any
  other 409 (such as a workflow that is not the project's DRAFT), a file `export` would overwrite without `--overwrite`,
  or a profile that does not match `project.json` (another host or environment). An authentication failure also exits 2.
  A server error exits 1 with `Request failed (HTTP <status>)`, and a 404 outside apply exits 3 with `Not found (HTTP
  404)`; neither is fixed by editing the file. Every refusal prints the server's problem detail after the status.
- `apply` goes on with the next file when one fails, printing the failure after the file's name, and exits with the
  highest code owed: 2 when any file needs a decision or authentication failed, otherwise 3 when the only failures
  were a 404, otherwise 1. Creating the project is the exception: when it fails, no file is applied.
- `--project-id` is for a directory whose `project.json` has no `projectId`. The project must be in the workspace
  (`--workspace-id` or the profile's; otherwise apply exits 3), have a DRAFT as its last version and not be a code
  workflow project. Its id is recorded as if apply had created it. Workflows it already has are left alone, except that
  one with the label of a file stops that file like a leftover. A different id in `project.json` is refused. Without
  `--project-id`, apply creates a project named after the directory, and refuses when the projects of the workspace the
  API key can see have one with that name, ignoring case, naming its id. A project the key cannot see, such as another
  member's private project, is not checked. These refusals write nothing, except that when a leftover stops a file,
  `project.json` already holds the project's id.
- `export` exits 1 when the local file cannot be read or is not JSON, naming the file and, for JSON, the line and
  column, never its content; `--overwrite` replaces such a file with the ByteChef version.
- A profile whose environment is not DEVELOPMENT makes these three commands exit 2; the app commands exit 1 for the
  same case.
- `--replace` discards the edits made in ByteChef to the workflow and also overrides a version conflict.
  `--create-new` creates the workflow even when a leftover with the same label exists, or again when ByteChef no
  longer has it. Both need `--file` when the directory holds more than one workflow file.
- A deleted workflow file only prints a notice; the workflow stays in ByteChef until it is deleted there.
- Two applies at once in one repository race on `applied.json`, and the last writer wins. That fails safe: a later
  apply reports a version conflict instead of overwriting.
- A command line that fails to parse exits 1 and never echoes its arguments. Still keep the token in a profile
  (`bytechef configure`) rather than passing `--token`.

## API collection commands

API collections and their endpoints are managed in any environment (`--environment`), with the same profile and
`X-Environment` handling as the other automation commands. Output is JSON by default; `--output table` is also accepted.

```bash
bytechef automation api-collection list --workspace-id 1 --project-id 3
bytechef automation api-collection create --project-id 3 --project-version 2 --name orders --context-path orders \
  --collection-version 1 --description "Order API"
bytechef automation api-collection get --id 5
bytechef automation api-collection update --id 5 --name renamed --description "New description"
bytechef automation api-collection delete --id 5
bytechef automation api-collection update-version --id 5 --project-version 3 --remove-missing-endpoints
bytechef automation api-collection endpoint list --collection-id 5
bytechef automation api-collection endpoint create --collection-id 5 --name create-order --method POST \
  --path /orders --workflow-uuid <uuid> --connection http_1:connection=7 --inputs-json '{"orderId":"abc"}'
bytechef automation api-collection endpoint update --id 9 --path /orders/new
bytechef automation api-collection endpoint delete --id 9
bytechef automation api-collection endpoint enable --id 9
bytechef automation api-collection endpoint disable --id 9
```

- `--connection node:key=connectionId` binds a connection to a connection slot of the endpoint's workflow and is
  repeatable; a malformed value fails locally before any request is sent. `--inputs-json` takes a JSON object.
- `create` puts the API collection in the workspace the project belongs to.
- `endpoint update` keeps the stored connections and inputs unless `--connection` or `--inputs-json` is given, in
  which case they replace the stored ones as a whole. It cannot clear the connections or remove a single one: pass
  every connection the workflow should keep as a `--connection` instead.
- Endpoints that serve the same workflow share its connections and inputs, so setting them for one endpoint sets them
  for the others too.
- `update-version` prints the endpoints it removed, the connections and inputs the new version still needs, and the
  endpoints it disabled because of them.
- The client is generated from the server's own spec,
  `server/ee/libs/automation/automation-api-platform/automation-api-platform-configuration/automation-api-platform-configuration-rest/openapi-public.yaml`.
  When it changes, run `./gradlew :cli:clients:automation-api-platform:generateClient`.

## Data table commands

Data tables, their columns and their rows are addressed by name within a workspace and managed in any environment
(`--environment`), with the same profile and `X-Environment` handling as the other automation commands. Every command
takes `--workspace-id`, or the workspace stored in the profile; without either it fails before any request is sent.
Output is JSON by default.

```bash
bytechef automation data-table list --workspace-id 1 --tag hot
bytechef automation data-table get --name orders
bytechef automation data-table create --workspace-id 1 --name orders \
  --column total:NUMBER --column sku:STRING --tag hot
bytechef automation data-table update --name orders --description "New description" --tag hot --tag cold
bytechef automation data-table delete --name orders
bytechef automation data-table column add --name orders --column sku:STRING
bytechef automation data-table column remove --name orders --column sku
bytechef automation data-table column rename --name orders --column sku --new-name productSku

bytechef automation data-table row list --name orders --filter total:GTE:5 --filter sku:IN:a,b \
  --sort total:DESC --page-size 20
bytechef automation data-table row get --name orders --id 7
bytechef automation data-table row get --name orders --external-id ext-1
bytechef automation data-table row insert --name orders --values '{"total":5,"sku":"a"}' --external-id ext-2
bytechef automation data-table row update --name orders --id 7 --values '{"total":9}'
bytechef automation data-table row upsert --name orders --external-id ext-2 --values '{"total":9}'
bytechef automation data-table row delete --name orders --id 7
bytechef automation data-table row delete --name orders --ids 1,2,3
bytechef automation data-table row delete --name orders --external-id ext-2
bytechef automation data-table row batch --name orders --file ./rows.json --strategy upsert
bytechef automation data-table row clear --name orders --yes true
bytechef automation data-table row import --name orders --file ./rows.csv
bytechef automation data-table row export --name orders --file ./export.csv
```

- `--column` on `create` and `column add` is `name:TYPE` (`STRING`, `NUMBER`, `INTEGER`, `DATE`, `DATE_TIME`,
  `BOOLEAN`, `FILE`). A malformed value or an unknown type fails locally before any request is sent.
- `--filter` and `--sort` on `row list`, and `--column` and `--tag` on `create` and `update`, are repeatable. Filters
  and sorts are forwarded to the API as given: a filter is `column:OPERATOR:value` (`EQ`, `NEQ`, `IN`, `CONTAINS`,
  `STARTS_WITH`, `GT`, `GTE`, `LT`, `LTE`, `BETWEEN`) and a sort is `column:ASC` or `column:DESC`.
- `row delete` takes exactly one of `--id`, `--ids` (comma-separated) or `--external-id`.
- The client is generated from the server's own spec,
  `server/ee/libs/automation/automation-data-table/automation-data-table-public-rest/openapi.yaml`. When it changes, run
  `./gradlew :cli:clients:automation-data-table:generateClient`.
- `row clear` runs only with `--yes true`; a bare `--yes` is not read as a flag on multi-word commands.
- `row update --external-id` can set an external id but not clear one, and `update --tag` can replace a table's tags
  but not clear them: the generated client is built with `openApiNullable=false`, so an omitted value means "leave it
  as it is" and an explicit null cannot be sent.
- `row export` writes the CSV to `--file`, or to stdout without it. It sends its request directly instead of through
  the generated `DataTableRowApi#exportRows`, which tries to read the `text/csv` reply as JSON.

## App commands

For an app made from the `create-bytechef-app` template, usually run by a coding agent (the template's `AGENTS.md`
describes the whole loop). An app belongs to a project: it ships with the project's versions and runs wherever the
project is deployed. Its draft (needs and commit) and its preview, the DEVELOPMENT instance, are changed in
DEVELOPMENT; every deployment of the project has its own instance of the app, with its own key, URL, filled needs and
sign-in mode. `create`, `link`, `needs set`, `needs list`, `commit set`, `preview set` and `key rotate --preview` refuse
any environment but DEVELOPMENT before sending a request, so use a profile whose token is an **automation API key created in DEVELOPMENT** (an automation API key works
only in the environment it was created in). The server refuses the same operations outside DEVELOPMENT too. `list`,
`instance list`, `status`, `confirm`, `key rotate --project-deployment`, the release commands (`release record`,
`release list`, `release retry`, `release cancel`), `instance update` and `instance deployment-settings set|get|clear`
work in every environment: they are what a person or a CI job runs for a deployed app.

```bash
bytechef configure --profile dev --host https://app.bytechef.io --token-file automation-api-key.txt \
  --environment DEVELOPMENT --workspace-id 1

# In the app's directory; the app goes into the project --project names, by id or by name
bytechef automation app create --project Orders --name my-app --env-file .env.local --profile dev
# or, with the optional fields
bytechef automation app create --project 5 --name my-app --description "Order tracker" \
  --hosting-target SELF_HOSTED --profile dev
bytechef automation app link --app-id 42 --profile dev
bytechef automation app list --profile dev
bytechef automation app instance list --app-id 42 --profile dev
bytechef automation app status --profile dev --output table
bytechef automation connection list --component-name hubspot --profile dev

# the app's needs, its commit and the preview's choices
bytechef automation app needs set --file needs.json --accept --profile dev
# or, for a connection need alone
bytechef automation app needs set --connection crm=hubspot:1 --accept --profile dev
bytechef automation app needs list --profile dev
bytechef automation app commit set --sha "$GIT_SHA" --ref main --profile dev
bytechef automation app preview set --connection crm=12 --table items=7 --deployment onboard=3 \
  --api-collection orders=9 --sign-in REQUIRED --profile dev
bytechef automation app key rotate --preview --env-file .env.local --profile dev

# publish the project with the app's commit (the full hash) and its ref; accept the needs first
bytechef automation project publish bytechef/workflows/orders --app-commit "$(git rev-parse HEAD)" --app-ref main \
  --profile dev

# in a project deployment, in its environment
bytechef automation app confirm --app-id 42 --project-deployment 15 --version 4 --connection crm=31 --environment PRODUCTION
bytechef automation app key rotate --project-deployment 15 --app-id 42 --environment PRODUCTION

# where the deployed app runs; sign-in registers its callback from it
bytechef automation app instance update --app-id 42 --project-deployment 15 --url https://my-app.example.com \
  --environment PRODUCTION

# the hosting provider connection and settings ByteChef releases the deployed app with; first set the app's hosting
# target in ByteChef (Edit in the app's panel on the deployment's Apps tab), here to Vercel
bytechef automation app instance deployment-settings set --app-id 42 --project-deployment 15 --connection-id 12 \
  --setting projectId=prj_1 --setting repository=acme/my-app --setting teamId=team_1 --environment PRODUCTION
bytechef automation app instance deployment-settings get --app-id 42 --project-deployment 15 --environment PRODUCTION
bytechef automation app instance deployment-settings clear --app-id 42 --project-deployment 15 --environment PRODUCTION

# In CI, after releasing the app, with a profile or --host/--token/--environment of the target environment
bytechef automation app release record --app-id 42 --project-deployment 15 --commit "$GIT_SHA" \
  --url https://my-app.example.com --environment PRODUCTION
bytechef automation app release list --app-id 42 --project-deployment 15 --environment PRODUCTION --output table
bytechef automation app release retry --app-id 42 --project-deployment 15 --environment PRODUCTION
bytechef automation app release cancel --app-id 42 --project-deployment 15 --environment PRODUCTION
```

- `create` creates the app in the project `--project` names: a number is always a project id, anything else a project
  name in the workspace, compared ignoring case with the projects the API key can see. A name none of them has creates
  that project, and a name several of them have is refused with their ids. It prints the project's id and the next
  command: for a visual project the `workflow apply --project-id` command that puts the workflow files in it, for a code
  workflow project the `project deploy --app-commit` command. The command repeats the `--workspace-id`, `--profile`,
  `--host` and `--environment` you passed, never a token. For code workflows run `project deploy` first, then `app create
  --project <id>`: `project deploy` refuses a project `create` made. When a later step fails, the message names the
  project and the app that were created and the command that gets the preview's key. For a standalone app it then
  rotates the key of the app's preview and prints it once, or with `--env-file` writes `BYTECHEF_URL` and
  `BYTECHEF_APP_KEY` there without printing it. Only the two `BYTECHEF_*` lines change; every other line stays. The file
  is written to an owner-only (`600`) temporary file and renamed into place, and the CLI warns when git does not ignore
  it. An app run by ByteChef (`--hosting-target BYTECHEF`) has no key, so `--env-file` is refused for it. `create`
  writes no `.bytechef/app.json`: run `link`.
- `--hosting-target` only decides who runs the app, which cannot change later: `BYTECHEF` makes an app that runs in
  ByteChef, `VERCEL` (the default) and `SELF_HOSTED` both make an app that runs on its own host. The host itself is set
  in ByteChef for each project deployment, where a new app starts with Self-hosted. `--description` is optional.
- `--env-file` refuses a file that holds another app's key, and a directory linked to another app. `--overwrite`
  replaces the key anyway.
- `link --app-id <id>` writes `.bytechef/app.json` (`id`, `uuid`, `instanceId`, `workspaceId`, `environment`, `host`;
  no secret, commit it) for the app's preview, also when the project is deployed to DEVELOPMENT; `--project-deployment`
  or `--instance-id` links the app of a deployment instead. The other commands find the app through it, walking up
  from the current directory like git, or take `--app-id`. A `.bytechef/app.json` written for another host,
  environment or workspace than the resolved profile is an error. `link` refuses to run where one already exists.
- `instance update --url <url>` sets where the app of a project deployment runs. A deployed app that requires sign-in
  has no sign-in client until its URL is set, and its `/auth/login` answers 503 with a message saying so. The preview
  has no URL: it always accepts sign-in from `http://localhost:3000/auth/callback`, the address of `npm run dev`.
- `needs set` replaces the needs of the app's draft with those of `--file` (`-` reads standard input) and of
  `--connection key=component:version,...`. A key the CLI does not know is refused. `--connection` declares a need
  without actions and tools, so the app can call nothing through it: use `--file` to name them. The needs stay unaccepted
  until `--accept` or a person in ByteChef accepts them. The preview and the project's next version use only what was
  accepted: an app that was never accepted is left out of the version, and one that changed since stops the publish.
  `needs list` shows the draft: its needs, whether they are accepted and its commit. Both commands need `APP_MANAGE` in
  DEVELOPMENT.

  The file has up to five groups, each keyed by the key the app's code uses. An app that runs on its own host may use all
  five: `workflows`, `agents`, `connections`, `apiCollections` and `tables` (below):

  ```json
  {
    "workflows": {
      "onboard": {
        "projectUuid": "0f7c1c5e-3d0b-4a53-9a0e-6f0f5b0c2d11",
        "workflowUuid": "5b1f7a52-8a0d-4a0e-b1a4-2f8f7f3f9c22"
      }
    },
    "agents": {
      "helper": {
        "projectUuid": "0f7c1c5e-3d0b-4a53-9a0e-6f0f5b0c2d11",
        "workflowUuid": "9c2d4e60-51b7-4f0e-8a53-1d7e6b2f4c18"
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

  `listAppCallableWorkflows` of the ByteChef management MCP server gives the `projectUuid` and `workflowUuid` of a
  workflow; `bytechef automation project get --id <id>` prints a project's `uuid` too. `inputSchema` and `outputSchema`
  of a workflow need are optional JSON objects. `endpoints` names the endpoints the app may call, and none when it is
  empty. A connection need takes `proxyEnabled` and `proxyAllowedMethods` too.

  `agents` names the AI agents the app uses, by the project and the workflow of the agent; `listAppAgents` of the
  management MCP server gives both. Everyone who can open the app
  can use the agent's tools through it. An app that runs in ByteChef shows a chat with an agent when
  its source has a `Chat` component; a standalone app shows one with its
  own code, for which the template of `create-bytechef-app` has a finished `Chat`. A file without `agents` keeps the app's
  agents, and the command names them; an empty `agents` object removes them.

  An app that runs in ByteChef uses only `workflows`, `agents` and `tables`. A table need names its columns with their types and the
  operations; the app reads, filters and sorts only by the named columns and `id`:

  ```json
  {
    "tables": {
      "items": {
        "tableName": "items",
        "columns": {"title": "STRING", "quantity": "INTEGER"},
        "operations": ["READ", "CREATE"],
        "writableColumns": ["title", "quantity"]
      }
    }
  }
  ```

  An `ownerColumn` in a table need limits each signed-in person to their own rows. On an app that runs on its own host, a
  table without one is open to whoever the app lets in, and a table with one needs sign-in.
- `commit set --sha <sha> [--ref <branch or tag>]` sets the commit the draft ships with; `--app-commit <sha>` and
  `--app-ref <ref>` on `project publish`, and on `project deploy`, which publishes in the same run, do the same before
  publishing, in DEVELOPMENT only and only for an app of the project being published. `--app-id` names the app when the
  directory is not linked. The commit is the full hash of 40 or 64 characters. It applies to the next version only when
  the needs are accepted; otherwise it waits in the draft. A release on Vercel needs the ref: without one, the ref
  stored on the draft is kept, and the commands say so when there is none. `project deploy` compares the app's project with
  the `name` in the file, which it reads without running it. It reads the name only when the last value of a `.js` or
  `.py` file is one plain literal with a string `name`, or a variable that is assigned that literal once and used
  nowhere else. For every other file, a `.jar` included, it saves nothing and prints the `commit set` command to run
  first. The commit stays set when the publish is refused afterwards, and the message says so.
- `preview set` fills the preview's accepted needs (a key without an accepted need is refused), by key:
  `--table key=dataTableId`, `--connection key=connectionId`, `--api-collection key=apiCollectionId`,
  `--deployment key=projectDeploymentId` for a workflow of another project and `--agent-deployment
  key=projectDeploymentId` for an agent of another project, each a comma-separated list or a repeated option. A key that
  is listed twice is refused. Choices not passed stay as they are. Workflows and agents of the app's own project take no
  choice: `--workflow-deployment <id>` names the DEVELOPMENT deployment of that project the preview calls them in, and
  `--sign-in NONE|OPTIONAL|REQUIRED` sets the preview's sign-in mode. When the choices were saved and the sign-in mode
  was not, the message says so.
- `confirm --project-deployment <id> --version <project version>` confirms the app's needs in that deployment for that
  version, filling each with `--table`, `--connection`, `--api-collection`, `--deployment` and `--agent-deployment` as in
  `preview set`. It needs `APP_MANAGE` there. The app stays off until a person switches it on, on the **Apps** tab of the deployment; no
  command does that. For an app that runs on its own host it then prints a warning on standard error for each data table
  that whoever the app lets in can reach, for each linked table whose entries people can search to choose one, and for
  each table that needs sign-in while the app's sign-in is `NONE`. A table the live version uses is described by what
  that version does with it.
- `key rotate` takes `--preview` (the preview, DEVELOPMENT) or `--project-deployment <id>` (the app in that deployment,
  its environment). The new key is printed once, or written to `--env-file` without printing.
- `--project-deployment <id>` addresses the app's instance in that project deployment. Without it the release commands,
  `instance update` and `instance deployment-settings` use the linked instance when it belongs to a deployment, or else
  the app's only deployed instance in the profile's environment and workspace. They never address the preview.
- `project publish --allow-outdated-content` and `--allow-missing-workflows` read the project's publish review, print
  each app that changed since it was accepted, or that needs a workflow or an agent the version does not have, and
  acknowledge exactly those apps. A changed app is published as it was last accepted: the changes made since are left out. Without
  them such an app stops the publish with a conflict. `project deploy` takes `--allow-outdated-content` too, with
  `--project-id` naming the project when the CLI cannot find it by its name. An app that was never accepted does not stop
  the publish: it is left out of the version, and the command names it. An app whose source the AI Hub assistant wrote and
  nobody has read (`SOURCE_UNREAD`) stops every publish, and no option acknowledges it: a person reads the source and
  publishes the project in ByteChef.
- `project pull` never accepts a draft. When an app stops the publish, the pulled files are saved, nothing is published,
  the command names the app and exits with code 2.
- `status` lists the app's deployed instances with their sign-in modes, then what one instance may call: the linked one,
  or in DEVELOPMENT the preview, unless `--project-deployment` or `--instance-id` names another. **Data tables** shows
  each table key with the table it needs, the data table connected to it and whether it is filled, with what is wrong and
  the warnings of `confirm` above. In JSON it is the field `tables`, which is `null`, with a notice on standard error,
  when your role may not read the app's needs. When your role may not see the data tables of the workspace, the CLI can't
  tell whether a connected table still exists: the table shows `not checked`, and in JSON `checked` is `false` while
  `filled` only says that a table is connected. A script that relies on a table looks at both.
- `release record --commit <sha> [--url <url>]` records that the app was released to an instance by someone other than
  ByteChef, and makes it the instance's current release. When the commit is not the one of the deployed version, the
  command says so. `--url` must be an absolute `http` or `https` URL; an empty
  `--url` (an unset CI variable) counts as absent. `release list` prints the newest 50, newest first; `--limit` asks
  for 1 to 200. `release retry` releases the version the project deployment is on now again, on the
  connected host; it exits with code 1 when that release fails at once. `release cancel` cancels `--release-id`, or without
  it the instance's one release in progress (exit code 3 when there is none); a canceled release stays in the list as
  `CANCELED`. None of the release commands writes a file, and none needs DEVELOPMENT; they need a role that may
  deploy the app (`APP_DEPLOY`: record, retry, cancel) or view it (`APP_VIEW`: list) in the profile's environment, and
  their 401 and 403 messages name that environment and permission.
- `instance deployment-settings set` stores the hosting provider connection (`--connection-id`, required) and the
  provider settings the instance is released with; repeat `--setting key=value` for each, the value being everything
  after the first `=`. The settings replace the stored ones. `clear` removes both and `get` shows them. All three work
  in every environment, on the app of a project deployment; the preview has no such settings.
- The client is generated from the server's own spec,
  `server/ee/libs/automation/automation-app/automation-app-public-rest/openapi-management.yaml`. When it changes, run
  `./gradlew :cli:clients:automation-app:generateClient`.

## Embedded commands

Embedded commands act on behalf of a connected user, identified by `--external-user-id`, and hit
`<host>/api/embedded/v1`.

```bash
# Integrations and integration instances
bytechef embedded integration list --external-user-id user-42
bytechef embedded integration get --external-user-id user-42 --id 3
bytechef embedded integration-instance create --external-user-id user-42 --id 3 --data @instance.json
bytechef embedded integration-instance delete --external-user-id user-42 --id 9
bytechef embedded integration-instance workflow-enable|workflow-disable --external-user-id user-42 --id 9 --workflow-uuid wf-1
bytechef embedded integration-instance workflow-update --external-user-id user-42 --id 9 --workflow-uuid wf-1 --data @cfg.json
bytechef embedded integration-instance input-options --external-user-id user-42 --id 9 --data @req.json

# Projects and project workflows
bytechef embedded project list --external-user-id user-42
bytechef embedded workflow list --external-user-id user-42
bytechef embedded workflow get|enable|disable|delete --external-user-id user-42 --workflow-uuid wf-1
bytechef embedded workflow publish --external-user-id user-42 --workflow-uuid wf-1 --description "v2"
bytechef embedded workflow create --external-user-id user-42 --data @workflow.json
bytechef embedded workflow update --external-user-id user-42 --workflow-uuid wf-1 --data @workflow.json
bytechef embedded workflow generate --external-user-id user-42 --data '{"prompt":"a workflow that..."}'
bytechef embedded workflow update-from-prompt --external-user-id user-42 --workflow-uuid wf-1 --data '{"prompt":"..."}'
bytechef embedded workflow copy-template --external-user-id user-42 --workflow-uuid tmpl-1
bytechef embedded workflow set-connection --external-user-id user-42 --workflow-uuid wf-1 --node-name n1 --connection-key c1 --data @conn.json

# Executions, tools and actions
bytechef embedded execution list --external-user-id user-42
bytechef embedded execution get --external-user-id user-42 --id 12
bytechef embedded tool list --external-user-id user-42
bytechef embedded tool execute --external-user-id user-42 --data '{"name":"my_tool"}'
bytechef embedded action execute --external-user-id user-42 --component-name slack \
  --component-version 1 --action-name sendMessage --data @input.json

# Component triggers and trigger subscriptions
bytechef embedded trigger list --external-user-id user-42 --component-name mailchimp --component-version 1
bytechef embedded trigger-subscription list --external-user-id user-42
bytechef embedded trigger-subscription create --external-user-id user-42 --component-name mailchimp \
  --component-version 1 --trigger-name subscribe --data '{"input":{"listId":"abc"}}'
bytechef embedded trigger-subscription update --external-user-id user-42 --id 7 --data @subscription.json
bytechef embedded trigger-subscription get|enable|disable|delete --external-user-id user-42 --id 7

# Connected user and connections
bytechef embedded user update --external-user-id user-42 --data '{"name":"New Name"}'
bytechef embedded connection list --external-user-id user-42 --component-name slack
```

Commands that take a request body accept `--data` as literal JSON, `@path/to/file.json`, or `-` to read it from
standard input. `integration-instance create` takes only a file or `-`, because its body can hold connection
credentials. A body that is `null`, not JSON, or has a field the API does not know exits 1; the error names the line
and column or the field, never a value.
List commands accept `--output table` for a compact summary (JSON is the default), plus the API's
filter flags: `execution list` takes `--status/--start-date/--end-date/--integration-instance-configuration-id`,
`tool list` takes `--categories/--components/--tools`, and `connection list` takes `--connection-ids`
(comma-separated). `--start-date` and `--end-date` match the calendar date an execution started or ended on. The execution commands return only executions of the connected user's own integration
instances.

`cli/clients/embedded-execution/openapi.yaml` is a copy of
`server/ee/libs/embedded/embedded-execution/embedded-execution-public-rest/openapi.yaml` with the `Environment`
schema inlined. When the server spec changes, copy it again, inline `Environment`, and run
`./gradlew :cli:clients:embedded-execution:generateClient`.

The **frontend** variants of the embedded API (connected-user session token, for the browser SDK) and
the AI Gateway and webhook endpoints are intentionally not exposed as CLI commands: their auth or
inbound-call model doesn't fit a CLI.

## Embedded code-workflow commands

Deploy-once, reference-per-user catalog projects (the tenant-wide counterpart to the connected-user-scoped
`embedded integration`/`embedded workflow` commands above). These hit `<host>/api/embedded/v1/automation-project-code-workflows`
and `<host>/api/embedded/v1/integration-code-workflows`, authenticated with the profile's API token (configured via
`bytechef configure`), with no `--external-user-id`.

Unlike the other embedded commands, these act for your own ByteChef user rather than for a connected
user, so the profile token must be an **API Key whose owning user holds the admin authority**. An Admin
API Key is rejected here: it is reserved for `/api/platform/v1`.

```bash
bytechef embedded code-workflow init --name my-project --js --output-path .
bytechef embedded code-workflow deploy --file ./project.js
bytechef embedded code-workflow deploy --file ./project.js --release
bytechef embedded code-workflow list --output table
bytechef embedded integration init --name my-integration --js --output-path .
bytechef embedded integration deploy --file ./integration.js
bytechef embedded integration deploy --file ./integration.js --enable
```

The `init` commands write a skeleton to deploy with the command next to them, from the same starter the server uses
for a new code workflow. Pass exactly one of `--js`, `--python` (one file, `<name>.js` or `<name>.py`) or `--java` (a
Gradle project in `<name>/` that compiles against the ByteChef SDK jars it carries in `libs/`; build it with
`./gradlew jar`). `--version` sets the version, 1 by default. `embedded integration init` uses the camelCase form of
`--name` as the integration's component name and `--name` itself as its display name. An `init` never overwrites: it
fails when the file or directory already exists. The Java classes go in `com.example.<name>`, since the server does not
load classes in `com.bytechef` packages from an uploaded jar.

The uploaded file's extension determines the language server-side. `--release` also points the
configuration of the profile's environment at the newly published version. A successful deploy prints
any trigger-validation warnings for workflows that declare no request/app-event trigger (still deployed,
just not invocable through the embedded public endpoints until fixed).

`embedded integration deploy` uploads a code-native integration, with the language again taken from the file
extension. `--enable` also makes the published integration live in the profile's environment: it creates and
enables the instance configuration when the environment has none, or else moves the existing one to the
published version and enables it. The deploy is sent with the profile's environment as `X-Environment`.

## Component scaffolding and deployment

```bash
# A skeleton: my-component.js, my-component.py, or a Java Gradle project in my-component/
bytechef component init --name my-component --js --output-path .
bytechef component init --name my-component --java --output-path .

# A Java component generated from an OpenAPI specification
bytechef component init --name my-component --open-api-path ./openapi.yaml --output-path .

# Deploy a custom component (single-file JS/Python/Ruby, or a Java .jar) to a running instance
bytechef component deploy --file ./my-component.js
```

`component init` is local-only and contacts no instance. Without `--open-api-path` it writes a skeleton: pass exactly
one of `--js`, `--python` or `--java`. The component's `name` is the camelCase form of `--name` (`my-component` becomes
`myComponent`), which must then be a letter followed by letters and digits; the file and directory keep `--name`. The
JavaScript and Python files deploy unchanged with `component deploy --file`. The Java project carries the ByteChef
`component-api` and `definition-api` jars in `libs/` as compile-only dependencies, bundles every other runtime
dependency into its jar (`./gradlew jar`), and puts its classes in `com.example.<name>` unless `--base-package-name`
names another package; a `com.bytechef` package is refused, since the server does not load those classes from a custom
component jar. `init` never overwrites: it fails when the file or directory already exists. A `--base-package-name`
that is not a valid Java package name exits 1, with or without `--internal-component`.

The Java project builds with JDK 25. Its `settings.gradle.kts` applies the Foojay toolchain resolver, so when no JDK 25
is installed, the first `./gradlew jar` downloads one; that build, like the Gradle wrapper and the `auto-service` and
JUnit dependencies from Maven Central, needs network access.

`component deploy` sends to
`<host>/api/platform/v1` with `Authorization: Bearer <token>`; the profile token used must be an admin
platform API key, and the file extension selects the language server-side.

Generating from an OpenAPI specification runs only in the JVM build. The native binary (the release archives and the
Homebrew formula) refuses `--open-api-path` with exit code 1 and names the JVM commands: build with
`./gradlew :cli:cli-app:installDist` and run `cli/cli-app/build/install/bytechef/bin/bytechef component init ...`, or
use `./gradlew :cli:cli-app:run` with absolute paths. The skeletons work in both builds.

## Exit codes

| Code | Meaning |
|------|---------|
| 0 | success |
| 1 | generic error (bad request, missing file, unknown command or option, unexpected failure) |
| 2 | authentication failure (HTTP 401/403) |
| 3 | not found (HTTP 404) |
| 4 | missing or invalid configuration |

A request that never reached ByteChef (connection refused, unknown host, or no connection within 10 seconds) exits 1
with `Cannot reach ByteChef`. A request that may have reached it but got no reply the CLI could read exits 1 with
`ByteChef gave no usable reply`; check before retrying it. For a create command the message names the list or get
command that shows whether it was created. A success reply with an empty body exits 1 with `ByteChef returned an empty
response`.
