---
name: bytechef-embedded-integration-builder
description: Use when the user asks to "build an integration in ByteChef Embedded", "add a workflow to my integration", "edit an integration workflow", "publish the integration", or works with ByteChef Embedded integrations over the management MCP server. Covers authoring integration workflows yourself, step by step, without an AI provider on the ByteChef server.
transports:
  required: [mcp]
---

# ByteChef Embedded Integration Builder

## When to use

<!-- transport: mcp uses: general -->
ByteChef Embedded lets a SaaS product offer integrations to its own customers. An integration wraps
one component (for example Slack) and owns integration workflows; the product's users enable it and
connect their own accounts. Use this skill for integrations and their workflows. Automation projects,
including the Embedded automation catalog, are a different product area with their own tools and
skills; do not mix them.

The integration tools need an Enterprise Edition server and an Embedded role that permits the action.
Connect as a signed-in user, with an Embedded API key or with an admin API key. An Embedded API key fixes the environment and
reaches only the Embedded integration and automation tools and the component, task and documentation
lookups.
<!-- /transport -->

## Find or create the integration

<!-- transport: mcp uses: listIntegrations, searchIntegrations, getIntegration, createIntegration -->
Call `listIntegrations` or `searchIntegrations` to find an existing integration, and `getIntegration`
for its details. To start a new one, call `createIntegration` with the name and version of the component it
wraps, such as `slack`.
<!-- /transport -->

## Read the build instructions and look up components

<!-- transport: mcp uses: getWorkflowBuildInstructions, searchComponents, getActionDefinition, getTriggerDefinition, searchTasks, getTaskDefinition -->
Call `getWorkflowBuildInstructions` before writing a definition: the format is the same as for
automation workflows. Look up every component action, trigger and task you use with
`searchComponents`, `getActionDefinition`, `getTriggerDefinition`, `searchTasks` and
`getTaskDefinition`, and set only the properties they define.
<!-- /transport -->

## Create and save the integration workflow

<!-- transport: mcp uses: createIntegrationWorkflow, listIntegrationWorkflows, getIntegrationWorkflow, updateIntegrationWorkflow -->
1. `createIntegrationWorkflow` with the integration id and a first definition. It validates the
   definition before saving: if it reports errors, nothing was saved, so fix them and call it again.
2. To change a workflow, `getIntegrationWorkflow` (find it with `listIntegrationWorkflows`,
   which returns ids and names, not definitions), then
   `updateIntegrationWorkflow` with the version it returned. For parameters of existing nodes, or to
   add, replace or remove tasks or cluster elements, read only the outline (`view: "OUTLINE"`) or the
   nodes (`nodeNames`) and pass `operations`: `SET_PARAMETERS` with `values` by parameter path,
   `DELETE_PARAMETERS` with `paths` or `REMOVE_NODE`, each with the `node`, `PUT_TASK` with the `task`
   and, for a new one, its `position` (`after`, `before`, or `parent` and `slot`), or
   `PUT_CLUSTER_ELEMENT` with the `node` that holds it, its `clusterElementType` (`model`, `tools`, ...)
   and the `element`.
   For every other change, edit and send the whole definition. A stale version is refused; read the
   workflow again and reapply the change.
3. Both tools validate in an environment. An Embedded API key fixes it; when signed in, ask the user
   which environment to use and pass it as `environment`.
<!-- /transport -->

## Publish

<!-- transport: mcp uses: publishIntegration -->
Call `publishIntegration` when the user wants the integration's current workflows released to their
customers. Publishing creates a new version; confirm with the user first.
<!-- /transport -->

## When to use buildEmbeddedIntegrationWorkflow

<!-- transport: mcp uses: buildEmbeddedIntegrationWorkflow -->
`buildEmbeddedIntegrationWorkflow` hands a plain-language request to an AI agent running on the ByteChef
server, which writes the integration workflow for you. Use it only when the user asks for it, or when
a large build would fill your context. It needs an AI provider configured on the ByteChef server. If
it reports that no provider is available, do not retry; author the workflow yourself with the tools
above. Each call is independent and re-reads the current workflow, so restate the context it needs.
<!-- /transport -->
