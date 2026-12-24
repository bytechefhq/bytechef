---
name: bytechef-embedded-automation-builder
description: Use when the user asks to "build an Embedded automation", "add a workflow to the automation catalog", "edit an Embedded automation workflow", "publish the Embedded automation", or works with the ByteChef Embedded automation catalog over the management MCP server. Covers authoring Embedded automation workflows yourself, step by step, without an AI provider on the ByteChef server.
transports:
  required: [mcp]
---

# ByteChef Embedded Automation Builder

## When to use

<!-- transport: mcp uses: general -->
ByteChef Embedded lets a SaaS product offer ready-made automations to its own customers. An
Embedded automation is an automation project in the Embedded automation catalog: an admin builds its
workflows and publishes it, and the product's users run it from the Automation Hub with their own
connections. Use this skill for those automations and their workflows.

Embedded automations are not workspace projects: the automation project tools do not reach them,
and these tools do not reach workspace projects. Embedded integrations, which wrap one component,
have their own skill.

The Embedded automation tools need an Enterprise Edition server and an Embedded role that permits the
action. Listing and creating automation workflows need a tenant admin, so those tools are missing for
anyone else. Connect as a signed-in user, with an Embedded API key or with an admin API key. An
Embedded API key fixes the environment and reaches only the Embedded integration and automation tools and the component, task
and documentation lookups.
<!-- /transport -->

## Find or create the automation

<!-- transport: mcp uses: listEmbeddedAutomations, getEmbeddedAutomation, createEmbeddedAutomation -->
Call `listEmbeddedAutomations` to find an existing automation, and `getEmbeddedAutomation` for its
publication state. To start a new one, call `createEmbeddedAutomation` with a name and a short
description. Its id is the `projectId` the workflow tools take.
<!-- /transport -->

## Read the build instructions and look up components

<!-- transport: mcp uses: getWorkflowBuildInstructions, searchComponents, getActionDefinition, getTriggerDefinition, searchTasks, getTaskDefinition -->
Call `getWorkflowBuildInstructions` before writing a definition: the format is the same as for
automation workflows. Look up every component action, trigger and task you use with
`searchComponents`, `getActionDefinition`, `getTriggerDefinition`, `searchTasks` and
`getTaskDefinition`, and set only the properties they define.
<!-- /transport -->

<!-- transport: mcp uses: listEmbeddedAutomationCodeWorkflows -->
An automation that `listEmbeddedAutomationCodeWorkflows` lists is written as one JavaScript or Python
source file. Change it with the code workflow builder skill, not with the workflow tools below.
<!-- /transport -->

## Create and save the automation workflow

<!-- transport: mcp uses: createEmbeddedAutomationWorkflow, listEmbeddedAutomationWorkflows, getEmbeddedAutomationWorkflow, updateEmbeddedAutomationWorkflow -->
1. `createEmbeddedAutomationWorkflow` with the automation's `projectId` and a first definition. It
   validates the definition before saving: if it reports errors, nothing was saved, so fix them and
   call it again.
2. To change a workflow, `getEmbeddedAutomationWorkflow` (find it with
   `listEmbeddedAutomationWorkflows`), then `updateEmbeddedAutomationWorkflow` with the version it
   returned. For parameters of existing nodes, or to add, replace or remove tasks or cluster
   elements, read only the outline (`view: "OUTLINE"`) or the nodes (`nodeNames`) and pass `operations`: `SET_PARAMETERS` with
   `values` by parameter path, `DELETE_PARAMETERS` with `paths` or `REMOVE_NODE`, each with the `node`,
   `PUT_TASK` with the `task` and, for a new one, its `position` (`after`, `before`, or `parent` and `slot`),
   or `PUT_CLUSTER_ELEMENT` with the `node` that holds it, its `clusterElementType` (`model`, `tools`, ...)
   and the `element`.
   For every other change, edit and send the whole definition. A stale version is refused; read the
   workflow again and reapply the change.
3. Both tools validate in an environment. An Embedded API key fixes it; when signed in, ask the user
   which environment to use and pass it as `environment`.
<!-- /transport -->

## Publish

<!-- transport: mcp uses: publishEmbeddedAutomation -->
Call `publishEmbeddedAutomation` when the user wants the automation's current workflows released to
their customers. Publishing creates a new version; confirm with the user first.
<!-- /transport -->

## When to use buildEmbeddedAutomationWorkflow

<!-- transport: mcp uses: buildEmbeddedAutomationWorkflow -->
`buildEmbeddedAutomationWorkflow` hands a plain-language request to an AI agent running on the
ByteChef server, which writes the workflow for you inside the one automation you name as
`projectId`. Use it only when the user asks for it, or when a large build would fill your context.
It needs an AI provider configured on the ByteChef server. If it reports that no provider is
available, do not retry; author the workflow yourself with the tools above. Each call is independent
and re-reads the current workflow, so restate the context it needs.
<!-- /transport -->
