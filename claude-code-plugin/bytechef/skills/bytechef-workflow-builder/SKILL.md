---
name: bytechef-workflow-builder
description: Use when the user asks to "build a workflow in ByteChef", "create a ByteChef project and workflow", "add a step to my ByteChef workflow", "wire up a trigger", "connect my Slack/Gmail/... to the workflow", or "publish the project", and the ByteChef management MCP server is connected. Covers authoring the workflow definition yourself, step by step, without an AI provider on the ByteChef server.
transports:
  required: [mcp]
---

# ByteChef Workflow Builder

Builds ByteChef workflows over the management MCP server. You write the workflow definition yourself:
read the format, look up the components, save, fix what the server reports, bind connections and
publish. Every step is a deterministic tool call. If the server is not connected yet, use the
`bytechef-mcp-setup` skill first.

## When to use

<!-- transport: mcp uses: general -->
Use this loop whenever the user wants a ByteChef workflow created or changed: a new automation, an
extra step, a different trigger, a fixed parameter. You are the author; the server stores, validates
and runs what you write. Agree on the outline with the user first (what starts the workflow, which
apps it touches, what it does with the data), then build it in small saves rather than one large
definition, so each validation round stays short.
<!-- /transport -->

## Find or create the project

<!-- transport: mcp uses: listProjects, createProject -->
A workflow lives in a project. Call `listProjects` with the workspace id (and a `query` to narrow by
name) to see whether a suitable project exists. If not, create one with `createProject` in that
workspace. Keep the project id; every workflow in this build is created inside it.
<!-- /transport -->

## Read the build instructions

<!-- transport: mcp uses: getWorkflowBuildInstructions, getClusterElementsInstructions, getScriptCodeInstructions -->
Before writing a definition, call `getWorkflowBuildInstructions`. To change only a plain value in an
existing definition, such as a URL, you do not need it. It returns the JSON shape of a workflow, the
expression syntax for referencing earlier outputs, and guidance on filling task parameters. Read it once per session and follow it over anything you remember from elsewhere. The
instructions may mention data-table tools, which are not available over MCP; skip those steps, or ask
the user which existing table to use.

When the workflow contains an action with nested sub-components (an AI Agent with its model, memory
and tools, or a data pipeline with a source and destination), also call
`getClusterElementsInstructions`. When a step runs custom code in the Script component, call
`getScriptCodeInstructions` for the language-specific contract.
<!-- /transport -->

## Look up components

<!-- transport: mcp uses: searchComponents, getComponent, searchActions, getActionDefinition, getProperties, getOutputProperty, searchTriggers, getTriggerDefinition, searchClusterElements, getClusterElement, searchTasks, getTaskDefinition, lookupPropertyOptions, listConnections -->
Never guess a component, action or parameter name. Look each one up:

- Find the app with `searchComponents` and confirm its version and actions with `getComponent`.
- Find a step with `searchActions`, then take its exact type and parameter template from
  `getActionDefinition`. When a parameter is nested or conditional, read the full property tree of
  the action, trigger or cluster element with `getProperties`.
- Find what starts the workflow with `searchTriggers` and read it with `getTriggerDefinition`.
- Flow control (condition, loop, each, branch, parallel) comes from task dispatchers: find them with
  `searchTasks` and read them with `getTaskDefinition`.
- For nested sub-components, find the options for a cluster element type with
  `searchClusterElements` and read the chosen one with `getClusterElement`.
- Before a later step references an earlier step's result, check what that step returns with
  `getOutputProperty`, and reference only fields that exist. An HTTP Client step returns the response
  body itself (`httpClient_1.id`, not `httpClient_1.body.id`), unless its `fullResponse` is on.

Fill every required parameter whose value the user has already given. Some parameters take their
options from the user's account (a channel, a folder, a spreadsheet); their definition shows
`lookupRequired: true`. Fetch the real options with `lookupPropertyOptions`, after filling any
`lookupDependsOn` siblings it names. When the component needs a connection, pass one of the
workspace's connections in the build's environment, found with `listConnections`; a connection from
another workspace or environment is refused. Show the options to the user and use the chosen value.
If the lookup cannot run yet, ask the user for the value, or leave it empty and tell the user to pick
it in the ByteChef UI. Never invent ids.
<!-- /transport -->

## Create and save the workflow

<!-- transport: mcp uses: createProjectWorkflow, getWorkflow, updateWorkflow, checkWorkflow, listWorkflows, searchWorkflows -->
To change an existing workflow, find it with `listWorkflows` or `searchWorkflows`. They return ids and
names only: take the string `id` (the same id `createProjectWorkflow` returns as `workflow_id`) and read
the workflow with `getWorkflow`.

Pick one read, by what you need:

- **The whole definition** (`getWorkflow` with only the id): when you are about to rename nodes or add or
  remove a trigger, or need the parameters of most nodes. One such read covers both, so do not read an
  outline first.
- **Some nodes** (`nodeNames`): when you need the parameters of a few nodes. It returns those nodes in
  full, a dispatcher with every task nested in it, together with the outline.
- **The outline** (`view: "OUTLINE"`): when you need only the structure, the node names or the errors.
  One line per node with its name, type and, in quotes, the label the user sees in the editor; `!` marks an
  error, `?` a warning. Tools take the name, not the label. If it ends with "not checked for errors", call `checkWorkflow` with an `environment` when the errors matter.

Create an empty workflow in the project with `createProjectWorkflow`. Keep the `workflow_id` string
from its result, not the numeric `id`; it is the workflow id every later workflow call takes. Then
call `getWorkflow` with it to read the current definition and `version`.

Save with `updateWorkflow`, in one of two ways, always with the `version` the change is based on:

- **Parameters of existing nodes, and adding, replacing, moving or removing tasks and cluster
  elements**: pass `operations`, not the definition. Read the outline for the node names and the version, or the
  nodes themselves (`nodeNames`) when you need their current values or parameter names. Put all
  changes into one call; if one fails, for example because the action has no parameter with that
  name, nothing is saved:

  ```json
  [
    {"op": "SET_PARAMETERS", "node": "httpClient_1", "values": {"uri": "https://example.com", "body.id": 7}},
    {"op": "DELETE_PARAMETERS", "node": "slack_1", "paths": ["attachments[0]"]},
    {"op": "REMOVE_NODE", "node": "logger_1"},
    {
      "op": "PUT_TASK",
      "task": {"label": "Log the answer", "type": "logger/v1/info", "parameters": {"text": "=httpClient_1.answer"}},
      "position": {"parent": "condition_1", "slot": "caseTrue"}
    },
    {
      "op": "PUT_CLUSTER_ELEMENT",
      "node": "aiAgent_1",
      "clusterElementType": "tools",
      "element": {"type": "slack/v1/sendChannelMessage", "parameters": {"channel": "C012AB3CD", "text": "Done"}}
    }
  ]
  ```

  `PUT_TASK` without the name of an existing task adds a task: at the end, or at `position`, which is
  `after` or `before` a node, or `parent` with its `slot` (`caseTrue`, `caseFalse`, `iteratee`, `tasks`,
  `nodes`, ...). Add `index` for a place inside the slot, `caseKey` for the slot `cases` and `branchIndex`
  for `branches`. Without a `name` the task gets one; `created` in the result lists the new names. Give it
  a name yourself when another operation of the same call uses it. In a `graph`, also set `transitions` so
  that one leads to the new node.

  `PUT_TASK` with the name of an existing task replaces that task in its place. The `parameters` you send
  replace all its old ones; nested tasks, cluster elements and other fields you leave out stay. To move a
  task, remove it and put it at the new position in the same call.

  `PUT_CLUSTER_ELEMENT` puts a cluster element, such as the model or a tool of an AI agent, into the slot
  `clusterElementType` of `node`: a task, or a cluster element that holds others, such as an approval gate.
  With the name of an element already in that slot it replaces it, by the same rules. A slot for one
  element, such as `model`, takes no second one: use the name of the one it holds. To move an element,
  remove it and put it in the new node in the same call.

  `REMOVE_NODE` removes a task or cluster element with everything nested in it, and `removed` in the result
  names what is gone. If other nodes use its output, change or delete those parameters in the same call;
  otherwise the save is refused. Removing a trigger needs the definition.

  Quote a key that contains a dot: `headers['X.Y']`. If the version comes back unchanged, the
  parameters already had these values and nothing was saved.

- **Every other change**: pass `definition`, the whole definition and never a fragment. Read it with
  `getWorkflow` (no `view` or `nodeNames`), edit it and send it back.

A successful save returns the new version; use it for the next save. If the save is rejected because the
workflow changed in the meantime, send the same operations again with the current version. If a path has an
index such as `attachments[0]`, read that node again first (`nodeNames`): the index may now mean another
item. For a `definition`, read it again, re-apply your edit and retry.

`updateWorkflow` is the authoritative check, and its result has two kinds of findings:

- **Errors** block the save; nothing is stored. Fix every reported error and call it again with the
  same version.
- **Warnings** come back after a successful save. Typical ones are a missing connection or a
  parameter the user still has to fill. The workflow is stored; resolve the warnings next or report
  them to the user.

`updateWorkflow` takes an `environment` (`DEVELOPMENT`, `STAGING` or `PRODUCTION`), which is the
environment validation runs in. An API key fixes it; over an OAuth sign-in ask the user and pass it.
Use the same environment for the whole build.
<!-- /transport -->

## Connections and test-connect

<!-- transport: mcp uses: listConnections, saveWorkflowTestConnection -->
A component that talks to an outside app needs a connection. The workflow definition only declares
which component a step needs; it never holds a connection id.

Call `listConnections` with the workspace id and the environment of the build, optionally filtered by
component name, to find the user's existing connections. If several match, ask the user which one to
use. If none exists, ask the user to create one in the ByteChef UI for that environment and list
again when they are done.

Bind the chosen connection to each step that needs it with `saveWorkflowTestConnection`, passing the
workflow id, the step name, the connection key (usually the component name, or a key declared in the
step's `connections` block) and the connection id, in the same environment. This binding is what
lets the user test-run the workflow.
<!-- /transport -->

## Publish

<!-- transport: mcp uses: publishProject -->
A saved workflow is a draft until its project is published. When the user is happy with the
workflow, call `publishProject` with the project id and a short description of what changed. This
creates a new project version, which can then be deployed to an environment from the ByteChef UI.
Publish only when the user asks or agrees; it versions every workflow in the project.
<!-- /transport -->

## When to use buildWorkflow

<!-- transport: mcp uses: buildWorkflow -->
`buildWorkflow` hands a plain-language request to an AI agent running on the ByteChef server, which
writes the workflow for you. Use it only when the user asks for it, or when a large build would fill
your context. It needs an AI provider configured on the ByteChef server. If it reports that no
provider is available, do not retry; author the workflow yourself with the authoring tools. Each
call is independent and re-reads the current workflow, so restate the context it needs with every
call.
<!-- /transport -->

## Concepts

<!-- transport: mcp uses: general -->
- **Trigger**: what starts a workflow, such as a schedule, a webhook, a new email or a manual run.
  A new workflow starts with a manual trigger; replace it when the user wants something else.
- **Task**: one step. Most tasks are component actions (send a Slack message, add a spreadsheet row).
  Task dispatchers (condition, loop, branch, parallel) hold their own nested tasks.
- **Cluster elements**: sub-components nested inside one task, keyed by element type, such as an AI
  Agent's model, memory and tools.
- **Expressions**: `${taskName.property}` references an earlier step's output, for example
  `${getMail_1.subject}` or `${rows_1.items[0].email}`. The task name is the step's `name`, not its
  label. Only reference fields the step actually returns.
- **Environment**: connections, test bindings and deployments are kept per environment
  (`DEVELOPMENT`, `STAGING`, `PRODUCTION`); build and test in one of them, usually `DEVELOPMENT`.
<!-- /transport -->
