# @bytechef/embedded

> Previously published as `@bytechef/embedded-react`. That package is deprecated - use this one.

## Install

```bash
npm install @bytechef/embedded
```

Requires `react` and `react-dom` >= 19.2.3 as peer dependencies, and ByteChef server 0.40.0 or later. The
components load their own styles.

The package is `0.x`, so a minor version can contain breaking changes.

## Documentation

[Installing the SDK](https://docs.bytechef.io/platform/embedded/get-started/initial-setup/installing-the-sdk) covers installing the package and signing the
JWT that identifies your end user. Every surface takes that `jwtToken`, plus `baseUrl` (default
`https://app.bytechef.io`) and `environment` (`DEVELOPMENT`, `STAGING` or `PRODUCTION`, default `PRODUCTION`).

| Export | What it does | Docs |
|---|---|---|
| `useConnectDialog` | Opens the Connect dialog, where an end user authorizes an integration | [Connect dialog](https://docs.bytechef.io/platform/embedded/get-started/initial-setup/displaying-the-connect-dialog) |
| `useActivationDialog`, `ActivationDialog` | Activates or edits one automation template from your own page | [Activation dialog](https://docs.bytechef.io/platform/embedded/build/automations/activation-dialog) |
| `AutomationHub` | Embeds the Automation Hub: the template catalog, the user's automations and connections | [Automation Hub](https://docs.bytechef.io/platform/embedded/build/automations/automation-hub) |
| `IntegrationMarketplace` | Embeds an integration catalog that opens the Connect dialog | [Integration Marketplace](https://docs.bytechef.io/platform/embedded/build/integration-marketplace) |
| `EmbeddedWorkflowBuilder` | Embeds the workflow editor so end users build their own automations | [Workflow builder](https://docs.bytechef.io/platform/embedded/build/automations/automation-workflows) |

## Quick start

```tsx
import {useConnectDialog} from '@bytechef/embedded';

function ConnectButton({jwtToken}: {jwtToken: string}) {
    const {openDialog} = useConnectDialog({
        baseUrl: 'https://app.bytechef.io',
        environment: 'PRODUCTION',
        integrationId: 1050,
        jwtToken,
    });

    return <button onClick={openDialog}>Connect</button>;
}
```

## Components

### AutomationHub

Embeds the end-user Automation Hub in an iframe: an Automations tab (the published template catalog, each card carrying the user's activation state) and a Connections tab, with the workflow builder as an internal route reached from the Automations tab.

```tsx
<AutomationHub
    baseUrl="https://app.bytechef.io"
    className="h-[800px] w-full"
    environment="PRODUCTION"
    jwtToken={jwtToken}
    tabs={{connections: true, newWorkflow: false}}
    theme={{mode: 'light', primaryColor: '#2563eb', borderRadius: '0.5rem'}}
/>
```

`theme.fontFamily` must be a font the iframe can load (system/web-safe); host-page `@font-face` does not cross the iframe boundary.

When `jwtToken` or any other prop changes after the iframe has loaded, the component sends the new values to the iframe, so a refreshed token takes effect without reloading it. The same applies to `EmbeddedWorkflowBuilder` and `IntegrationMarketplace`.

### useActivationDialog / ActivationDialog

Activates one published automation template for the connected user without the Automation Hub iframe: connect the
accounts the template needs (through `ConnectDialog`, against the integration that backs each component), fill the
template's inputs, activate. The template id comes from `GET /api/embedded/v1/automation/projects`.

```tsx
const {openDialog} = useActivationDialog({
    baseUrl: 'https://app.bytechef.io',
    environment: 'PRODUCTION',
    jwtToken,
    onActivated: (workflowUuid) => refreshAutomations(),
    onEditWorkflow: (workflowUuid) => openBuilder(workflowUuid), // omit to hide "Edit workflow"
    workflowTemplateId: template.id,
});
```

`<ActivationDialog …/>` is the same flow as a component for apps that render it themselves. Props: `baseUrl`,
`environment`, `jwtToken`, `workflowTemplateId`, `onClose`, `onActivated`, `onDeactivated`, `onEditWorkflow`, `onSaved`,
`mode` (`'light'` or `'dark'`) and `connectionCreationAllowed` (default `true`; `false` hides the **+** button so users
can only pick existing accounts). "Edit workflow" is not offered for templates from code-workflow projects, which can only be activated. A component whose
integration has no enabled instance configuration in the environment shows "isn't set up yet — ask your administrator";
set the integration up first.

Opened on a template the user already activated, the dialog edits it instead: it prefills the connection each
component uses and the input values from `GET /api/embedded/v1/automation/workflows`, offers **Save** instead of
**Activate**, sends only what changed to `/provision`, and calls `onSaved`. Saving never switches the automation on or
off.

When an MCP server offers the automation, the dialog shows an **Available to AI agents** switch with the first step. It
takes effect at once through `POST` / `DELETE /api/embedded/v1/automation/workflows/{workflowUuid}/mcp/enable`, not on
**Save**. **Deactivate**, in the footer while editing, asks for confirmation, then removes the activation with
`DELETE /api/embedded/v1/automation/workflow-templates/{workflowTemplateId}/provision`, calls `onDeactivated` and closes
the dialog.

Only one connect dialog renders per page: don't keep a `useConnectDialog` instance mounted on the same page while the
activation dialog's Connect is in use.

### Connection-only and reauthorize modes of `useConnectDialog`

- `connectionOnly: true` + `onConnected(integrationInstanceId, connectionId)`: closes once the integration instance
  exists instead of continuing to the workflows view. An existing instance with valid credentials is handed back at
  once; one with invalid credentials is reconnected first. Add `newConnection: true` to always show the form and
  create another instance, so the user can connect a second account; the activation dialog's **Connect** does this.
- `reauthorizeConnectionId` + `onReauthorized(connectionId)`: shows the connection form for an existing connection
  and posts to `/connections/{id}/reauthorize`.
- `toolsOnly: true`: in the workflows view, shows only the integration's MCP tools, without the **Workflows** tab.

### Connecting another account

Pass `newConnection: true` to `useConnectDialog` to start on an empty connection form although the user already has an
instance. The form also asks for an optional account name. `onConnected` tells you which instance was created.

### Theming the dialogs

Both dialogs read their colors from `--bytechef-dialog-surface`, `--bytechef-dialog-surface-raised`,
`--bytechef-dialog-border`, `--bytechef-dialog-text`, `--bytechef-dialog-text-muted`, `--bytechef-dialog-hover`,
`--bytechef-dialog-primary`, `--bytechef-dialog-primary-hover` and `--bytechef-dialog-primary-foreground` (the primary
button text); set them on `:root` (or any ancestor) to restyle. `mode: 'dark'` switches the surface, border, text and
hover fallbacks.

The three modes are exclusive: TypeScript rejects `connectionOnly` together with `reauthorizeConnectionId`, and
`onConnected` / `onReauthorized` outside their mode.

## 0.5.1

0.5.1 has the same code as 0.5.0. It republishes the package with this README, which 0.5.0 shipped without.

## What's new in 0.5.0

0.5.0 needs ByteChef server 0.40.0 or later.

- **Activation dialog.** `useActivationDialog` and `ActivationDialog` open one automation template from your own page.
  The connected user connects accounts, fills in inputs and turns the automation on. Opened again, the dialog edits the
  activated automation's connections and inputs, and can deactivate it. When an MCP server offers the automation, an
  **Available to AI agents** switch makes it available to AI agents.
- **Copies and references.** **Edit workflow** copies a template and calls `onEditWorkflow` with the copy's uuid; a user
  who already copied the template gets that copy back. A template that allows many copies offers **Create a copy**, and
  a copy-only template offers only a copy, without **Activate**.
- **Connect dialog modes.** `connectionOnly` with `onConnected` creates a connection and closes,
  `reauthorizeConnectionId` with `onReauthorized` replaces an existing connection's credentials, and `toolsOnly` shows
  only the integration's MCP tools, without the **Workflows** tab.
- **Connect dialog.** Connection properties with options render as a select with their defaults preselected, and an
  input that references a component input loads that input's options. The connect and activation dialogs show a
  webhook URL to copy. Integration instances use their own connection config and workflows, and invalid instances can
  be reconnected.
- **OAuth 2.0.** The PKCE code verifier is sent with the authorization code instead of in the authorization URL, and the
  sealed authorization context the server returns is passed back on the code exchange.
- **Theming.** `--bytechef-dialog-*` CSS variables restyle the connect and activation dialogs, including the primary
  button text.
- **Types.** `ActivationDialogProps`, `UseActivationDialogProps` and `UseConnectDialogProps` are exported.

## Upgrading to 0.5.0

- Use ByteChef server 0.40.0 or later. 0.5.0 reads `automationUuid` from `GET /api/embedded/v1/automation/workflows` (it replaces `automationWorkflowUuid`). With an older server the activation dialog cannot find automations the user already activated, so it always offers **Activate** instead of **Save** and **Deactivate**, and copy-only templates fail on **Activate**.
- `connectionDialogAllowed` on `AutomationHub` and `EmbeddedWorkflowBuilder` is deprecated. Set the `connectionDialogAllowed` claim in the embed JWT instead; the server enforces the claim.

## Upgrading to 0.4.0

- `sharedConnectionIds` is removed from `AutomationHub` and `EmbeddedWorkflowBuilder`. It had no effect: the server never added the connections it named. Connected users now see their own connections plus the ones a tenant admin marks as shared. Delete the prop from your code.
- `EmbeddedWorkflowBuilder` now loads `workflow-builder.html#/embedded/builder/:workflowUuid`. Iframes created by 0.3.0 and earlier that still point at `/embedded/workflow-builder/:workflowUuid` are redirected there.

## Development

### Local Development Against a Consumer App

The workspace (`sdks/frontend/embedded`) uses a local [Verdaccio](https://verdaccio.org/) registry
and `npm link`.

#### Option A: npm link (quickest)

From the workspace root (`sdks/frontend/embedded`):

```bash
npm run setup:link
```

This builds the library, runs `npm link` in it, and links `@bytechef/embedded` into
`test-apps`. Inside the library you can also run `npm run link:local` / `npm run unlink:local`
directly.

#### Option B: Local Verdaccio registry (closest to a real publish)

```bash
# from the workspace root
npm run registry:start        # starts Verdaccio on http://localhost:4873
npm run publish:library       # builds and publishes @bytechef/embedded to it
npm run install:test-app      # installs the published package into test-apps
npm run registry:stop
```

Inside the library, `npm run publish:local` publishes to the running registry.

#### Watch mode

From the workspace root, `npm run dev` runs the library in watch mode (`npm run watch`)
concurrently with the `test-apps` Next.js dev server.

#### Suggested workflow steps

Develop against the embedded sample app in [`test-apps`](https://github.com/bytechefhq/bytechef/tree/master/sdks/frontend/embedded/test-apps) -- a standalone Next.js
consumer that calls `useConnectDialog` the same way a customer's app would. Do **not** wire the SDK
into the ByteChef client (`client/`) itself; that is not a consumer of this package.

1. Start the ByteChef server and client, since the sample app opens the connect dialog served by the
   client (`http://127.0.0.1:5173` -- the sample app's default Base URL).
2. `cd ~/.../bytechef/sdks/frontend/embedded`
3. `npm run setup:link` (one time -- builds the library and links it into `test-apps`)
4. `npm run dev` -- runs the library in watch mode plus the sample app on http://localhost:3000
5. In the sample app, fill in Key ID / Private Key / External User ID, click **Calculate JWT Token**,
   pick an integration, then **Connect** to open the dialog.
6. Edit `library/src/`; Vite rebuilds and Next.js hot reloads the sample app.

The sample app's `useConnectDialog({baseUrl, environment, integrationId, jwtToken})` call in
`test-apps/app/page.tsx` is the reference usage -- all options are described in
`UseConnectDialogProps`. See [`test-apps/README.md`](https://github.com/bytechefhq/bytechef/tree/master/sdks/frontend/embedded/test-apps/README.md) for how it generates
JWTs server-side, and [`DEVELOPMENT.md`](https://github.com/bytechefhq/bytechef/tree/master/sdks/frontend/embedded/DEVELOPMENT.md) for the full development guide.

#### Troubleshooting

Most common error is the `Incompatible React versions`:

```
Uncaught Error: Incompatible React versions: The "react" and "react-dom" packages must have the exact same version. Instead got:
  - react:      19.2.0
  - react-dom:  19.1.1
```

To fix this run these commands in both `client/` and `sdks/.../library/` (make sure both client servers are not running):

```
rm -rf node_modules
rm package-lock.json
npm cache clean --force
npm install
```

## 🤖 Scripts

|      Script       | Function                                                                                                    |
| :---------------: | ----------------------------------------------------------------------------------------------------------- |
|      `build`      | Build the `dist`, with types declarations, after checking types with TypeScript.                            |
|      `lint`       | Lint the project with **Eslint**.                                                                           |
|    `lint:fix`     | Lint and fix the project with **Eslint**.                                                                   |
|     `format`      | Check the project format with **Prettier**.                                                                 |
|   `format:fix`    | Format the project code with **Prettier**.                                                                  |
|    `stylelint`    | Lint the styles code with **Stylelint**.                                                                    |
|  `stylelint:fix`  | Lint and fix the styles code with **Stylelint**.                                                            |
|    `storybook`    | Start a Storybook development server.                                                                       |
| `build-storybook` | Build the Storybook `dist`.                                                                                 |
|      `test`       | Run the tests with **Vitest** using `jsdom` and starts a **Vitest UI** dev server.                          |
|    `coverage`     | Generate a coverage report, with **v8**.                                                                    |
|      `watch`      | Rebuilds the project and watches for file changes to trigger automatic rebuilds.                            |
|  `publish:local`  | Publish the built package to the local Verdaccio registry (`npm run registry:start` at the workspace root). |
|   `link:local`    | `npm link` the library for consumption via `npm link @bytechef/embedded`.                                   |
|  `unlink:local`   | Remove the global `npm link` registration.                                                                  |
