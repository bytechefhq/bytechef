---
title: "Example: Deploy Apps with Floo"
description: Connect an AI Agent to Floo's remote MCP server with the MCP Client tool, so the agent can create, deploy and inspect production web apps.
---

**Floo** is a platform that runs agents' web apps in production: hosting, Postgres, sign-in for people and agents, scheduled jobs, file storage, secrets and logs, managed through MCP. Its MCP server is remote, at `https://api.getfloo.com/mcp`, over Streamable HTTP, so a ByteChef **AI Agent** can use it as a tool source with the built-in [MCP Client](/reference/components/mcp-client_v1) component, with no Floo component to install. This page is a worked example: an agent that creates and deploys an app on Floo. For how to attach tools in general, see [Creating an AI Agent](/platform/automation/build/workflows/ai/agent#creating-an-ai-agent).

---

## Step 1: Get a Floo API key

1. Sign in to Floo and create an API key for the organization that should own the apps.
2. Keep the key at hand for the connection in Step 3. In your own scripts and configuration, the key is conventionally held in the `FLOO_KEY` environment variable.

Floo also supports OAuth, so you can choose **OAuth2 (PKCE)** instead of a key in Step 3 and sign in when ByteChef prompts you.

## Step 2: Add the MCP Client tool to an AI Agent

1. Open a workflow in the **Workflow Editor** and add an **AI Agent** node, with a **Model** attached.
2. In the agent's **Tools** slot, click **Add Tool** and pick **MCP Client**.
3. Set **Tools** to **Include** and select only the Floo tools the agent needs, for example `list_apps`, `create_app` and `plan_deploy`. A short tool list keeps the model's choices reliable; you can widen it later.

## Step 3: Create the Floo connection

The MCP Client tool needs a connection to the Floo server:

| Property | Value |
|---|---|
| **Server URL** | `https://api.getfloo.com/mcp` |
| **Transport Type** | `HTTP Streamable` |
| **Authorization** | **Bearer Token**, with **Token** set to your Floo API key (the value of `FLOO_KEY`) |

With **OAuth2 (PKCE)** instead, leave the **Authorization URL** and **Token URL** empty: ByteChef discovers Floo's authorization server from the server URL, as described in the [MCP Client reference](/reference/components/mcp-client_v1).

## Step 4: Test the agent

Send the agent a prompt that uses the Floo tools, for example:

> List my Floo apps. Then create a new app called `status-page`, plan a deploy for it, and tell me the deploy plan before you run anything else.

The agent calls `list_apps`, `create_app` and `plan_deploy` on the Floo server and reports the results in the conversation. Each call is a row of its own under the agent's task row, like any other tool call; see [Seeing which tools ran](/platform/automation/build/workflows/ai/agent#seeing-which-tools-ran). To require a human decision before a deploy runs, put the MCP Client tool inside an **Approval Gate Tool**; see [Agent Utils Tools](agent-utils).

## Calling a Floo tool from a workflow step

Outside an agent, the MCP Client **Call Tool** action calls one Floo tool with arguments you set. For example, listing the apps in an organization:

```json
{
  "label": "Call Tool",
  "name": "callTool",
  "parameters": {
    "toolName": "list_apps",
    "toolArguments": {}
  },
  "type": "mcpClient/v1/callTool"
}
```

The action uses the same Floo connection as above. Its output is dynamic and depends on the tool called.

---

## Related

- [AI Agent](/platform/automation/build/workflows/ai/agent)
- [MCP Client component reference](/reference/components/mcp-client_v1)
- [MCP Servers](/platform/automation/deploy/mcp-servers), for serving remote MCP tools, including Floo's, through your own ByteChef MCP server
- Floo MCP guide: [getfloo.com/docs/guides/mcp](https://getfloo.com/docs/guides/mcp)
