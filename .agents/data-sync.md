<!-- Load this when working on Data Sync (server/libs/automation/automation-data-sync/*,
     client/src/pages/automation/data-syncs, client/src/pages/automation/project/ProjectDataSync.tsx). -->

# Data Sync (automation)

One source, one destination, an optional field mapping and a trigger, edited through a copy of the Data
Stream wizard and backed by domain rows. A Data Sync lives as a member of an
ordinary project.

## Entity model

- `data_sync`: `name` slug (`^[a-z0-9_-]{1,64}$`, enforced both in `DataSync.setName` and by the DB check
  constraint `ck_data_sync_name_slug`), `title`, `description`, `workspace_id` (not null, FK `fk_data_sync_workspace`; must equal the project's),
  `project_workflow_uuid` (not null, unique `uk_data_sync_project_workflow_uuid`), the sync's row in
  `project_workflow` that holds its generated workflow; the project is resolved through it, so `data_sync`
  has no `project_id` column. `name` is unique per workspace (`uk_data_sync_workspace_id_name`, reported as
  `NAME_ALREADY_EXISTS`).
  `trigger_type` INT ordinal (`MANUAL`=0, `SCHEDULE`=1), `trigger_parameters` JSON in the agent schedule
  channel's shape (`frequencyKind`, `timeOfDay`, …, reused from `agentScheduleCron.ts`) plus `expression` and
  `timezone`, written by the client; the `setDataSyncTrigger` tool writes only `expression` and `timezone`, which the
  wizard shows as Custom cron.
- `data_sync_element`: one row per `kind` (`SOURCE`=0, `DESTINATION`=1, `PROCESSOR`=2), unique on
  `(data_sync_id, kind)`; `connection_id` references `connection` (FK `fk_data_sync_element_connection`, ON DELETE
  SET NULL, in its own changeset that runs only where `connection` shares the schema: `mono`, `multitenant`, or both the `configuration` and
  `connection` contexts); identity in columns (`component_name`, `component_version`, `operation_name`), not
  in `parameters`. The processor is always `dataStreamProcessor/v1/fieldMapper`; `setDataSyncElement` refuses
  anything else (`PROCESSOR_NOT_FIELD_MAPPER`). Picking a new component, version, or operation for the source or
  destination (`setDataSyncElement` with `kind != PROCESSOR`) deletes the existing processor row if one exists:
  a mapping over an operation that no longer exists is meaningless. There is no separate delete-mapping call;
  besides this side effect, a processor row goes away only when a git pull brings a file without one or when
  the sync is deleted. Editing an already-picked element's
  parameters or connection (`updateDataSyncElement`) never touches the processor.

## Placement in ordinary projects

`ProjectWorkflowType` is `WORKFLOW, AI_AGENT, DATA_SYNC` (ordinal `2`, appended, never reordered). The type
carries `isGenerated()` (`return this != WORKFLOW`); filters test it, never a single type. `createDataSync(title, description, workspaceId, projectId)`: a
`null` `projectId` creates an ordinary project named after the title (suffixing ` (2)`, ` (3)`… on a
collision, `AiAgentFacadeImpl`'s `createAgentProject` pattern); a given `projectId` must name a project in
the workspace, not a system project and not one defined by code (`CODE_WORKFLOW_PROJECT`: a code project's
duplicate, import and restore never run the content contributors that carry syncs), visible to the caller. Either way a placeholder `project_workflow` row
is added via `ProjectWorkflowService.addWorkflow(projectId, lastVersion, workflowId,
ProjectWorkflowType.DATA_SYNC)`, its uuid stored on the `data_sync` row, then the draft is regenerated:
the same ordering `AiAgentFacadeImpl.createAgent` uses, because the uuid column is not null and the
generated definition needs the saved row's id for `metadata.dataSyncId`.

`GeneratedProjectWorkflowUpdateGuard`, one of the `WorkflowUpdateGuard`s, refuses update, delete, duplicate,
`exportSharedWorkflow` and the workflow editor's node parameter writes of every `isGenerated()` workflow, naming the
agent or the Data Sync in its message, so a sync's draft changes only through the Data Sync. The wording comes from
`ProjectWorkflowType.getGeneratedMessage`, whose exhaustive switch stops compiling until a new generated type has a
message.

Generated workflows are filtered out with `isGenerated()` in `ProjectWorkflowFacadeImpl.getProjectWorkflows()`
and `getProjectWorkflows(projectId)`, `ProjectFacadeImpl`, `WorkflowSearchAssetProvider`,
`ProjectSearchAssetProvider` (a project hit never points at a generated workflow), `SubflowDataSourceImpl`,
`McpProjectWorkflowFacadeImpl` and EE `ProjectGitFacadeImpl`. `getProjectVersionWorkflows` is unfiltered: the
deployment dialog uses it to let a project deploy its own generated workflows, where a sync's row is labelled
with the sync's title, and the executions page's workflow filter reads it too.

## Permissions

The `DATA_SYNC_VIEW` / `CREATE` / `EDIT` / `DELETE` / `PUBLISH` scopes (VIEW for viewers, the rest for
editors) never collapse into `WORKFLOW_*`: a custom role can grant sync access without workflow access or the
reverse. `createDataSync`, `importDataSync` and `copyProjectDataSyncs` need `DATA_SYNC_CREATE` on the
workspace plus `WORKFLOW_CREATE` on the target project. Both are checked on the facade methods, because
`ProjectWorkflowService.addWorkflow` carries no check; with a `null` `projectId` only `DATA_SYNC_CREATE`
applies. `DATA_SYNC_PUBLISH` gates `prepareProjectPublish(projectId)`, called by the pre-listener only for
projects that contain syncs, so publishing such a project needs `WORKFLOW_EDIT` and `DEPLOYMENT_PUSH` (on
`ProjectFacadeImpl.publishProject`) plus `DATA_SYNC_PUBLISH`; publishing any other project is unaffected.
There is no per-sync visibility: a sync is listed and opened under its workspace. `runDataSyncDeployment`
needs `DATA_SYNC_EDIT` on the sync and, through `createProjectDeploymentWorkflowJob`, `DEPLOYMENT_PUSH` on the
deployment.

## Facade surface

`DataSyncFacade` methods, each gated by `@PreAuthorize` and covered with method security on by the
`PreAuthorizeEnforcement` cases of `DataSyncFacadeIntTest` (one allowed and one denied principal per
permission): `createDataSync` (takes `projectId`), `updateDataSync`, `deleteDataSync`,
`deleteProjectDataSyncs`, `getDataSync`, `getDataSyncs`, `updateDataSyncTrigger`, `setDataSyncElement`,
`updateDataSyncElement`, `prepareProjectPublish`, `isProjectPublishable`, `getDataSyncVersions`,
`getDataSyncDeployments`, `getDataSyncElementFields`, `runDataSyncDeployment`, `copyProjectDataSyncs`, `exportDataSync`,
`importDataSync`, `updateDataSyncFromExport`. There is no `publishDataSync` and no tag methods: a sync is published only
with its project and carries no tags of its own; deployment tags are the project deployment's own.

`getDataSyncElementFields(id, kind)` lists the fields of the source or the destination (`DATA_SYNC_VIEW`;
`PROCESSOR` is refused, a missing side reads as `SOURCE_MISSING` / `DESTINATION_MISSING`). It asks the field
mapper's own `sourceField` / `destinationField` option lookup through `ClusterElementDefinitionFacade.executeOptions`,
passing the generated draft's `dataStream_1` extensions so that the lookup finds the sibling source and
destination. The wizard's Mapping step ends in the same lookup, but this one needs no processor row and uses the
connection saved on the element. It is not `@Transactional`, because it can call the external system.

## AI tools

`automation-data-sync-tool` wraps the facade for AI Hub and the management MCP server; the facade's
`@PreAuthorize` checks are the only permission checks.

- Read: `listDataSyncs`, `getDataSync`, `searchDataSyncOperations`, `listDataSyncFields`.
- Write: `createDataSync`, `updateDataSync`, `deleteDataSync`, `setDataSyncElement`, `updateDataSyncElement`,
  `setDataSyncMapping`, `setDataSyncTrigger`, `runDataSyncDeployment`.

`DataSyncAgentToolCallbackContributorConfiguration` contributes the read tools to `AI_HUB_ASK` and all of them to
`AI_HUB`, none pinned: both prompts name them as catalog tools. `deleteDataSync` (also gated by its prefix) and
`runDataSyncDeployment` (no gated prefix, so listed explicitly) need approval there. The management MCP server gives
the same two the `destructiveHint`, and `setDataSyncElement` too (`McpServerToolCallbackContributor.isDestructive`),
because it can delete the mapping. `DataSyncMcpContributorConfiguration` serves all of them over MCP and adds
`workspaceId` and `environment` to `listDataSyncs` and `createDataSync` only; its instructions
(`instructions_data_sync_mcp.txt`) appear only when every tool is served. Publishing and deploying use the project tools.

- `setDataSyncElement` takes `SOURCE` or `DESTINATION`, checks that the operation exists for that side, and returns
  `mappingDeleted`. It refuses a changed operation while fields are mapped, unless `deleteMapping` is true
  (`MAPPING_DELETION_NOT_ALLOWED`). The facade checks that consent after locking the `data_sync` row
  (`getDataSyncForUpdate`), which `updateDataSyncElement` locks too, so a mapping saved at the same time is not lost
  unseen. The mapping has its own tool, which accepts field pairs with an optional default value.
- A tool that takes a `dataSyncId` refuses a Data Sync of another workspace than the chat's (`requireDataSyncId`). Over
  MCP an API key is bound to its workspace by the permission checks, and `runDataSyncDeployment` also refuses a
  deployment outside the key's environment. The facade refuses such a key a connection of another environment, both when
  it is attached (an unchanged one passes) and when `getDataSyncElementFields` would use it.
- `setDataSyncTrigger` takes five-field Quartz expressions only (`DataSyncCronExpressionUtils`) and refuses numeric
  days of the week, because Quartz counts from 1 = Sunday. Then, like publish, it asks the configured scheduler
  (`TriggerScheduler.validateScheduleTrigger`), so `L` passes on Quartz and is refused on JobRunr. Publish has no rules
  of its own: the wizard writes numeric days, and Quartz also runs a sixth field with the year. The AWS provider
  checks only the timezone.
- `setDataSyncMapping` saves first, then compares the mapped names with the fields each side lists and returns
  `unknownSourceFields` / `unknownDestinationFields`. A side that cannot be read is not checked.
- `listDataSyncFields` returns an empty list when a side cannot describe its fields. A JDBC destination lists only the
  columns of its `columns` parameter, not those of the table; a JDBC source lists the columns of its table.
- A connector failure is reported without its message, which can hold connection details. The advice follows the HTTP
  status: wait (429, 503), reconnect (401, 403), check the parameters (404).
- The factory is created only where a `DataSyncFacade` bean exists and both contributors read it through an
  `ObjectProvider`, so an app without the Data Sync modules, such as the distributed configuration-app, starts without
  the tools.
- `createProjectDeployment` adds the sync with the connections of that environment and switches it on when nothing is
  missing. Otherwise the sync is added switched off and `missing` in the result says what it needs;
  `updateProjectDeploymentWorkflow` (a project deployment tool, the workflowId comes from `getProjectDeployment`) sets
  it and switches the sync on. The deployment itself starts disabled and `toggleProjectDeployment` enables it.
  `runDataSyncDeployment` fails with `DEPLOYMENT_DISABLED` while the sync or the deployment is off.
  `rollbackProjectDeployment` moves an existing deployment to a newer version too, and adds what is new in that version
  through `ProjectDeploymentFacade.changeProjectDeploymentVersion`. The MCP instructions name these tools only when all
  of them are served, and the Deployments page otherwise.

## Publish

Publishing a project publishes its syncs. `DataSyncProjectPublishPreListener implements ProjectPublishPreListener`
(`@Lazy DataSyncFacade`) returns immediately when `dataSyncService.getProjectDataSyncs(projectId)` is empty (a project
without syncs is never subject to the `DATA_SYNC_PUBLISH` gate); otherwise it calls
`dataSyncFacade.prepareProjectPublish(projectId)`, which runs `validateForPublish` then `regenerateAndSaveWorkflow`
**for each sync**. Validation messages name the sync by title ("Data Sync 'Orders to warehouse' has no source.", "…
has no destination.", "Element SOURCE of Data Sync '…' needs a connection.", "Element SOURCE of Data Sync '…' uses
component x/v1, which is not available.", "Data Sync '…' is scheduled but has no cron expression.", "Data Sync '…'
cannot be scheduled (cron expression '…'): …"). Required parameters and the mapping are not checked. The messages use the existing
`DataSyncErrorType` codes, so the global fetch interceptor's toast names which sync blocked the publish regardless of
which surface triggered it (project header, sync header, workflow editor, MCP `publishProject`).

**Regenerate in place, never add or remove rows.** The listener runs before `ProjectService.publishProject`
mints the new version and only rewrites the existing draft `project_workflow` row's definition;
`ProjectFacadeImpl.publishProject` snapshots the draft's workflow list beforehand and duplicates exactly
that list into the new version. A sync added after the project's last publish therefore has no row in that
version and `DataSyncDTO.lastPublishedVersion` is 0 for it, the same rule `toAgentDTO` applies.
`getDataSyncVersions` lists the project's versions, including ones from before the sync existed.

## Deployments and Run now

**Several deployments per project and environment, everywhere.** No data sync code calls
`fetchProjectDeployment(projectId, environment)`; deployment reads go through
`projectDeploymentService.getAllProjectDeployments(projectId)` (the unfiltered read) and the sync's row is
picked out with `projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, uuid)`; the
`AiAgentFacadeImpl` `projectDeployments` / `agentDeploymentWorkflows` pair, copied. `fetchDataSyncWorkflowId`
returns empty for another project's deployment, or one pinned to a version from before the sync existed.

`getDataSyncDeployments(workspaceId)` returns one `DataSyncDeploymentDTO` per (workspace sync, deployment of
its project whose version contains the sync's workflow and has a `project_deployment_workflow` row for it).
There is no `tags` field. `triggerType` is read from the **deployed** workflow's trigger
(`schedule/v1/cron` → `SCHEDULE`, otherwise `MANUAL`), not from the sync's current row, so the Scheduled
filter follows what is actually deployed.

`runDataSyncDeployment(id, projectDeploymentId)`, deliberately NOT `@Transactional` (it ends by
calling `ProjectDeploymentFacade.createProjectDeploymentWorkflowJob`, which is `Propagation.NEVER` and
throws inside an enclosing transaction):

1. `fetchDataSyncWorkflowId(dataSync, projectDeploymentId)` empty → `DEPLOYMENT_NOT_OWNED`: the deployment's
   project, in the deployed version, does not contain this sync's workflow.
2. The deployment itself disabled → `DEPLOYMENT_DISABLED`.
3. **The sync's own `project_deployment_workflow` row disabled, or absent, also reads as
   `DEPLOYMENT_DISABLED`.** The check is `anyMatch(ProjectDeploymentWorkflow::isEnabled)` over that
   workflow's rows for the deployment, which is `false` both when a row exists and is switched off and when
   no row exists at all, so a version where the sync's workflow was never wired into that deployment's
   per-workflow toggle table reads exactly like a manually-disabled one. Per-sync enablement is
   `ProjectDeploymentWorkflow.enabled`, toggled through the existing project-deployment REST mutation; there
   is no separate on/off flag on `data_sync` itself.
4. Only then `projectDeploymentFacade.createProjectDeploymentWorkflowJob(projectDeploymentId,
   dataSyncWorkflowId)`.

## Delete

`deleteDataSync(id)` is refused with `DATA_SYNC_HAS_DEPLOYMENTS` only while the sync's workflow is enabled
in **any** deployment of its project, across every environment (`isEnabledInAnyDeployment`, copied from the
agent facade: it walks `getAllProjectDeployments` and, for each, checks whether any of that workflow's
`ProjectDeploymentWorkflow` rows for that deployment is enabled). A sync whose workflow is disabled
everywhere (or has no `project_deployment_workflow` rows at all) deletes cleanly; the project itself is
never deleted. On a clean delete the `data_sync` row goes first (elements cascade). Then, for **every** project
version (publishing duplicated the workflow into each): the `project_workflow` row, the workflow's
`WorkflowPreDeleteListener`s, **every** `project_deployment_workflow` row for that workflow (a disabled row
passes the refusal above and would otherwise outlive the workflow it points at), and the workflow. The test
configurations of all those workflows are deleted last.

`DataSyncProjectDeleteEventListener implements ProjectDeleteEventListener` (`@Lazy DataSyncFacade`) calls
`deleteProjectDataSyncs(projectId)` when a project is deleted, removing the project's `data_sync` rows
before `ProjectFacadeImpl.deleteProject` removes deployments and workflows as for any project. Nothing
references a sync from outside its own project, so (unlike agent sub-elements) there is no refusal case
here.

## Duplicate, export/import, git

`DataSyncProjectContentContributor implements ProjectContentContributor` (`@Lazy` on its facade/service/
project collaborators, as in `AiAgentProjectContentContributor`, to break a construction cycle). Content directory `data-syncs/`, one file per sync at `data-syncs/<name>.json` where `<name>`
is the slug (always a safe file name); only top-level `.json` entries under that directory are read
(`getDataSyncFiles`).

The document (written and parsed by `DataSyncExportUtils`, pretty-printed, enums by name, elements in SOURCE,
DESTINATION, PROCESSOR order) carries `exportVersion`, `name`, `title`, `description`, `triggerType`,
`triggerParameters`, `elements`. `exportVersion` must be 1, and a value of the wrong type is rejected, never
read as empty. The generated workflow itself is never exported: it is derived, and
import/pull regenerate it. **Connections are never exported**: a connection id means nothing in another
workspace, same reasoning as the agent document. An imported element never has a connection; a pulled one keeps
its connection only while component, version and operation are unchanged. A missing connection blocks the
project's publish only when the component requires one, and EE `ProjectGitFacadeImpl` then skips the pull's
automatic publish (`isProjectPublishable`, which logs the reason).

Syncs keep no saved versions. `exportProjectContent` always writes their current state whatever version is
exported, restoring a project version leaves them unchanged, and restoring a single sync workflow is refused
with `VERSION_NOT_RESTORABLE`.

- **Duplicate** (`onProjectDuplicated` → `copyProjectDataSyncs`) stays in the workspace: it copies
  everything, connections included, into new rows with new unique names, new generated workflows in the
  duplicate's draft version, and freshly synced test connections.
- **Import** (`importProjectContent` → `importDataSync(workspaceId, json, projectId)` per file): the
  exported name seeds a unique name, the processor is still validated as the field mapper, elements are
  created with no connection, and the draft is regenerated.
- **Git pull** (`pullProjectContent` → `updateDataSyncFromExport`): each file is matched to a project sync
  first by name, then (for a file whose sync got a suffixed name because the exported one collided
  elsewhere in the workspace) by a **unique** title (`findDataSync`, the agent contributor's `findAgent`
  rule). A match replaces title, description and trigger and upserts each element by kind: an element whose
  component, version and operation are unchanged keeps its `connection_id`; a changed one gets null; a kind
  absent from the file is deleted (so a pulled sync with no processor drops the local mapping). A file that
  matches no sync is imported; a sync with no matching file is left alone, as workflows missing from the
  repository are. Git push needs nothing new: EE `ProjectGitFacadeImpl` already writes every contributor's
  files and excludes generated workflows.

## Client

Three surfaces, all reached through Projects rather than a standalone page:

- **Projects page** (`pages/automation/projects/Projects.tsx`): the tab strip reads **Workflows (N) |
  Agents (M) | Data Syncs (K)**; `project-data-sync-list/` (`ProjectDataSyncList`, `ProjectDataSyncListItem`:
  title link, "Source → Destination" component line, trigger summary via `describeTrigger`, published version, `DataSyncsLeftSidebarDropdownMenu`; `ProjectDataSyncCreationActions`, single
  **New/Create Data Sync** button, no import dropdown). A **Data Syncs filter**
  (`DataSyncsFilterLeftSidebarNav`, items All Data Syncs / Scheduled, `?dataSyncs=all|scheduled`) is
  mutually exclusive with the Agents filter (`?agents=…`), each nav's links stripping the other's param,
  because each filter also picks which tab a row opens on.
- **Project sidebar** (`ProjectsLeftSidebar`, `currentDataSyncId`): a **Data Syncs (N)** tab next to Workflows
  and Agents, with `ProjectDataSyncsList` rows (badge row with source/
  destination component icons, title, "Edited <date>" from the draft workflow's `lastModifiedDate`,
  `DataSyncsLeftSidebarDropdownMenu`).
- **Data sync page** (`pages/automation/project/ProjectDataSync.tsx`, route
  `projects/:projectId/data-syncs/:dataSyncId`, the `ProjectAgent.tsx` shell): `ProjectsLeftSidebar` plus a
  header (`DataSyncDetailHeader`, built on `AgentDetailHeader`'s shape: `ProjectBreadcrumb` +
  `ProjectItemSelect`, Publish/Deploy publishing and deploying the **project**, version history from the
  project's versions, a Settings menu with a Data Sync tab: Edit, Data Sync History, Delete) and `DataSyncWizard` full width below it, with no
  separate test panel; the wizard's own Test step is the test surface.

`ProjectItemSelect`'s switcher values are typed (`workflow:<id>` / `agent:<id>` / `dataSync:<id>`) because
agent ids, sync ids and project-workflow ids come from separate sequences that can collide.
`DeleteDataSyncAlertDialog` is the one delete confirmation, used from both the sidebar/Projects-page row
menu and the page's Settings tab; deleting the open sync from that tab navigates to the project's first
workflow, else to `/automation/projects`; from its sidebar row, to `/automation/projects?dataSyncs=all`.

Data-sync-specific pieces (dialog, row menu, wizard, hooks, utils) stay under
`pages/automation/data-syncs/`; the list and the detail page live in `projects/` and `project/`. Syncs
have no top-level route.

### Deployments page

`ProjectDeploymentList.tsx` gains a **Data Syncs (K)** tab (`useDataSyncDeployments`, grouped by project
deployment id); the Workflows tab additionally excludes the syncs' own workflows (matched by
`workflowUuid` or by the deployed `workflowId`), beside the existing agent exclusion.
`project-deployment-data-sync-list/` (`ProjectDeploymentDataSyncList`,
`ProjectDeploymentDataSyncListItem`) renders "Manual" or "Scheduled", the enable `Switch` on the sync's
`ProjectDeploymentWorkflow`, last execution, and **Run now**, enabled only while both the deployment and
the sync's own row are enabled, mirroring the server-side `DEPLOYMENT_DISABLED` rule above. The Data Syncs
filter on Deployments keeps deployments that deploy a sync and opens rows on the Data Syncs tab.

### Wizard internals

`data-syncs/` (dialog, row menu, five-step wizard: Trigger, Source, Destination, Mapping, Test). Source and
Destination (`DataSyncElementStep` + `useDataSyncElementStep`) render the operation's real property form
(the same `Properties` renderer + `ClusterElementProvider` + `WorkflowMockProvider` arrangement
`ComponentConfigDialog` uses to host a component's dynamically-resolved inputs outside the workflow editor)
with `useDebouncedSave` (`client/src/shared/hooks`) sending the WHOLE `parameters` map through `updateDataSyncElement` on every field
or connection edit. Every save of one sync runs in one TanStack mutation `scope` (`getDataSyncSaveScope`), so
saves reach the server in order and an older whole map never lands after a newer one. `useDataSyncSaveStateStore`
records each step's latest change (`<syncId>:<source|destination|mapping|trigger>`) as `saving`, `failed` or `invalid` and
forgets it once saved. Only the latest save of a step can be retried, so a save that fails after a newer one never brings
an older value back, and the record survives leaving the step. `invalid` has its own record (`<target>:validity`), so
correcting a form keeps a refused save retryable. The server reuses the element row when its operation changes, so a pick
flushes a waiting edit, then replaces the step's record (`replaceDataSyncSave`) and forgets the mapping's when it drops it. The header shows "Not saved" for a refused save (with
Retry) or an invalid schedule. A custom cron expression is checked while it is typed by `getCronExpressionError`
(`agents/utils/cronExpression.ts`, shared with agent schedules), which follows Quartz without the seconds field and is
never saved while invalid. What only the configured scheduler knows (a date that never comes, `L` on JobRunr) is still
refused at publish. Each step also writes what it saves into the cached `dataSync` query, so leaving and
reopening a step mid-save never reloads old values. An open Trigger, Source, Destination or Mapping step reloads when its stored value
changes outside it, such as through an assistant's tool (`useReloadOnStoredChange`). Source and Destination compare without key
order, blanks and schema defaults, because the form fills those in when it opens. Mapping also loads its field lists again when a side
changes and creates its row again when it is dropped. A step waits while the step holds an unsaved edit
or a save that is running or refused, does not save the reloaded value again, and keeps incomplete mapping rows below the
reloaded ones. An edit waiting to be saved wins over the outside change. Publish and the Test step first call
`savePendingDataSyncChanges`, which sends any waiting edit, retries refused saves and waits for every save in flight;
if one fails, or a step is invalid, nothing is published or run. A git pull calls `discardPendingSaves` and clears the
store, so a waiting edit cannot overwrite what was pulled. Picking a component only resets local picker state; picking an *operation* is what
actually replaces the element row on the server (a schema that arrives after a newer pick is dropped), via `useSetDataSyncElementMutation` (which is also what
triggers the processor-row deletion above when the source/destination side changes). The two mutations are
kept strictly apart so a routine field edit never triggers a mapping drop.

The form's option and dynamic property lookups only run while no workflow node is selected, and the workflow editor
leaves its `currentNode` set when it is left, so `ProjectDataSync` resets `useWorkflowNodeDetailsPanelStore` on mount.

**`elementKindKey` vs `clusterElementsCount`: do not conflate them.** The client's own
`elementKindKey(kind)` (in `dataSyncElements.ts`) returns the same lowercase slot name the generator uses
(`source` / `destination` / `processor`), used to build node names like `source_1`. That is NOT the key the
component-definitions list is filtered by when populating the Source/Destination picker
(`useDataSyncElementStep.ts`): `clusterElementsCount` on `ComponentDefinitionBasic` is keyed by the cluster
element type's **UPPERCASE** name (`SOURCE` / `DESTINATION`), reached via
`convertNameToSnakeCase(elementKindKey(kind))`. A filter written against `elementKindKey`'s own lowercase
output silently matches nothing (no error, just an empty picker). `clusterElementsCount` is also only populated when the
component-definitions query passes `clusterElementDefinitions: true` alongside `actionDefinitions: true`
(`useGetComponentDefinitionsQuery` in `useDataSyncElementStep.ts`), the same two flags `useWorkflowLayout`
passes for the workflow editor's own node browser; `actionDefinitions` alone drops any component that offers
a source/destination cluster element but no regular action.

The Mapping step (`useDataSyncMapping`) is a purpose-built two-column table, not a rendering of the
processor's property tree: `sourceField`/`destinationField` options come from the sibling source/destination
nodes, resolvable only through `WorkflowNodeOptionApi.getClusterElementNodeOptions` (draft workflow id + the
root task node name `dataStream_1` + the processor's own node name `processor_1`), the same call the original
Data Stream editor's auto-map uses. The processor row itself is created lazily (only once both a source and
a destination element exist) and exactly once, guarded by a ref so a re-render or slow in-flight mutation can't
double-create it against the one-row-per-kind unique constraint; after a failure only the Retry button asks
again. With no complete mapping the field mapper copies every record unchanged, and the step says so. The dialog's Data Stream wizard is
untouched; this is a copy.

## Generated workflow

`DataSyncWorkflowUtils.generate(dataSync, elements)`: `trigger_1` (`manual/v1/trigger` or
`schedule/v1/cron` reading `expression` + `timezone`, default timezone `UTC`) → `dataStream_1`
(`dataStream/v1/stream`) with `clusterElements.source` / `destination` / `processor` named `source_1` /
`destination_1` / `processor_1` (`DataSyncWorkflowUtils.nodeName(Kind)`). The cluster-element map key is
the `Kind` name **lowercased** (`source`, `destination`, `processor`), the same key `elementKindKey`
returns client-side, distinct from `clusterElementsCount`'s uppercase key above. Every facade write (create,
update, trigger, element, copy, import, update from export, publish) regenerates the draft in place, then saves
each element's connection into the draft's `WorkflowTestConfiguration` for the connection's own environment and
removes it from every other one, keyed `(dataStream_1, <element node
name>)`, the same two-part key the generator emits under `connections`. The client addresses options and
the Test step with `draftWorkflowId` + those fixed names, never by discovery.

## Database destinations

`JdbcItemWriter` writes the declared columns that some record of the batch fills, or every field of the records when the
destination declares no columns, which is what the mapping step promises when nothing is mapped. A declared column no
record fills is left out of the `INSERT`, so its database default applies. Strings (every CSV value) are converted to
the type of their column and nested values are stored as JSON. Identifiers are quoted with the quote string of the
database, a backtick in MySQL. Batches are committed one by one: a run that fails keeps the rows of the batches before
the failure. The error of a failed run is the one of the database, not its wrappers.

## End-to-end tests

`client/test/playwright/tests/data-syncs` covers the wizard, runs and deployments against tables of a Postgres schema
made for each test. It needs `psql`; see the Data Sync fixture in `client/test/playwright/README.md`.
`dataSyncChatEdits` changes a sync from a stubbed AI Hub chat while its steps are open, `dataSyncManagementMcp` takes one
from creation to deletion over the management MCP server, and `tests/ai-hub/aiHubDataSync.spec.ts` does so through the
real AI Hub with a scripted model.
