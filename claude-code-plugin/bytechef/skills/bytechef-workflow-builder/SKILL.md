---
name: bytechef-workflow-builder
description: Use when the user asks to "build a workflow in ByteChef", "create a ByteChef project and workflow", "add a step to my ByteChef workflow", "wire up a trigger", "connect my Slack/Gmail/... to the workflow", "write a code workflow in ByteChef", or "publish the project", and the ByteChef management MCP server is connected. Covers authoring the workflow definition yourself, step by step, without an AI provider on the ByteChef server.
transports:
  required: [mcp]
---

# ByteChef Workflow Builder

Builds ByteChef workflows over the management MCP server. You write the workflow definition yourself:
read the format, look up the components, save, fix what the server reports, bind connections and
publish. Every step is a deterministic tool call, and ByteChef holds the workflow: what you save is
what runs. If the server is not connected yet, use the `bytechef-mcp-setup` skill first.

## When to use

<!-- transport: mcp uses: general -->
Agree on a workflow's outline with the user first (what starts it, which apps it touches, what it
does with the data), then build it in small saves rather than one large definition, so each
validation round stays short. In an app repository made from the ByteChef app template, follow the
`bytechef-app-builder` skill or the repository's `AGENTS.md` instead: there the workflows are files
in the repository.
<!-- /transport -->

Use this loop whenever the user wants a ByteChef workflow created or changed: a new automation, an
extra step, a different trigger, a fixed parameter. You are the author; the server stores, validates
and runs what you write.

## Find or create the project

A workflow lives in a project. Call `listProjects` with the workspace id (and a `query` to narrow by
name) to see whether a suitable project exists. If not, create one with `createProject` in that
workspace. Keep the project id; every workflow in this build is created inside it.

## Read the build instructions

Before writing a definition, call `getWorkflowBuildInstructions`. It returns the JSON shape of a
workflow, the expression syntax for referencing earlier outputs, and guidance on filling task
parameters. Read it once per session and follow it over anything you remember from elsewhere. The
instructions may mention data-table tools, which are not available over MCP; skip those steps, or ask
the user which existing table to use.

## Look up components

Never guess a component, action or parameter name. Find the app with `searchComponents`, take a
step's exact type and parameter template from `getActionDefinition`, and find and read what starts
the workflow with `searchTriggers` and `getTriggerDefinition`.

<!-- transport: mcp uses: getComponent, searchActions, getProperties, getOutputProperty, searchTasks, getTaskDefinition, searchClusterElements, getClusterElement, getClusterElementsInstructions, getScriptCodeInstructions -->
More lookups: `getComponent` confirms a component's version and actions, and `searchActions` finds a
step. `getProperties` reads the full property tree of a nested or conditional parameter.
`getOutputProperty` shows what a step returns; reference only fields that exist. Flow control
(condition, loop, branch, parallel) comes from `searchTasks` and `getTaskDefinition`. Nested
sub-components, such as an AI Agent's model and tools, come from `searchClusterElements` and
`getClusterElement`, in the format `getClusterElementsInstructions` gives. A Script step's code
follows `getScriptCodeInstructions`.
<!-- /transport -->

Fill every required parameter whose value the user has already given. Some parameters take their
options from the user's account (a channel, a folder, a spreadsheet); their definition shows
`lookupRequired: true`. Fetch the real options with `lookupPropertyOptions`, after filling any
`lookupDependsOn` siblings it names. When the component needs a connection, pass one of the
workspace's connections in the build's environment, found with `listConnections`; a connection from
another workspace or environment is refused. Show the options to the user and use the chosen value.
If the lookup cannot run yet, ask the user for the value, or leave it empty and tell the user to pick
it in the ByteChef UI. Never invent ids.

## Create and save the workflow

Create an empty workflow in the project with `createProjectWorkflow`. Keep the `workflow_id` string
from its result, not the numeric `id`; it is the workflow id every later workflow call takes. Then
call `getWorkflow` with it to read the current definition and `version`.

Save with `updateWorkflow(workflowId, definition, version, kind?)`. It always takes the whole
definition, never a fragment, plus the `version` the definition is based on; you never compute a
version yourself. To change an existing workflow, read it with `getWorkflow`, edit the full
definition and send it back. A successful save returns the new version; use it for the next save.

`updateWorkflow` is the authoritative check:

- **Errors** block the save; nothing is stored. Fix every reported error and call it again with the
  same version.
- **Refusals** come with a reason and the problems: a workflow that changed since your `version`
  (someone edited it in ByteChef; read it again with `getWorkflow`, re-apply your edit and save
  again), a workflow that is not the project's DRAFT (the refusal names the DRAFT to update), a
  definition that breaks its `kind`'s rules, and a component the caller may not use.
- **Warnings** come back after a successful save. Typical ones are a missing connection or a
  parameter the user still has to fill. The workflow is stored; resolve the warnings next or report
  them to the user.

`kind` (`API_ENDPOINT`, `SCHEDULED` or `APP_CALLABLE`) is optional; omit it for a workflow that has
none.

`updateWorkflow` takes an `environment` (`DEVELOPMENT`, `STAGING` or `PRODUCTION`), which is the
environment validation runs in. An API key fixes it; over an OAuth sign-in ask the user and pass it.
Use the same environment for the whole build.

## Connections and test-connect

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

## Publish

A saved workflow is a draft until its project is published. When the user is happy with the
workflow, call `publishProject` with the project id and a short description of what changed. This
creates a new project version, which can then be deployed to an environment from the ByteChef UI.
Publish only when the user asks or agrees; it versions every workflow in the project.

## Code workflows

A code workflow is a project whose workflows are written as source code, in JavaScript or Python,
instead of a JSON definition. Over the MCP server ByteChef holds that source, and there is no build
step: what you save is what runs. These tools exist only on ByteChef editions that serve them.

1. Create the project with `createCodeWorkflow(workspaceId, name, language)`, with `language`
   `JAVASCRIPT` or `PYTHON`. To change an existing one, find it with `listCodeWorkflows`.
2. Read it with `getCodeWorkflowSource(projectId)`. It returns a JSON object,
   `{projectId, language, source, version}`.
3. Save the whole source with `updateCodeWorkflowSource(projectId, content, version)`, passing the
   `version` from the last `getCodeWorkflowSource`. It returns a JSON object, `{projectId, version}`;
   use that `version` for the next save.
   - A save based on a stale version is refused with a message to read the source again: someone
     changed it since you read it. Read it again with `getCodeWorkflowSource`, re-apply your edit and
     save again.
   - A source that does not load as a project definition is refused with the loader's message, and
     nothing is saved. Fix the source and save again.
   - Always send `version`. Without it the save replaces whatever the current source is, which only
     the in-editor copilot relies on.
4. Then `publishProject` and `deployProject`, as for a visual workflow.

A code project changes only through its source. Never change it with a workflow tool (`updateWorkflow`,
`createProjectWorkflow`, `deleteWorkflow`), even when a `deployProject` result lists a `draftWorkflowId` for
it: the next source save replaces that edit.

The file contract (the project object, its workflows, triggers and tasks) is the same as in the
**ByteChef Code Workflow Builder** skill.

## When to use buildWorkflow

`buildWorkflow` hands a plain-language request to an AI agent running on the ByteChef server, which
writes the workflow for you. It is for people without a coding agent: use it only when the user asks
for it, or when a large build would fill your context. It needs an AI provider configured on the
ByteChef server. If it reports that no provider is available, do not retry; author the workflow
yourself with the authoring tools. Each call is independent and re-reads the current workflow, so
restate the context it needs with every call.

## Concepts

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
