# Playwright Test Utilities and Fixtures

This directory contains reusable utilities and fixtures for Playwright E2E tests, following the pattern where fixtures are independent and combined using `mergeTests` in test files.

## Utilities

### Authentication

- **`utils/login.ts`**: Login/logout utilities
    - `login(page, email, password, rememberMe?)`: Logs in a user
    - `logout(page)`: Logs out the current user
- **`utils/auth.ts`**: Authentication utilities
    - `ensureAuthenticated(page)`: Ensures user is logged in (checks if already authenticated)

### Projects and Workflows

- **`utils/projects.ts`**: Project and workflow creation utilities
    - `createProject(page, projectName?)`: Creates a new project and returns `{id, name}`
        - `createWorkflow(page, projectId, workflowName?)`: Creates a workflow in a project and returns `{projectId, workflowId, workflowName}`
        - `createProjectWithWorkflow(page, projectName?, workflowName?)`: Creates both project and workflow in one call

## Fixtures

Fixtures are **independent** and should be combined using `mergeTests` in test files. Each fixture provides specific fixtures that can be merged together.

### Login Fixture

Provides an authenticated page. This is a function:

```typescript
import {loginTest} from '../fixtures';

// loginTest() returns a test object with authenticatedPage fixture
```

### Project Fixture

Provides a pre-created project (automatically cleaned up after test):

```typescript
import {projectTest} from '../fixtures';

// projectTest provides: project fixture
// Requires: page (should be authenticated via loginTest when merged)
```

### Workflow Fixture

Provides a pre-created workflow (automatically cleaned up after test):

```typescript
import {workflowTest} from '../fixtures';

// workflowTest provides: workflow fixture
// Requires: page and project (use with loginTest() and projectTest via mergeTests)
```

### Selectable Index Workflow Fixture

Imports `selectableIndexWorkflow.json` instead of `sampleWorkflow.json`. Its `var_1` node holds a three
item array, an array of objects with a nested array, and an array longer than the fifty rows the data
pill array index picker lists:

```typescript
import {importSelectableIndexWorkflowTest} from '../fixtures';

// importSelectableIndexWorkflowTest provides: workflow fixture
// Requires: page and project (use with loginTest() and projectTest via mergeTests)
```

### Property Mentions Workflow Fixture

Imports `propertyMentionsWorkflow.json`. Its `propertyTesting_1` node stores text values that mix markup with
data pills: angle brackets around a `${var_1.String}` pill, and a bracketed pill path holding an ampersand
(`${var_1['Q&A']}`):

```typescript
import {importPropertyMentionsWorkflowTest} from '../fixtures';

// importPropertyMentionsWorkflowTest provides: workflow fixture
// Requires: page and project (use with loginTest() and projectTest via mergeTests)
```

### Property Formula Modes Workflow Fixture

Imports `propertyFormulaModesWorkflow.json`. Its `var_1` node exposes `Flag`, `Number` and `String` data pills. Its
`propertyTesting_1` node stores a legacy number value that mixes a pill with text (`numberMinNumPrecision`:
`${var_1.Number} ms`) and an object holding one entry (`objectNoPredefinedProperties`):

```typescript
import {importPropertyFormulaModesWorkflowTest} from '../fixtures';

// importPropertyFormulaModesWorkflowTest provides: workflow fixture
// Requires: page and project (use with loginTest() and projectTest via mergeTests)
```

### Data Sync Fixture

Creates a Postgres schema and a PostgreSQL connection to it, and removes both with every deployment made through
`deploy`. The specs need the `psql` client and skip themselves when it cannot reach the database. It defaults to the
Postgres of `server/docker-compose.dev.infra.yml`; `PLAYWRIGHT_DB_HOST`, `PLAYWRIGHT_DB_PORT`, `PLAYWRIGHT_DB_USER`,
`PLAYWRIGHT_DB_PASSWORD` and `PLAYWRIGHT_DB_NAME` override that. The server must reach it at the same host and port:

```typescript
import {dataSyncTest} from '../fixtures';

// dataSyncTest provides: dataSyncs fixture (connection, create, deploy, schema, workspaceId)
// Requires: page and project (use with loginTest() and projectTest via mergeTests)
// Request authenticatedPage before dataSyncs, so that loginTest() signs in first
```

### API Connectors

`tests/api-connectors/` needs an Enterprise Edition server that can reach `127.0.0.1` of the machine running
Playwright: the workflow test lets a connector call a small HTTP server inside the test. Outside the `dev` profile,
start the server with `BYTECHEF_COMPONENT_HTTP_ALLOWED_PRIVATE_HOSTS=localhost,127.0.0.1`.

- `apiConnectors.spec.ts` covers the settings pages, a connector running in a deployed workflow, and a user without
  the admin role.
- `apiConnectorTools.spec.ts` covers the management MCP tools, the AI Hub tools with a scripted model, and the AI
  wizard. The wizard reads its documentation from the test as well, so that test skips itself unless the server runs
  with `BYTECHEF_AI_AGENT_UTILS_ALLOWED_PRIVATE_HOSTS=127.0.0.1`. The generation uses the AI provider of the
  Production environment.
- `apiConnectorLogins.spec.ts` imports a connector for each kind of login and checks what its requests carry. The
  OAuth2 tokens come from the test's own HTTP server.
- `apiConnectorEditor.spec.ts` covers the endpoint form, the YAML tab, and a document with several servers.
- `componentInUse.spec.ts` disables and deletes an API connector and a custom component that a workflow uses, and
  opens the runs of that workflow. It does the same for an embedded integration.
- `apiConnectorAi.spec.ts` covers endpoint instructions, a failed generation, the Copilot panel, and the generation
  tools of the management MCP server and the AI Hub, all with a scripted model. It needs the same
  `BYTECHEF_AI_AGENT_UTILS_ALLOWED_PRIVATE_HOSTS` setting.

### AI Hub Tool Search

`tests/ai-hub/aiHubToolSearch.spec.ts` skips itself unless the server runs with tool search turned on. It needs no real
embedding provider: `utils/scriptedEmbeddings.ts` answers like Ollama, with vectors made from the words of the text.
Start it before the server, because the server embeds the documentation while it starts:

```bash
node test/playwright/utils/scriptedEmbeddings.ts 11939
```

Start the server with these variables, and with a pgvector database that holds no embeddings from another model:

```bash
BYTECHEF_AI_VECTORSTORE_PGVECTOR_URL=jdbc:postgresql://localhost:5433/bytechef_e2e_vectorstore
BYTECHEF_AI_COPILOT_EMBEDDING_PROVIDER=OLLAMA
BYTECHEF_AI_PROVIDER_OLLAMA_URL=http://127.0.0.1:11939
BYTECHEF_AI_PROVIDER_EMBEDDING_OLLAMA_OPTIONS_MODEL=scripted-embedding:latest
```

A server with the `dev` profile stores vectors of 768 numbers, but the scripted ones have 1536. Start it with
`--bytechef.ai.vectorstore.pgvector.dimensions=1536` too, and with an empty pgvector database, or no tool is indexed.

## Usage Pattern

The key pattern is to use `mergeTests` at the top of your test file to combine independent fixtures:

```typescript
import {expect, mergeTests} from '@playwright/test';
import {loginTest, projectTest, workflowTest} from '../fixtures';

// Export merged test at the top level
export const test = mergeTests(loginTest(), projectTest);

test.describe('My Test Suite', () => {
    test.beforeEach(async ({authenticatedPage}) => {
        // Setup code
    });

    test('my test', async ({authenticatedPage, project}) => {
        // Has authenticatedPage from loginTest() and project from projectTest
        await authenticatedPage.goto(`/automation/projects/${project.id}`);
    });
});
```

## Usage Examples

### Example 1: Test with Authentication Only

```typescript
import {expect, mergeTests} from '@playwright/test';
import {loginTest} from '../fixtures';

export const test = mergeTests(loginTest());

test('test with authentication', async ({authenticatedPage}) => {
    await authenticatedPage.goto('/some-page');
    await expect(authenticatedPage).toHaveURL(/\/some-page/);
});
```

### Example 2: Test with Authentication and Project

```typescript
import {expect, mergeTests} from '@playwright/test';
import {loginTest, projectTest} from '../fixtures';

export const test = mergeTests(loginTest(), projectTest);

test('test with project', async ({authenticatedPage, project}) => {
    await authenticatedPage.goto(`/automation/projects/${project.id}`);
    await expect(authenticatedPage.getByText(project.name)).toBeVisible();
});
```

### Example 3: Test with All Fixtures

```typescript
import {expect, mergeTests} from '@playwright/test';
import {loginTest, projectTest, workflowTest} from '../fixtures';

export const test = mergeTests(loginTest(), projectTest, workflowTest);

test.describe('Workflow Tests', () => {
    test('test workflow editor', async ({authenticatedPage, project, workflow}) => {
        await authenticatedPage.goto(`/automation/projects/${project.id}/project-workflows/${workflow.workflowId}`);
        await expect(authenticatedPage.getByText(workflow.workflowName)).toBeVisible();
    });
});
```

### Example 4: Custom Fixture with mergeTests

```typescript
import {expect, mergeTests, test as base} from '@playwright/test';
import {loginTest, projectTest} from '../fixtures';

// Create a custom fixture
const customFixture = base.extend({
    customData: async ({page}, use) => {
        const data = {timestamp: Date.now(), value: 'test'};
        await use(data);
    },
});

// Merge custom fixture with others
export const test = mergeTests(loginTest(), projectTest, customFixture);

test('test with custom data', async ({authenticatedPage, project, customData}) => {
    expect(customData.value).toBe('test');
    await authenticatedPage.goto(`/automation/projects/${project.id}`);
});
```

### Example 5: Using Utilities Directly (for creation tests)

For tests that test creation flows themselves, use utilities directly:

```typescript
import {expect, test} from '@playwright/test';
import {ensureAuthenticated} from '../utils/auth';
import {createProject, createWorkflow} from '../utils/projects';

test('should create a project', async ({page}) => {
    await ensureAuthenticated(page);
    const project = await createProject(page, 'My Project');
    // Test creation logic
    // Cleanup
});
```

## Best Practices

1. **Fixtures are independent** - Each fixture is standalone and doesn't extend others
2. **Use `mergeTests` in test files** - Always combine fixtures using `mergeTests` at the top of test files
3. **Export merged test** - Use `export const test = mergeTests(...)` pattern
4. **`loginTest()` is a function** - Call it when merging: `mergeTests(loginTest(), ...)`
5. **Use utilities for creation tests** - Tests that validate creation flows should use utilities directly
6. **Fixtures auto-cleanup** - Resources created via fixtures are automatically cleaned up
7. **No `.extend()` in test files** - Only use `.extend()` when creating custom fixtures within a test file

## Fixture Architecture

Fixtures are structured as:

- **`loginTest()`** - Function that returns a test object with `authenticatedPage` fixture
- **`projectTest`** - Independent test object with `project` fixture (requires authenticated page)
- **`workflowTest`** - Independent test object with `workflow` fixture (requires project)

All fixtures are independent and can be combined in any order via `mergeTests`.

## MCP Authentication Specs

`tests/mcp/` covers the authentication cases of the management, automation and embedded MCP servers, the A2A
servers and the built-in OAuth2 authorization server. Each test title starts with the case id posted on its
ticket (#2197, #6139, #2446, #3213, #6140). The worker-scoped `mcpAuthenticationTest` fixture
(`fixtures/mcpAuthentication.ts`) creates two workspaces, the servers, API keys, signing keys and connected users
through the API and deletes them again when the worker ends. OAuth2 tokens are obtained the way an MCP client
obtains them: dynamic client registration and PKCE over HTTP, sign-in and consent in the browser.

The server must run the Enterprise Edition with the embedded authorization server enabled and its own issuer
trusted:

```
BYTECHEF_OAUTH2_AUTHORIZATION_SERVER_ENABLED=true
BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_SELF=true
BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_URI=<public URL>
BYTECHEF_OAUTH2_RESOURCE_SERVER_ISSUERS_0_TENANT_CLAIM=tenant_id
BYTECHEF_PUBLIC_URL=<public URL>
```

| Variable                                                     | Default                         | Purpose                                                                     |
| ------------------------------------------------------------ | ------------------------------- | --------------------------------------------------------------------------- |
| `PLAYWRIGHT_BASE_URL`                                        | `http://127.0.0.1:5173`         | Where requests are sent                                                     |
| `BYTECHEF_E2E_PUBLIC_URL`                                    | `PLAYWRIGHT_BASE_URL`           | `BYTECHEF_PUBLIC_URL` of the server; discovery and token audiences name it  |
| `BYTECHEF_E2E_ADMIN_EMAIL` / `BYTECHEF_E2E_ADMIN_PASSWORD`   | `admin@localhost.com` / `admin` | A tenant admin; on a multi-tenant server use an admin of a tenant           |
| `BYTECHEF_E2E_EDITOR_EMAIL` / `BYTECHEF_E2E_EDITOR_PASSWORD` | -                               | An `EDITOR` of `BYTECHEF_E2E_MEMBER_WORKSPACE_ID` who is not a tenant admin |
| `BYTECHEF_E2E_VIEWER_EMAIL` / `BYTECHEF_E2E_VIEWER_PASSWORD` | -                               | A `VIEWER` of `BYTECHEF_E2E_MEMBER_WORKSPACE_ID` who is not a tenant admin  |
| `BYTECHEF_E2E_MEMBER_WORKSPACE_ID`                           | -                               | Used as workspace W1 when the member variables are set                      |

Without the member variables the cases that need a workspace member are skipped. On a multi-tenant server a
member signs in only when their login equals their email (#6334). The three audit cases are
`fixme`: no API exposes the persisted audit events. On a multi-tenant server the API cannot delete OAuth2
clients, so the clients the run registers stay behind (their grants are revoked).

```bash
npx playwright test test/playwright/tests/mcp --workers=1
```

## MCP App Specs

`tests/mcp/mcpApps.spec.ts` calls the management MCP tools that have a viewer and renders each viewer with the tool's
real result: workflow, execution, API collection, AI Agent, data table, file, code workflow and custom component.
`utils/mcpAppHost.ts` (`renderMcpApp`) stands in for the MCP client: it loads the viewer in a sandboxed frame and
answers its `ui/*` messages.

The server serves the viewers from its classpath, so build them before the server or the tests skip:

```bash
cd client
for viewer in workflow-editor workflow-execution-viewer api-collection-viewer ai-agent-viewer data-table-viewer \
    file-viewer code-workflow-viewer custom-component-viewer app-viewer; do npm run "build:mcp-$viewer"; done
cd .. && ./gradlew :server:apps:server-app:classes
```

## Approval Specs

The specs in `tests/approvals` call some server paths directly, not through the client: webhooks, the channel
interactivity callbacks and the approval short-token endpoint. They read the server from `BYTECHEF_SERVER_URL`.
Outside the `dev` profile, start the server with `BYTECHEF_COMPONENT_HTTP_ALLOWED_PRIVATE_HOSTS=localhost,127.0.0.1`.

| Variable                | Default                 | Purpose                                                                      |
| ----------------------- | ----------------------- | ---------------------------------------------------------------------------- |
| `BYTECHEF_SERVER_URL`   | `http://localhost:9555` | The server the client proxies to; required when `PLAYWRIGHT_BASE_URL` is set |
| `MAILPIT_URL`           | `http://localhost:8025` | Mailpit, which receives the approval mails                                   |
| `MAILPIT_SMTP_PORT`     | `1025`                  | The SMTP port on localhost the approval mails are sent to                    |
| `OPENAI_API_KEY`        | -                       | Runs the AI agent cases, which call gpt-4o-mini                              |
| `PLAYWRIGHT_SLOW`       | -                       | `1` runs the sweep and one-hour expiry cases                                 |
| `BYTECHEF_MULTI_TENANT` | -                       | `true` runs the cross-tenant cases against a multi-tenant server             |

When `PLAYWRIGHT_BASE_URL` is set and `BYTECHEF_SERVER_URL` is not, the approval utilities stop with an error instead
of falling back to `localhost:9555`, so a run against one client never sends its server calls to another server.

## Agent Rule Specs

`tests/agent-rules` covers agent rules (`component_rule`) on both levels: the organization page (Settings → AI →
Agents → Agent Rules) and the workspace page (Current Workspace → AI → Agents → Agent Rules). They need an EE server.

- **`agentRulesPages.spec.ts`** drives both pages. It turns `ff-7980` on, so only the redesigned pages are covered.
- **`agentRuleEnforcement.spec.ts`** deploys workflows with an AI Agent and checks what a rule does to a real tool call:
  block, approval, tag, strict and observe mode.
- **`agentRuleTools.spec.ts`** covers the rule tools of the management MCP server and the default AI Hub approvals.

No model key is needed. `utils/scriptedModel.ts` starts a small HTTP server that speaks the Ollama chat API, asks for
one tool call, and also receives that call. The ByteChef server must be able to reach it on `127.0.0.1`.
Outside the `dev` profile, start the server with `BYTECHEF_COMPONENT_HTTP_ALLOWED_PRIVATE_HOSTS=localhost,127.0.0.1`.

`fixtures/agentRules.ts` (`agentRulesTest`) creates the workspaces, rules and deployments of a test and removes them.
Each test matches its rules on its own marker in the request URI, so organization rules do not affect other tests. One
test turns on observe mode in the organization default and restores it at the end.

Start the server with `BYTECHEF_AUDIT_ENABLED=true` to check the audit events too. Without it those checks are skipped,
and each affected test says so in an `audit` annotation.

## AI Agent Specs

`tests/agents` covers standalone AI agents, from building one to using its deployment.

- **`aiAgentByHand.spec.ts`** builds an agent on its page with every element set by hand, tests, publishes and deploys
  it, and approves its tool call in an AI Hub chat.
- **`aiAgentApprovalTask.spec.ts`** covers agents with nobody to ask: one called by a workflow and one on a schedule.
  Their approvals land in Approval Tasks. The scheduled one waits for a run, so it takes up to a minute.
- **`aiAgentApprovalRecovery.spec.ts`** reloads a waiting chat and loses a decision, which must open the card again.
- **`aiAgentMcpServerPicker.spec.ts`** adds known and custom MCP servers as tools, with a mocked catalog.
- **`aiAgentManagementMcp.spec.ts`** builds, deploys and upgrades agents with the management MCP tools.
- **`aiAgentLifecycleLive.spec.ts`** does the same from prompts, in the AI Hub and over the management MCP server.
- **`tests/promotion/aiAgentPromotion.spec.ts`** checks the warnings about a missing data table and knowledge base.

Only the `*Live` specs need a model key. The others use `fixtures/scriptedAgents.ts` (`scriptedAgentsTest`), which gives
a test its own project, a scripted model that always calls the addition tool, and `createAdder`, `createProject` and
`deploy`. It removes the deployments, projects, chats and connection afterwards. Each test adds a random number, so
tests that run at the same time do not mistake each other's approvals for their own.

`aiAgentCall.spec.ts` covers the Call AI Agent step of a workflow: an agent keeps its own memory, apart from other agents
and from editor runs, and the editor says so when the called agent has no model. An agent made with `createListener`
repeats every user message it was sent, so a leaked conversation shows up in its reply.

`tests/copilot/copilotAgents.spec.ts`, `tests/ai-hub/aiHubAgent.spec.ts` and `tests/data-syncs/dataSyncCopilot.spec.ts` run
the Copilots and the AI Hub on the real server with a scripted model. `fixtures/scriptedAssistant.ts`
(`scriptedAssistantTest`) points the Ollama provider at that model and puts the old setting back afterwards. Request
`authenticatedPage` before `scriptedAssistant`, so that `loginTest()` signs in first.

`tests/copilot/unavailableTools.spec.ts` uses the same fixture for a model that calls tools the chat does not have: a batch
with such a tool changes nothing, a turn that keeps calling one stops with a readable message, and a specialist of the
AI Hub goes on. `callToolsTogether` of the scripted model puts several calls into one answer.

## App Specs

`tests/apps` covers the apps of a project, and runs in Chromium, Firefox and WebKit. It needs an EE server. The specs that
build an app from a chat are:

- **`byteChefAppBuilder.spec.ts`** builds, changes, publishes and deploys apps in the AI Hub with a scripted model, and
  uses the result as a second person in Production. No model key is needed. The tools and the preview are the real ones.
- **`byteChefAppBuilderLive.spec.ts`** sends one sentence to a real model, asks for one change and for publishing, and
  then checks the app, not the way the model got there. It is tagged `@live` and skips unless `PLAYWRIGHT_LIVE=1`.
  `PLAYWRIGHT_LIVE_REHEARSAL` runs the same spec without a model: `utils/recordedAssistant.ts` answers with the tool
  calls a real model once sent (`fixtures/apps/equipmentRequestsCalls.json`). `recorded` includes its wrong publish calls,
  `corrected` leaves them out. The server needs tool search, see **AI Hub Tool Search**, also for the `dev`
  profile. Run it before a paid run.
  `PLAYWRIGHT_LIVE_APP=damageReports` sends two other fixed sentences instead: a page with photos, and then a file that
  everyone can save. There are no recorded calls for them, so a rehearsal skips that test. Any other value stops the run.

`pages/byteChefAppBuilderPage.ts` scripts one tool call per message. The messages of one chat must differ. Click a button
inside an app with `clickWhenPointerArrives`: a browser sends the mouse to the page around a new frame for a moment.

| Variable                                        | Default                  | Purpose                                                                               |
| ----------------------------------------------- | ------------------------ | ------------------------------------------------------------------------------------- |
| `PLAYWRIGHT_DB_HOST`, `PLAYWRIGHT_DB_PORT`, ... | the dev infra Postgres   | One builder test changes rows with `psql`; without host, port and name it skips       |
| `PLAYWRIGHT_DB_NAME`                            | none                     | The database of the server, for that test only; the other specs default to `postgres` |
| `PLAYWRIGHT_MAILPIT_URL`                        | `http://localhost:8025`  | Mailpit, for the specs that invite a user                                             |
| `PLAYWRIGHT_SECOND_USER_EMAIL`, `..._PASSWORD`  | `user@localhost.com`     | The second person who uses the app                                                    |
| `PLAYWRIGHT_LIVE_APP`                           | -                        | `damageReports`: the live spec builds an app with photos instead of the first one     |
| `PLAYWRIGHT_LIVE_REHEARSAL`                     | -                        | `recorded` or `corrected`: runs the live spec with recorded calls, without a model    |
| `PLAYWRIGHT_OLLAMA_MODEL`                       | -                        | Runs the live spec with this Ollama model instead of the default model of the server  |
| `PLAYWRIGHT_OLLAMA_URL`                         | `http://127.0.0.1:11434` | The Ollama server of that model                                                       |

`standaloneAppRelease.spec.ts` waits up to 30 seconds for each step of a release, and the server asks a host for the state
of a release only every 30 seconds by default. Start the server with a shorter interval, or the spec fails:

```bash
BYTECHEF_APP_DEPLOYMENT_POLLCRON='*/3 * * * * *'
```

or `--bytechef.app.deployment.poll-cron='*/3 * * * * *'`.

```bash
cd client

# Deterministic
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5174 npx playwright test tests/apps/byteChefAppBuilder.spec.ts

# Rehearsal of the live spec, without a model
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5174 PLAYWRIGHT_LIVE_REHEARSAL=recorded \
  npx playwright test tests/apps/byteChefAppBuilderLive.spec.ts --project=chromium --workers=1 --retries=0

# Live, once, without retries
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5174 PLAYWRIGHT_LIVE=1 PLAYWRIGHT_OLLAMA_MODEL=qwen3:8b \
  npx playwright test tests/apps/byteChefAppBuilderLive.spec.ts --project=chromium --workers=1 --retries=0
```

## Invitation Specs

`tests/account/invitation.spec.ts` invites users, reads the claim and password reset links from Mailpit and accepts
them in a fresh browser. `tests/account/multiTenantInvitation.spec.ts` runs only against a multi-tenant server: it
signs up two tenant owners through `/api/register` (sign-up enabled, no activation), reuses them on later runs, and
checks that an invitation activates the invitee only in the inviting tenant.

| Variable                                             | Default                         | Purpose                                                       |
| ---------------------------------------------------- | ------------------------------- | ------------------------------------------------------------- |
| `PLAYWRIGHT_MAILPIT_URL`                             | `http://localhost:8025`         | Mailpit, which receives the invitation and reset mails        |
| `PLAYWRIGHT_USER_EMAIL` / `PLAYWRIGHT_USER_PASSWORD` | `admin@localhost.com` / `admin` | The inviting admin; on a multi-tenant server a tenant's admin |
| `BYTECHEF_MULTI_TENANT`                              | -                               | `true` runs the cross-tenant cases                            |

## Notification Specs

`tests/notifications/webhookNotifications.spec.ts` covers the Notifications settings page against a real EE server:
the Datadog and New Relic presets, test sends (unsigned, signed, after a URL change, a `500` receiver and a
link-local URL), a job that completes and is delivered to a saved webhook with a verified signature, and an email
test send read back from Mailpit.

The webhook cases post to a local request catcher on `127.0.0.1`, which the server refuses unless it allows that
host. Start the server with:

```
BYTECHEF_WEBHOOKDELIVERY_ALLOWEDPRIVATEHOSTS=127.0.0.1
```

or `--bytechef.webhook-delivery.allowed-private-hosts=127.0.0.1`. Without it the webhook cases are skipped with that message.
The email case is skipped when Mailpit is not reachable at `MAILPIT_URL` (default `http://localhost:8025`).

## Copilot Specs (#1570)

The Copilot specs live in `tests/copilot/` and `tests/mcp/`. They come in two kinds.

### Deterministic specs

`copilotPickers.spec.ts`, `copilotDelegateQuestion.spec.ts` and `copilotRegressions.spec.ts` run against any local
server, with no AI model configured. They never reach a model:

- **`utils/agUiStreamStub.ts`** stubs the Copilot's AG-UI stream (`POST /api/platform/internal/ai/chat/<agentId>`,
  `text/event-stream`). `stubCopilotRun(page, urlPattern, turns)` serves one scripted turn per request and records each
  request body (`messages`, `state`, `tools`), so a spec can assert what the client sent back. Turns are built from
  `runStarted`, `textMessage`, `toolCall`, `runFinished` and `runError` (or the `completedTurn` and `failedTurn`
  shortcuts). The event wire format mirrors the server: a tool call emits `TOOL_CALL_START`, `TOOL_CALL_ARGS` and
  `TOOL_CALL_END` before the tool runs and `TOOL_CALL_RESULT` after it, and `RUN_ERROR` may carry a `code`.
- **`utils/copilotUtils.ts`** turns the Copilot on by patching `/actuator/info`, stubs the `aiDefaultModel` and
  `aiProviderCatalog` GraphQL operations, hides the React Query devtools button (it covers the composer's send
  button), and navigates inside the app with `navigateInApp` when a spec must not reload the page.
- **`pages/copilotPanel.ts`** is the panel page object (composer, Build switch, messages, edit and refresh actions).

### Live specs

`copilotLive.spec.ts` and `tests/mcp/managementMcpLive.spec.ts` are tagged `@live` and skip unless
`PLAYWRIGHT_LIVE=1`. They need a server started with `bytechef.ai.copilot.enabled=true` and a configured AI model.
The MCP specs talk JSON-RPC to `/api/management/{secretKey}/mcp` through `utils/mcpClient.ts`.

| Variable                      | Purpose                                                                                                                                                                            |
| ----------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `PLAYWRIGHT_BASE_URL`         | Client URL (default `http://127.0.0.1:5173`). When set, Playwright does not start `npm run dev` and runs against the client already serving that URL                               |
| `PLAYWRIGHT_LIVE`             | `1` runs the `@live` specs                                                                                                                                                         |
| `PLAYWRIGHT_MCP_SECRET_KEY`   | The management MCP secret key (the `{secretKey}` path segment); read from the server when unset                                                                                    |
| `PLAYWRIGHT_MCP_BEARER_TOKEN` | API key sent as `Authorization: Bearer` to the management MCP; when unset the specs create an admin API key and delete it afterwards                                               |
| `PLAYWRIGHT_MCP_ENVIRONMENT`  | `X-ENVIRONMENT` header for the management MCP (default `DEVELOPMENT`)                                                                                                              |
| `PLAYWRIGHT_COPILOT_DISABLED` | `1` when the server runs with `bytechef.ai.copilot.enabled=false`; runs the MCP spec that checks the management tools still answer and `buildWorkflow`/`importWorkflow` are absent |

Without `PLAYWRIGHT_BASE_URL`, `playwright.config.ts` starts (or reuses) the Vite dev server on port 5173. To run
against a client and server that are already running elsewhere, set `PLAYWRIGHT_BASE_URL` to the client URL; the
`webServer` step is then skipped.

The management MCP secret key is part of the request path (`/api/management/{secretKey}/mcp`), so Playwright traces,
HTML reports and request error messages from live runs contain it. Do not share live-run artifacts.

```bash
cd client

# Against an already running client
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5176 npx playwright test tests/copilot

# Deterministic
npx playwright test tests/copilot/copilotPickers.spec.ts tests/copilot/copilotDelegateQuestion.spec.ts \
  tests/copilot/copilotRegressions.spec.ts

# Live, once, without retries
PLAYWRIGHT_LIVE=1 npx playwright test tests/copilot/copilotLive.spec.ts \
  tests/mcp/managementMcpLive.spec.ts --workers=1 --retries=0
```

### Scenario coverage

| #1570 scenario                                                                                                                | Spec                                                                                    |
| ----------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| 1. Interactive pickers (select connection, create connection, property option, ask question, dimming, negative ids, Ask mode) | `copilotPickers.spec.ts`; live Slack build in `copilotLive.spec.ts`                     |
| 2. Ask mode keeps the picker tools out                                                                                        | `copilotPickers.spec.ts` (ASK mode test)                                                |
| 3. Management MCP tool surface and buildWorkflow                                                                              | `managementMcpLive.spec.ts`                                                             |
| 4. Delegated specialist question                                                                                              | `copilotDelegateQuestion.spec.ts`; MCP numbered question in `managementMcpLive.spec.ts` |
| 5. importWorkflow and the Copilot-disabled MCP                                                                                | `managementMcpLive.spec.ts`                                                             |

`copilotRegressions.spec.ts` pins bugs that unit tests missed: the editor's connection issue clearing after a
Copilot binding (C-H6), the Build/Ask mode following the conversation (F6), editing and reloading messages, the
model picker's remembered model, coded run errors (E1) and the no-AI-provider empty state.

## AI Hub Specs (#6377)

The AI Hub specs live in `tests/ai-hub/`. Like the Copilot specs, they come in a deterministic kind and a live kind.

### Deterministic specs

Every file except `aiHubLive.spec.ts` and `aiHubDataSync.spec.ts` runs against any local server with the hub turned on, with no AI model
configured. The hub's turns never reach a model:

- **`utils/agUiStreamStub.ts`** serves the hub's turn endpoint (`AI_HUB_CHAT_URL`,
  `POST /api/platform/internal/ai/chat/ai_hub`). On top of what the Copilot specs use, `stubAgUiRun` accepts the
  browser context (every tab of a test shares the stub), `rejectedRun(status, body)` answers with a plain status, such
  as the hub's `409 {"detail":"TURN_IN_FLIGHT"}`, and a turn may hold a gate from `createAgUiGate()`. A gated turn is
  streamed through a local server, so the events before the gate reach the page while the turn stays open until the
  spec calls `release()`; that is how a spec sees a tool that is still running, presses Stop, or sends from a second
  tab mid-turn. `toolCallStarted` and `toolCallResult` split a tool call around such a gate.
- **`utils/aiHubUtils.ts`** turns the hub on by patching `/actuator/info` (`overrideAiApplicationInfo`, also used to
  turn it off), stubs the model catalog, and answers `generateAiHubChatTitle` with a fixed title instead of a model
  (`prepareAiHub`). It creates and deletes chats, workflows and projects through the API, builds the
  `openWorkflowTab` and approval results the server's tools return, serves the approval continuation on the attach
  endpoint (`stubAiHubAttach`), and records every toast (`recordToasts`).
- **`fixtures/aiHubChats.ts`** (`aiHubChatsTest`) deletes the chats a test's page created. Its `stubWorkflowChats`
  serves workflow chats without a deployed chat workflow: it lists the given chat workflows in the picker and turns a
  real chat, created beforehand, into the workflow chat the picker opens.
- **`pages/aiHubPage.ts`** is the hub page object (composer, Build switch, messages, edit and refresh, chats sidebar,
  workflow tabs, toasts).

`aiHubAgent.spec.ts`, `aiHubDataSync.spec.ts`, `aiHubParallelChats.spec.ts`, `aiHubToolSearch.spec.ts` and
`aiHubResources.spec.ts` are the exceptions: their turns run on
the real server. `utils/scriptedHubModel.ts` starts a small Ollama-compatible server inside the test that answers with
the tool calls the test queued, and `pointOllamaAt` sets it as the URL of the Ollama provider and puts the old setting
back afterwards. It needs a server that has the hub enabled and can reach `127.0.0.1` of the machine running Playwright,
and a workspace without approval rules of its own. The provider setting is shared by the whole environment, so
`pointOllamaAt` holds port `11940` until the test ends and the tests that use it take turns. If the run is killed before
it cleans up, set the Ollama URL again under Settings → AI Providers.

`aiHubResources.spec.ts` opens every kind of resource the hub can show (project, deployment, execution, API collection,
MCP server, A2A server, knowledge base, file, AI Agent, code workflow, custom component, API connector, agent rule) with
its `open…Tab` tool and checks what the panel shows, and picks a file and a data table from the panel's own picker. `aiHubResourcesLive.spec.ts` asks a real
model for resources by name.

`aiHubParallelChats.spec.ts` keeps three chats running at once and checks that each one shows its spinner in the sidebar
until its own turn ends, also after switching chats and after a reload. `holdAnswer` of the scripted model keeps a turn
running until the test releases it.

`aiHubWorkflowChats.spec.ts` covers workflow chats: the "Workflow chats" cascade and its search, creating a workflow
chat and the composer without the model picker, resources and `@` mentions, and Stop sending one cancel.

Specs that need a workflow tab use real projects and workflows from the project fixtures; the stubbed tool results
point at them, so the embedded editor loads real data. No spec depends on an id already in the database.

### Live specs

`aiHubLive.spec.ts` is tagged `@live` and skips unless `PLAYWRIGHT_LIVE=1`. It needs a server with
`bytechef.ai.hub.enabled=true`, `bytechef.ai.copilot.enabled=true` and a configured AI model, and drives sections 2,
3, 5, 6, 7 and 8 of #6377 end to end. The parity test (section 8) and the configuration test call the management MCP
with an admin API key they create and delete afterwards. The approval tests skip when the workspace already holds a
rule for the tool they gate.

The "Workflow chats" describe also needs `PLAYWRIGHT_ANTHROPIC_API_KEY`. It creates an Anthropic connection with that
key, imports `tests/ai-hub/fixtures/workflow-chat-memory.json` (a hosted chat trigger and an AI Agent with an
Anthropic model, the built-in Chat Memory keyed by `${trigger_1.conversationId}` and the ask-user-question tool) into
a new project, publishes it and deploys it enabled in the hub's environment with the connection bound to the model.
It then picks the workflow from the cascade, checks the workflow's memory across two turns, answers its question,
stops a long turn and sends again, and deletes the chat, deployment, project and connection afterwards. Always run the
live suite with `--retries=0`: the config records a trace on the first retry, and a trace of this describe would
hold the key in the connection request.

Section 9 needs a server restart per setting, so the configuration test asserts the state of the run it is given.
The live variables beyond `PLAYWRIGHT_LIVE`:

| Variable                       | Purpose                                                                                                                                                                                                                                                                                                        |
| ------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `PLAYWRIGHT_HUB_CONFIG`        | `on` (hub and Copilot on), `hub-off` (hub off, Copilot on) or `copilot-off` (hub on, Copilot off). Runs the `@live AI Hub configuration` test, which checks the reported flags, the navigation, the `/automation` redirect, the hub endpoint, the Copilot button and the management MCP tools for that setting |
| `PLAYWRIGHT_ANTHROPIC_API_KEY` | An Anthropic API key. Runs the "Workflow chats" describe, which stores it only in the Anthropic connection it creates for the deployed workflow and deletes afterwards                                                                                                                                         |

```bash
cd client

# Deterministic
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5174 npx playwright test tests/ai-hub

# Live, once, without retries
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5174 PLAYWRIGHT_LIVE=1 \
  PLAYWRIGHT_ANTHROPIC_API_KEY=<key> npx playwright test tests/ai-hub/aiHubLive.spec.ts --workers=1 --retries=0

# Configuration, once per server setting
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5174 PLAYWRIGHT_LIVE=1 PLAYWRIGHT_HUB_CONFIG=hub-off \
  npx playwright test tests/ai-hub/aiHubLive.spec.ts -g configuration --workers=1 --retries=0
```

### Scenario coverage

| #6377 scenario                   | Spec                                                                                                                            |
| -------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- |
| 1. Entry and navigation          | `aiHubNavigation.spec.ts`; the page shell in `aiHub.spec.ts`                                                                    |
| 2. Chats                         | `aiHubChats.spec.ts`; a model-made title and a real reload in `aiHubLive.spec.ts`                                               |
| 3. Building a workflow           | `aiHubBuild.spec.ts`; a real build with two Slack connections in `aiHubLive.spec.ts`                                            |
| 4. Workflow tab                  | `aiHubWorkflowTab.spec.ts`                                                                                                      |
| 5. Projects and deployments      | `aiHubLive.spec.ts`                                                                                                             |
| 6. Tool approvals                | `aiHubApprovals.spec.ts` (cards, decisions, expiry, settings page); the gate itself in `aiHubLive.spec.ts`                      |
| 7. Modes and roles               | `aiHubModesAndRoles.spec.ts`; the second tab in `aiHubRegressions.spec.ts`; ASK and Stop on a real model in `aiHubLive.spec.ts` |
| 8. Parity across the three doors | `aiHubLive.spec.ts`                                                                                                             |
| 9. Configuration                 | `aiHubLive.spec.ts` with `PLAYWRIGHT_HUB_CONFIG`; the hub-off navigation also in `aiHubNavigation.spec.ts`                      |

Not covered: another user's chat and a workspace VIEWER need a second user in the workspace, and switching
workspaces needs a second workspace; the specs only log in as the admin.

`aiHubRegressions.spec.ts` pins hub bugs that unit tests missed: the workflow tab's connection issue clearing after a
binding (H6), the composer placeholder after an approval (H7), the in-flight notice in a second tab (H9/H12), a
deleted workflow's tab (H11), reloaded approvals and pickers (H13), the model picker (H14), the running
`buildWorkflow` row (P1), coded run errors and the no-provider state (E1/H16), editing and reloading by message id, the
retry banner for tool failures, an approval for a dropped call, and a workflow tab fetching its workflow once (F5).
