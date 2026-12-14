---
name: bytechef-code-workflow-builder
description: Use when the user asks to "build a code workflow", "write a workflow in JavaScript", "write a workflow in Python", "edit the code workflow", "create a code workflow integration", "write an Embedded automation as code", or works with ByteChef code workflow projects, Embedded code workflow integrations or Embedded automations written as code over the management MCP server. Covers writing and saving the source yourself, and when to hand the build to buildCodeWorkflow instead.
transports:
  required: [mcp]
---

# ByteChef Code Workflow Builder

## When to use

<!-- transport: mcp uses: general -->
A code workflow is a ByteChef workflow written as one JavaScript or Python source file instead of a
graph in the visual editor. It runs on the same engine, calls the same components and is deployed
and published like any other workflow. Use this skill when the user wants the workflow as code, or
already has a code workflow to change. For a workflow built from steps in the visual editor, use the
workflow builder skill.

Code workflows need an Enterprise Edition server and a tenant admin. There are three kinds:

- a code workflow project, in a workspace, which a workspace API key or a signed-in admin reaches;
- an Embedded code workflow integration, which wraps one component like any Embedded integration,
  and which only an Embedded API key, an admin API key or a signed-in admin reaches;
- an Embedded automation written as code, in the Embedded automation catalog, reached the same way.
<!-- /transport -->

## The source contract

<!-- transport: mcp uses: general -->
The server evaluates the file as a plain script, not a module, and reads the script's last
expression as the project. Get this wrong and the first save fails.

- **JavaScript:** the whole file is one parenthesized object literal, `({ ... })`. Never use
  `export`, `export default` or `module.exports`.
- **Python:** import `types` and end the file with a top-level `types.SimpleNamespace(...)`. A plain
  `dict` does not load.

The outer object has `name`, `version`, `description` and `workflows`. Everything inside
`workflows` stays a plain object or dict: each workflow has `name`, `label` and `tasks`, and each
task has `name`, `label`, an optional `connections` list and a `perform` function that takes one
argument, the task context. In `perform`:

- `context.component.<component>.<action>(input, connectionName)` calls any built-in component action;
- `context.input()` holds the workflow inputs and the output of every task that already ran;
- `context.parameters()`, `context.connection(name)` and `context.log(level, message)` do what
  their names say; the log level is one of `trace`, `debug`, `info`, `warn` or `error`.

Declare in the task's `connections` every connection name a `perform` passes, so the user can wire
it in the workflow's test configuration and deployments; an undeclared name fails at run time. A
workflow may also declare `inputs`, `outputs` and `triggers`; triggers name a component trigger, such
as `schedule/v1/interval`, and are not code. Group independent tasks with `type: "parallel"` or
`type: "forkJoin"` rather than starting threads, which the sandbox forbids. Never write workflow
expressions or `fromAi(...)` inside a `perform`; it is plain code.

The project `name` is fixed when the project is created: keep the same `name` in every save, or the
save is refused. An Embedded automation is the exception: there a changed `name` renames the
automation the product's users see, so change it only when the user asks for that.
<!-- /transport -->

## Look up the components you call

<!-- transport: mcp uses: searchComponents, getActionDefinition -->
Find each component action a `perform` calls with `searchComponents` and `getActionDefinition`, and
pass only the input properties the action defines. The component and action names in
`context.component.<component>.<action>` are the ones these tools return.
<!-- /transport -->

## Build a code workflow project

<!-- transport: mcp uses: listCodeWorkflows, getCodeWorkflowSource, createCodeWorkflow, updateCodeWorkflowSource -->
1. To change an existing project, find it with `listCodeWorkflows` and read its source with
   `getCodeWorkflowSource`. To start a new one, call `createCodeWorkflow` with a name and a language,
   `JAVASCRIPT` or `PYTHON`; lowercase letters, digits and hyphens make a safe name. With a
   workspace API key the project lands in the key's workspace; otherwise pass the `workspaceId`.
2. Write the whole source and save it with `updateCodeWorkflowSource`. The save compiles the source
   first: if it reports an error, nothing was saved, so fix the source and save again until it
   succeeds.
3. A save changes only the draft. Tell the user the change still needs publishing to reach the
   project's deployments.
<!-- /transport -->

<!-- transport: mcp uses: publishProject -->
To release the draft, call `publishProject` with the project's id. Publishing creates a new version;
confirm with the user first.
<!-- /transport -->

## Build an Embedded code workflow integration

<!-- transport: mcp uses: listIntegrationCodeWorkflows, getIntegrationCodeWorkflowSource, createIntegrationCodeWorkflow, updateIntegrationCodeWorkflowSource -->
1. Find an existing one with `listIntegrationCodeWorkflows` and read its source with
   `getIntegrationCodeWorkflowSource`. To start a new one, call `createIntegrationCodeWorkflow` with
   the name of the component the integration wraps and a language, `JAVASCRIPT` or `PYTHON`.
2. Write the whole source and save it with `updateIntegrationCodeWorkflowSource`. The save compiles
   it first: on an error nothing was saved, so fix it and save again.
3. A save changes only the draft.
<!-- /transport -->

<!-- transport: mcp uses: publishIntegration -->
To release the draft to the product's users, call `publishIntegration` with the integration's id.
Publishing creates a new version; confirm with the user first.
<!-- /transport -->

## Build an Embedded automation as code

<!-- transport: mcp uses: listEmbeddedAutomationCodeWorkflows, getEmbeddedAutomationCodeWorkflowSource, createEmbeddedAutomationCodeWorkflow, updateEmbeddedAutomationCodeWorkflowSource -->
1. Find an existing one with `listEmbeddedAutomationCodeWorkflows` and read its source with
   `getEmbeddedAutomationCodeWorkflowSource`. To start a
   new one, call `createEmbeddedAutomationCodeWorkflow` with a name and a language, `JAVASCRIPT` or
   `PYTHON`.
2. Write the whole source and save it with `updateEmbeddedAutomationCodeWorkflowSource`. The save
   compiles it first: on an error nothing was saved, so fix it and save again.
3. A save changes only the draft.
<!-- /transport -->

<!-- transport: mcp uses: publishEmbeddedAutomation -->
To release the draft to the product's users, call `publishEmbeddedAutomation` with the automation's
id. Publishing creates a new version; confirm with the user first.
<!-- /transport -->

## When to use buildCodeWorkflow

<!-- transport: mcp uses: buildCodeWorkflow -->
`buildCodeWorkflow` hands a plain-language request for a code workflow project to an AI agent
running on the ByteChef server, which writes and saves the source for you. Use it only when the user
asks for it, or when a large build would fill your context. It needs an AI provider configured on
the ByteChef server. If it reports that no provider is available, do not retry; write the source
yourself. Each call is independent, so restate the context it needs. It builds code workflow
projects only, not Embedded code workflow integrations or Embedded automations.
<!-- /transport -->
