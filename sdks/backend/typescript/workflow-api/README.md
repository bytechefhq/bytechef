# @bytechef/workflow-api

TypeScript type definitions for ByteChef script code workflows. They describe the project object the ByteChef loader
reads, so the compiler catches a missing `name` or a misspelled `perform` before you deploy.

## Install

```bash
npm install --save-dev @bytechef/workflow-api
```

`satisfies` needs TypeScript 4.9 or later. The package is `0.x`, so a minor version can contain breaking changes.
[Typed authoring](https://docs.bytechef.io/platform/automation/build/workflows/code-workflows#typed-authoring) in the
ByteChef docs covers using it with the sample projects, and the Python counterpart.

## Usage

The package only carries types. ByteChef evaluates a code workflow as a plain script, so the script can't `import`
anything: reference the types with a triple-slash directive and use the global `ByteChef` namespace instead.

```ts
/// <reference types="@bytechef/workflow-api" />

({
    name: 'orders',
    version: '1.0.0',
    workflows: [
        {
            inputs: [{label: 'Customer ID', name: 'customerId', required: true, type: 'STRING'}],
            name: 'sync_orders',
            outputs: [{name: 'orders', task: 'fetch_orders'}],
            tasks: [
                {
                    connections: [{componentName: 'httpClient', name: 'orders_api'}],
                    name: 'fetch_orders',
                    perform: (input, connection, context) =>
                        context.component.httpClient.get(
                            {uri: 'https://api.example.com/customers/' + input.customerId + '/orders'},
                            'orders_api'
                        ),
                },
            ],
        },
    ],
}) satisfies ByteChef.ProjectDefinition;
```

`perform` takes `(input, context)`, or `(input, connection, context)` when it declares three parameters:

- `input` holds the workflow inputs plus the output of every task that already ran, keyed by name.
- `connection` maps each connection the task declares, by its `name`, to that connection's parameters.
- `context` calls component actions (`context.component`) and writes to the execution log (`context.log`).

The three-parameter form is typed inside `perform` without annotations. TypeScript can't infer the two-parameter
form's types from the union of both forms, so annotate them: `(input: ByteChef.TaskInput, context: ByteChef.TaskContext)`.

Compile the file with `tsc` and deploy the emitted `.js` file. `satisfies` and the directive leave nothing behind, so
the output is the plain object literal ByteChef expects. Don't `import` or `export` anything in the `.ts` file: either
one turns it into a module, and the output stops being a bare expression. Plain JavaScript files get the same checks through `// @ts-check`
and a JSDoc `@type {ByteChef.ProjectDefinition}` annotation.

## Component tasks

A task with a `type` of the form `<component>/v<version>/<action>` runs that component action, the same way the task
runs in a visual workflow. Give it `parameters` instead of a `perform`; string values may hold `${...}` expressions that
read workflow inputs and earlier task outputs by name. It declares no `connections`: the deployment supplies the
component's connection. A component task can stand at the top level or inside a `parallel` or `forkJoin` group.

This is how a code workflow backs an API Platform endpoint: an `apiPlatform/v1/newApiRequest` trigger, `perform` tasks
for the logic, and a final `apiPlatform/v1/responseToAPIRequest` component task that returns the response
(see [`examples/api-endpoint.ts`](https://github.com/bytechefhq/bytechef/tree/master/sdks/backend/typescript/workflow-api/examples/api-endpoint.ts)):

```ts
{
    name: 'respond',
    parameters: {response: {success: '${fetch_orders}'}, responseType: 'SUCCESS'},
    type: 'apiPlatform/v1/responseToAPIRequest',
}
```

ByteChef checks at deploy time that the component, its version and the action exist, and rejects the deploy with a
message naming the task when one doesn't.

## Types

| Type | Describes |
|---|---|
| `ProjectDefinition` | An automation code project or an embedded catalog code project, identified by `name` |
| `IntegrationDefinition` | An embedded code integration, identified by `componentName` and `componentVersion` |
| `WorkflowDefinition` | A workflow: `inputs`, `outputs`, `triggers` and `tasks` |
| `InputDefinition` | A workflow input; `componentName`, `componentVersion` and `groupName` take its options from a component's declared input, such as Slack's `channel` |
| `TaskDefinition`, `ComponentTaskDefinition`, `ParallelTaskDefinition`, `ForkJoinTaskDefinition` | A `perform` task, a component task, and the two task groups |
| `TaskContext`, `TaskInput`, `TaskConnections` | The `context`, `input` and `connection` passed to `perform`; `context` carries `component` and `log` |
| `ConnectionRequirement`, `ClusterElement` | A task's declared connections, and cluster elements composed at a call site |

See [`examples/`](https://github.com/bytechefhq/bytechef/tree/master/sdks/backend/typescript/workflow-api/examples) for a project, an API endpoint and an integration.

## Development

The types live in one hand-written file, `src/index.ts`. They describe the object the server's code workflow loaders
read, so a change to what a loader accepts needs a matching change here:

- `server/ee/libs/platform/platform-code-workflow/platform-code-workflow-loader/platform-code-workflow-loader-api`
  (`AbstractHandlerPolyglotEngine`), shared by both loaders
- `server/ee/libs/automation/automation-code-workflow-loader` for `ProjectDefinition`
- `server/ee/libs/embedded/embedded-code-workflow-loader` for `IntegrationDefinition`

The Python package, `sdks/backend/python/workflow-api`, carries the same types as `bytechef-workflow-api`. Change both
together.

### Build and check

```bash
cd sdks/backend/typescript/workflow-api
npm install
npm run build
npm run check:examples
```

`check:examples` builds the package, installs it into `examples/` from this folder (`file:..`) and compiles the three
examples with `tsc`. A type change that breaks an example fails here. No CI job runs these checks, so run them before
you open a pull request.

### Publish to npm

`@bytechef/workflow-api` is published by someone with publish rights on the `@bytechef` npm scope, with
[`sdks/publish-npm.sh`](https://github.com/bytechefhq/bytechef/blob/master/sdks/publish-npm.sh). Set the new version in
`package.json` and merge it to master. Then, from the root of a clean checkout at the tip of master:

```bash
sdks/publish-npm.sh --dry-run workflow-api
sdks/publish-npm.sh workflow-api
```

The script refuses to run from any other commit, because npm takes the README from the checkout. It installs the
dependencies, runs `check:examples`, builds the package and publishes it, and it skips a version that is already on npm.
Run it without a package name to publish every SDK package whose version is new. The JavaScript sample repositories
depend on `@bytechef/workflow-api` with a caret range (`^0.1.0`), so a new `0.1.x` reaches them on their next install,
while `0.2.0` needs their `package.json` updated.