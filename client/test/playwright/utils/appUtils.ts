import {type APIRequestContext, type APIResponse, expect} from '@playwright/test';

import {type WorkflowDefinitionType} from './deploymentUtils';
import {
    ENVIRONMENT_IDS,
    type EnvironmentType,
    type GraphQlResponseI,
    getXsrfToken,
    graphql,
    internalApi,
    postGraphQl,
    sendInternalApi,
} from './rbacUtils';

const AUTOMATION_API_PATH = '/api/automation/internal';

const DEVELOPMENT_ENVIRONMENT_ID = String(ENVIRONMENT_IDS.DEVELOPMENT);

export type AppKindType = 'BYTECHEF' | 'STANDALONE';

export type AppNeedGroupType = 'agents' | 'apiCollections' | 'connections' | 'projectDeployments' | 'tables';

export type AppNeedChoicesType = Partial<Record<AppNeedGroupType, {id: string; key: string}[]>>;

export type PromotionResourceType = 'DATA_TABLE' | 'KNOWLEDGE_BASE' | 'PROJECT_DEPLOYMENT';

export interface AppDraftI {
    accepted: boolean;
    acceptedSourceSha256: string | null;
    needsWithSchemasSha256: string;
    sourceSha256: string | null;
}

export interface AppI {
    id: string;
    instances: {environmentId: string; id: string; projectDeploymentId: string | null}[];
    name: string;
    uuid: string;
}

export interface AppInstanceI {
    app: {id: string; name: string};
    currentDeployment: {
        appVersion: {projectVersion: number};
        errorMessage: string | null;
        status: string;
        url: string | null;
    } | null;
    enabled: boolean;
    id: string;
    inVersion: boolean;
    url: string | null;
}

export interface AppNeedsInputI {
    agents?: {key: string; projectUuid: string; workflowUuid: string}[];
    apiCollections?: Record<string, unknown>[];
    connections?: Record<string, unknown>[];
    tables?: AppTableNeedInputI[];
    workflows?: {key: string; projectUuid: string; workflowUuid: string}[];
}

export interface AppProjectI {
    id: number;
    name: string;
    uuid: string;
    workspaceId: number;
}

export interface AppNeedLinkInputI {
    column: string;
    columns: {name: string; type: string}[];
    labelColumn: string;
    tableName: string;
}

export interface AppTableNeedInputI {
    columns: {name: string; type: string}[];
    key: string;
    links?: AppNeedLinkInputI[];
    operations: string[];
    ownerColumn?: string;
    serverSetValues: {column: string; type: string; value?: unknown}[];
    tableName: string;
    writableColumns: string[];
}

export interface AppProjectWorkflowI {
    id: string;
    label: string;
    projectWorkflowId: number;
    workflowUuid: string;
}

export interface DataTableColumnI {
    link?: {displayColumnName?: string; onDelete?: 'BLOCK' | 'CLEAR'; targetDataTableId: string};
    name: string;
    type: 'BOOLEAN' | 'DATE' | 'DATE_TIME' | 'FILE' | 'INTEGER' | 'LINK' | 'NUMBER' | 'STRING';
}

export interface DataTableRowI {
    id: string;
    values: Record<string, unknown>;
}

export interface ProjectDeploymentDetailI {
    enabled: boolean;
    environmentId: number;
    id: number;
    name: string;
    projectDeploymentWorkflows: {enabled: boolean; workflowId: string; workflowUuid: string}[];
    projectVersion: number;
}

export interface PromotionPreviewI {
    changes: {assetType: string; destructive: boolean; detail: string | null; kind: string; name: string}[];
    destructiveChangesHash: string;
    existingTargetId: string | null;
    linkCandidates: {name: string; targetId: string}[];
    warnings: string[];
}

export function buildCallableWorkflow(
    label: string,
    answer: string,
    previousTasks: Record<string, unknown>[] = []
): WorkflowDefinitionType {
    return {
        description: label,
        label,
        tasks: [
            ...previousTasks,
            {
                name: 'workflow_1',
                parameters: {
                    outputSchema: JSON.stringify({
                        additionalProperties: false,
                        properties: {answer: {type: 'string'}},
                        type: 'object',
                    }),
                    response: {answer},
                },
                type: 'workflow/v1/responseToWorkflowCall',
            },
        ],
        triggers: [
            {
                name: 'trigger_1',
                parameters: {
                    inputSchema: JSON.stringify({
                        additionalProperties: false,
                        properties: {question: {type: 'string'}},
                        type: 'object',
                    }),
                },
                type: 'workflow/v1/newWorkflowCall',
            },
        ],
    };
}

export async function createAppProject(
    apiContext: APIRequestContext,
    workspaceId: string,
    name: string
): Promise<AppProjectI> {
    const projectId = await internalApi<number>(apiContext, 'POST', '/projects', {
        name,
        workspaceId: Number(workspaceId),
    });

    return internalApi<AppProjectI>(apiContext, 'GET', `/projects/${projectId}`);
}

export async function addProjectWorkflow(
    apiContext: APIRequestContext,
    projectId: number,
    definition: WorkflowDefinitionType
): Promise<AppProjectWorkflowI> {
    const {projectWorkflowId} = await internalApi<{projectWorkflowId: number}>(
        apiContext,
        'POST',
        `/projects/${projectId}/workflows`,
        {definition: JSON.stringify(definition)}
    );

    const projectWorkflows = await getDraftWorkflows(apiContext, projectId);

    return projectWorkflows.find((projectWorkflow) => projectWorkflow.projectWorkflowId === projectWorkflowId)!;
}

export async function getDraftWorkflows(
    apiContext: APIRequestContext,
    projectId: number
): Promise<AppProjectWorkflowI[]> {
    return internalApi<AppProjectWorkflowI[]>(apiContext, 'GET', `/projects/${projectId}/workflows`);
}

export async function updateDraftWorkflow(
    apiContext: APIRequestContext,
    projectId: number,
    definition: WorkflowDefinitionType
): Promise<void> {
    const projectWorkflow = (await getDraftWorkflows(apiContext, projectId)).find(
        (draftWorkflow) => draftWorkflow.label === definition.label
    );

    expect(projectWorkflow, `draft workflow ${definition.label}`).toBeTruthy();

    const workflow = await internalApi<{__version: number}>(apiContext, 'GET', `/workflows/${projectWorkflow!.id}`);

    await internalApi(apiContext, 'PUT', `/workflows/${projectWorkflow!.id}`, {
        __version: workflow.__version,
        definition: JSON.stringify(definition),
    });
}

export async function sendPublish(
    apiContext: APIRequestContext,
    projectId: number,
    acknowledgedContentKeys: string[] = []
): Promise<APIResponse> {
    return sendInternalApi(apiContext, 'POST', `${AUTOMATION_API_PATH}/projects/${projectId}/publish`, {
        acknowledgedContentKeys,
        description: 'Published by Playwright',
    });
}

export async function publishAppProject(apiContext: APIRequestContext, projectId: number): Promise<number> {
    const response = await sendPublish(apiContext, projectId);

    expect(response.ok(), `publishing answered ${response.status()}: ${await response.text()}`).toBe(true);

    const project = await internalApi<{lastProjectVersion: number}>(apiContext, 'GET', `/projects/${projectId}`);

    return project.lastProjectVersion - 1;
}

export async function getProjectDeployments(
    apiContext: APIRequestContext,
    workspaceId: string,
    projectId: number,
    environment: EnvironmentType
): Promise<ProjectDeploymentDetailI[]> {
    return internalApi<ProjectDeploymentDetailI[]>(
        apiContext,
        'GET',
        `/workspaces/${workspaceId}/project-deployments?environmentId=${ENVIRONMENT_IDS[environment]}&projectId=${projectId}`
    );
}

export async function getProjectDeploymentDetail(
    apiContext: APIRequestContext,
    projectDeploymentId: number
): Promise<ProjectDeploymentDetailI> {
    return internalApi<ProjectDeploymentDetailI>(apiContext, 'GET', `/project-deployments/${projectDeploymentId}`);
}

export async function getVersionWorkflows(
    apiContext: APIRequestContext,
    projectId: number,
    projectVersion: number
): Promise<AppProjectWorkflowI[]> {
    return internalApi<AppProjectWorkflowI[]>(
        apiContext,
        'GET',
        `/projects/${projectId}/versions/${projectVersion}/workflows`
    );
}

async function toDeploymentWorkflows(apiContext: APIRequestContext, projectId: number, projectVersion: number) {
    const versionWorkflows = await getVersionWorkflows(apiContext, projectId, projectVersion);

    return versionWorkflows.map((versionWorkflow) => ({
        connections: [],
        enabled: true,
        inputs: {},
        workflowId: versionWorkflow.id,
    }));
}

interface SendDeployProps {
    apiContext: APIRequestContext;
    environment: EnvironmentType;
    name?: string;
    projectDeploymentId?: number;
    projectId: number;
    projectVersion: number;
}

export async function sendDeploy({
    apiContext,
    environment,
    name = 'Deployment',
    projectDeploymentId,
    projectId,
    projectVersion,
}: SendDeployProps): Promise<APIResponse> {
    const projectDeploymentWorkflows = await toDeploymentWorkflows(apiContext, projectId, projectVersion);

    if (projectDeploymentId === undefined) {
        return sendInternalApi(apiContext, 'POST', `${AUTOMATION_API_PATH}/project-deployments`, {
            enabled: false,
            environmentId: ENVIRONMENT_IDS[environment],
            name,
            projectDeploymentWorkflows,
            projectId,
            projectVersion,
        });
    }

    const projectDeployment = await internalApi<Record<string, unknown>>(
        apiContext,
        'GET',
        `/project-deployments/${projectDeploymentId}`
    );

    return sendInternalApi(apiContext, 'PUT', `${AUTOMATION_API_PATH}/project-deployments/${projectDeploymentId}`, {
        ...projectDeployment,
        projectDeploymentWorkflows,
        projectVersion,
    });
}

export async function deployAppProject(props: SendDeployProps): Promise<number> {
    const response = await sendDeploy(props);

    expect(response.ok(), `deploying answered ${response.status()}: ${await response.text()}`).toBe(true);

    return props.projectDeploymentId ?? Number(await response.text());
}

export async function enableProjectDeployment(
    apiContext: APIRequestContext,
    projectDeploymentId: number,
    enable = true
): Promise<void> {
    await internalApi(apiContext, 'PATCH', `/project-deployments/${projectDeploymentId}/enable/${enable}`);
}

export async function createApp(
    apiContext: APIRequestContext,
    projectId: number,
    name: string,
    kind: AppKindType = 'BYTECHEF'
): Promise<string> {
    const {createApp: app} = await graphql<{createApp: {id: string}}>(
        apiContext,
        'mutation createApp($projectId: ID!, $input: AppInput!) { createApp(projectId: $projectId, input: $input) { id } }',
        {input: {kind, name}, projectId: String(projectId)}
    );

    return app.id;
}

export async function setAppSource(apiContext: APIRequestContext, appId: string, assetFileId: string): Promise<void> {
    await graphql(
        apiContext,
        'mutation setByteChefAppSourceDraft($appId: ID!, $assetFileId: ID!) { setByteChefAppSourceDraft(appId: $appId, assetFileId: $assetFileId) }',
        {appId, assetFileId}
    );
}

export async function setAppCommit(apiContext: APIRequestContext, appId: string, gitCommitSha: string): Promise<void> {
    await graphql(
        apiContext,
        'mutation setAppCommit($appId: ID!, $gitCommitSha: String!) { setAppCommit(appId: $appId, gitCommitSha: $gitCommitSha) { gitCommitSha } }',
        {appId, gitCommitSha}
    );
}

export async function getAppDraft(apiContext: APIRequestContext, appId: string): Promise<AppDraftI> {
    const {appDraft} = await graphql<{appDraft: AppDraftI}>(
        apiContext,
        'query appDraft($appId: ID!) { appDraft(appId: $appId) { accepted acceptedSourceSha256 needsWithSchemasSha256 sourceSha256 } }',
        {appId}
    );

    return appDraft;
}

export async function getAppNeeds(
    apiContext: APIRequestContext,
    appId: string
): Promise<Required<Pick<AppNeedsInputI, 'tables' | 'workflows'>>> {
    const {appDraft} = await graphql<{appDraft: {needs: Required<Pick<AppNeedsInputI, 'tables' | 'workflows'>>}}>(
        apiContext,
        `
            query appDraft($appId: ID!) {
                appDraft(appId: $appId) {
                    needs {
                        tables {
                            columns {
                                name
                                type
                            }
                            key
                            operations
                            ownerColumn
                            serverSetValues {
                                column
                                type
                                value
                            }
                            tableName
                            writableColumns
                        }
                        workflows {
                            key
                            projectUuid
                            workflowUuid
                        }
                    }
                }
            }
        `,
        {appId}
    );

    return appDraft.needs;
}

export async function acceptAppDraft(apiContext: APIRequestContext, appId: string): Promise<void> {
    const {acceptedSourceSha256, needsWithSchemasSha256, sourceSha256} = await getAppDraft(apiContext, appId);

    const {acceptAppDraft: acceptedDraft} = await graphql<{acceptAppDraft: {accepted: boolean}}>(
        apiContext,
        'mutation acceptAppDraft($appId: ID!, $sourceSha256: String, $acceptedSourceSha256: String, $needsSha256: String!) { acceptAppDraft(appId: $appId, sourceSha256: $sourceSha256, acceptedSourceSha256: $acceptedSourceSha256, needsSha256: $needsSha256) { accepted } }',
        {acceptedSourceSha256, appId, needsSha256: needsWithSchemasSha256, sourceSha256}
    );

    expect(acceptedDraft.accepted, 'the draft is accepted').toBe(true);
}

export async function saveAppNeeds(apiContext: APIRequestContext, appId: string, needs: AppNeedsInputI): Promise<void> {
    await graphql(
        apiContext,
        'mutation updateAppNeeds($appId: ID!, $needs: AppNeedsInput!) { updateAppNeeds(appId: $appId, needs: $needs) { needsAccepted } }',
        {appId, needs: {agents: [], apiCollections: [], connections: [], tables: [], workflows: [], ...needs}}
    );
}

export async function getAppPreviewInstanceId(apiContext: APIRequestContext, appId: string): Promise<string> {
    const {appPreview} = await graphql<{appPreview: {appInstance: {id: string}}}>(
        apiContext,
        'query appPreview($appId: ID!) { appPreview(appId: $appId) { appInstance { id } } }',
        {appId}
    );

    return appPreview.appInstance.id;
}

export async function chooseAppPreviewNeeds(
    apiContext: APIRequestContext,
    appId: string,
    choices: AppNeedChoicesType
): Promise<void> {
    await graphql(
        apiContext,
        'mutation setAppPreviewChoices($appId: ID!, $choices: AppNeedChoicesInput!) { setAppPreviewChoices(appId: $appId, choices: $choices) { appInstance { id } } }',
        {appId, choices}
    );
}

export async function chooseAppPreviewTables(
    apiContext: APIRequestContext,
    appId: string,
    tables: {id: string; key: string}[]
): Promise<void> {
    await chooseAppPreviewNeeds(apiContext, appId, {tables});
}

export async function getProjectApps(apiContext: APIRequestContext, projectId: number): Promise<AppI[]> {
    const {projectApps} = await graphql<{projectApps: AppI[]}>(
        apiContext,
        'query projectApps($projectId: ID!) { projectApps(projectId: $projectId) { id name uuid instances { id environmentId projectDeploymentId } } }',
        {projectId: String(projectId)}
    );

    return projectApps;
}

export async function getDeployedApps(
    apiContext: APIRequestContext,
    projectDeploymentId: number
): Promise<AppInstanceI[]> {
    const {projectDeploymentApps} = await graphql<{projectDeploymentApps: AppInstanceI[]}>(
        apiContext,
        `
            query projectDeploymentApps($projectDeploymentId: ID!) {
                projectDeploymentApps(projectDeploymentId: $projectDeploymentId) {
                    app {
                        id
                        name
                    }
                    currentDeployment {
                        appVersion {
                            projectVersion
                        }
                        errorMessage
                        status
                        url
                    }
                    enabled
                    id
                    inVersion
                    url
                }
            }
        `,
        {projectDeploymentId: String(projectDeploymentId)}
    );

    return projectDeploymentApps;
}

export async function confirmAppNeeds(
    apiContext: APIRequestContext,
    appInstanceId: string,
    projectVersion: number,
    choices: AppNeedChoicesType
): Promise<void> {
    await graphql(
        apiContext,
        'mutation confirmAppNeeds($appInstanceId: ID!, $projectVersion: Int!, $choices: AppNeedChoicesInput!) { confirmAppNeeds(appInstanceId: $appInstanceId, projectVersion: $projectVersion, choices: $choices) { appInstanceId } }',
        {appInstanceId, choices, projectVersion}
    );
}

export async function sendEnableAppInstance(
    apiContext: APIRequestContext,
    appInstanceId: string,
    enable: boolean
): Promise<GraphQlResponseI<{enableAppInstance: {enabled: boolean}}>> {
    return postGraphQl(
        apiContext,
        'mutation enableAppInstance($id: ID!, $enable: Boolean!) { enableAppInstance(id: $id, enable: $enable) { enabled } }',
        {enable, id: appInstanceId}
    );
}

export async function enableAppInstance(
    apiContext: APIRequestContext,
    appInstanceId: string,
    enable: boolean
): Promise<void> {
    const response = await sendEnableAppInstance(apiContext, appInstanceId, enable);

    expect(response.errors, JSON.stringify(response.errors)).toBeUndefined();
}

export async function activateApp(apiContext: APIRequestContext, appId: string): Promise<void> {
    await graphql(
        apiContext,
        'mutation updateAppStatus($id: ID!, $status: AppStatus!) { updateAppStatus(id: $id, status: $status) { id } }',
        {id: appId, status: 'ACTIVE'}
    );
}

export async function showAppInPortal(apiContext: APIRequestContext, appId: string): Promise<void> {
    await graphql(
        apiContext,
        'mutation updateApp($id: ID!, $input: AppUpdateInput!) { updateApp(id: $id, input: $input) { id } }',
        {id: appId, input: {portalDiscoverable: true}}
    );
}

export async function uploadAppIcon(apiContext: APIRequestContext, appId: string, content: Buffer): Promise<void> {
    const response = await apiContext.post(`${AUTOMATION_API_PATH}/apps/${appId}/icon`, {
        headers: {'X-XSRF-TOKEN': await getXsrfToken(apiContext)},
        multipart: {file: {buffer: content, mimeType: 'image/png', name: 'icon.png'}},
    });

    expect(response.ok(), `upload of the icon failed: ${response.status()} ${await response.text()}`).toBe(true);
}

export async function deleteAppIcon(apiContext: APIRequestContext, appId: string): Promise<void> {
    await internalApi(apiContext, 'DELETE', `/apps/${appId}/icon`);
}

export async function deleteAppProject(
    apiContext: APIRequestContext,
    workspaceId: string,
    projectId: number
): Promise<void> {
    for (const environment of ['PRODUCTION', 'STAGING', 'DEVELOPMENT'] as const) {
        const projectDeployments = await getProjectDeployments(apiContext, workspaceId, projectId, environment);

        for (const {id} of projectDeployments) {
            for (const appInstance of await getDeployedApps(apiContext, id)) {
                if (appInstance.enabled) {
                    await enableAppInstance(apiContext, appInstance.id, false);
                }
            }

            await enableProjectDeployment(apiContext, id, false);

            await internalApi(apiContext, 'DELETE', `/project-deployments/${id}`);
        }
    }

    await internalApi(apiContext, 'DELETE', `/projects/${projectId}`);
}

export async function uploadAssetFile(
    apiContext: APIRequestContext,
    workspaceId: string,
    fileName: string,
    content: string
): Promise<string> {
    const response = await apiContext.post(`${AUTOMATION_API_PATH}/asset-files/upload`, {
        headers: {'X-XSRF-TOKEN': await getXsrfToken(apiContext)},
        multipart: {
            environment: DEVELOPMENT_ENVIRONMENT_ID,
            file: {buffer: Buffer.from(content, 'utf-8'), mimeType: 'text/plain', name: fileName},
            workspaceId,
        },
    });

    expect(response.ok(), `upload of ${fileName} failed: ${response.status()} ${await response.text()}`).toBe(true);

    const {id} = (await response.json()) as {id: number};

    return String(id);
}

export async function deleteAssetFile(apiContext: APIRequestContext, assetFileId: string): Promise<void> {
    await graphql(apiContext, 'mutation deleteAssetFile($id: ID!) { deleteAssetFile(id: $id) }', {id: assetFileId});
}

export async function createDataTable(
    apiContext: APIRequestContext,
    workspaceId: string,
    baseName: string,
    columns: DataTableColumnI[],
    environment: EnvironmentType = 'DEVELOPMENT'
): Promise<string> {
    await graphql(
        apiContext,
        'mutation createDataTable($input: CreateDataTableInput!) { createDataTable(input: $input) }',
        {input: {baseName, columns, environmentId: String(ENVIRONMENT_IDS[environment]), workspaceId}}
    );

    const dataTableIds = await findDataTableIds(apiContext, workspaceId, environment, baseName);

    expect(dataTableIds, `data table ${baseName}`).toHaveLength(1);

    return dataTableIds[0];
}

export async function importDataTableRows(
    apiContext: APIRequestContext,
    tableId: string,
    csvLines: string[]
): Promise<void> {
    await graphql(
        apiContext,
        'mutation importDataTableCsv($input: ImportCsvInput!) { importDataTableCsv(input: $input) }',
        {input: {csv: csvLines.join('\n'), environmentId: DEVELOPMENT_ENVIRONMENT_ID, tableId}}
    );
}

export async function getDataTableRows(apiContext: APIRequestContext, tableId: string): Promise<DataTableRowI[]> {
    const {dataTableRows} = await graphql<{dataTableRows: DataTableRowI[]}>(
        apiContext,
        'query dataTableRows($environmentId: ID!, $tableId: ID!) { dataTableRows(environmentId: $environmentId, tableId: $tableId) { id values } }',
        {environmentId: DEVELOPMENT_ENVIRONMENT_ID, tableId}
    );

    return dataTableRows;
}

export async function updateDataTableRow(
    apiContext: APIRequestContext,
    tableId: string,
    {id, values}: DataTableRowI
): Promise<void> {
    await graphql(
        apiContext,
        'mutation updateDataTableRow($input: UpdateRowInput!) { updateDataTableRow(input: $input) { id } }',
        {input: {environmentId: DEVELOPMENT_ENVIRONMENT_ID, id, tableId, values}}
    );
}

export async function deleteDataTableRow(apiContext: APIRequestContext, tableId: string, id: string): Promise<void> {
    await graphql(
        apiContext,
        'mutation deleteDataTableRow($input: DeleteRowInput!) { deleteDataTableRow(input: $input) }',
        {input: {environmentId: DEVELOPMENT_ENVIRONMENT_ID, id, tableId}}
    );
}

export async function replaceDataTableColumn(
    apiContext: APIRequestContext,
    workspaceId: string,
    tableId: string,
    column: DataTableColumnI
): Promise<void> {
    const {dataTables} = await graphql<{dataTables: {columns: {id: string; name: string}[]; id: string}[]}>(
        apiContext,
        'query dataTables($environmentId: ID!, $workspaceId: ID!) { dataTables(environmentId: $environmentId, workspaceId: $workspaceId) { id columns { id name } } }',
        {environmentId: DEVELOPMENT_ENVIRONMENT_ID, workspaceId}
    );

    const dataTable = dataTables.find((candidate) => candidate.id === tableId);

    const replacedColumn = dataTable?.columns.find((candidate) => candidate.name === column.name);

    expect(replacedColumn, `column ${column.name}`).toBeTruthy();

    await graphql(
        apiContext,
        'mutation removeDataTableColumn($input: RemoveColumnInput!) { removeDataTableColumn(input: $input) }',
        {input: {columnId: replacedColumn!.id, environmentId: DEVELOPMENT_ENVIRONMENT_ID, tableId}}
    );

    await graphql(
        apiContext,
        'mutation addDataTableColumn($input: AddColumnInput!) { addDataTableColumn(input: $input) }',
        {input: {column, environmentId: DEVELOPMENT_ENVIRONMENT_ID, tableId}}
    );
}

export async function dropDataTables(
    apiContext: APIRequestContext,
    workspaceId: string,
    baseName: string
): Promise<void> {
    for (const environment of ['PRODUCTION', 'STAGING', 'DEVELOPMENT'] as const) {
        for (const tableId of await findDataTableIds(apiContext, workspaceId, environment, baseName)) {
            await graphql(
                apiContext,
                'mutation dropDataTable($input: RemoveTableInput!) { dropDataTable(input: $input) }',
                {input: {environmentId: String(ENVIRONMENT_IDS[environment]), tableId}}
            );
        }
    }
}

export async function findDataTableIds(
    apiContext: APIRequestContext,
    workspaceId: string,
    environment: EnvironmentType,
    baseName: string
): Promise<string[]> {
    const {dataTables} = await graphql<{dataTables: {baseName: string; id: string}[]}>(
        apiContext,
        'query dataTables($environmentId: ID!, $workspaceId: ID!) { dataTables(environmentId: $environmentId, workspaceId: $workspaceId) { id baseName } }',
        {environmentId: String(ENVIRONMENT_IDS[environment]), workspaceId}
    );

    return dataTables.filter((dataTable) => dataTable.baseName === baseName).map((dataTable) => dataTable.id);
}

export async function previewPromotion(
    apiContext: APIRequestContext,
    resourceType: PromotionResourceType,
    sourceId: number | string,
    targetEnvironment: EnvironmentType
): Promise<PromotionPreviewI> {
    const {environmentPromotionPreview} = await graphql<{environmentPromotionPreview: PromotionPreviewI}>(
        apiContext,
        `
            query environmentPromotionPreview(
                $resourceType: PromotionResourceType!
                $sourceEnvironmentId: ID!
                $sourceId: ID!
                $targetEnvironmentId: ID!
            ) {
                environmentPromotionPreview(
                    resourceType: $resourceType
                    sourceEnvironmentId: $sourceEnvironmentId
                    sourceId: $sourceId
                    targetEnvironmentId: $targetEnvironmentId
                ) {
                    changes {
                        assetType
                        destructive
                        detail
                        kind
                        name
                    }
                    destructiveChangesHash
                    existingTargetId
                    linkCandidates {
                        name
                        targetId
                    }
                    warnings
                }
            }
        `,
        {
            resourceType,
            sourceEnvironmentId: DEVELOPMENT_ENVIRONMENT_ID,
            sourceId: String(sourceId),
            targetEnvironmentId: String(ENVIRONMENT_IDS[targetEnvironment]),
        }
    );

    return environmentPromotionPreview;
}

export async function sendPromotion(
    apiContext: APIRequestContext,
    resourceType: PromotionResourceType,
    sourceId: number | string,
    targetEnvironment: EnvironmentType,
    expectedDestructiveChangesHash: string
): Promise<GraphQlResponseI<{promoteToEnvironment: {created: boolean; targetId: string; warnings: string[]}}>> {
    return postGraphQl(
        apiContext,
        'mutation promoteToEnvironment($input: PromoteToEnvironmentInput!) { promoteToEnvironment(input: $input) { created targetId warnings } }',
        {
            input: {
                connectionMappings: [],
                expectedDestructiveChangesHash,
                resourceType,
                sourceEnvironmentId: DEVELOPMENT_ENVIRONMENT_ID,
                sourceId: String(sourceId),
                targetEnvironmentId: String(ENVIRONMENT_IDS[targetEnvironment]),
            },
        }
    );
}

export async function promote(
    apiContext: APIRequestContext,
    resourceType: PromotionResourceType,
    sourceId: number | string,
    targetEnvironment: EnvironmentType
): Promise<{preview: PromotionPreviewI; targetId: string; warnings: string[]}> {
    const preview = await previewPromotion(apiContext, resourceType, sourceId, targetEnvironment);

    const {data, errors} = await sendPromotion(
        apiContext,
        resourceType,
        sourceId,
        targetEnvironment,
        preview.destructiveChangesHash
    );

    expect(errors, JSON.stringify(errors)).toBeUndefined();

    return {preview, ...data!.promoteToEnvironment};
}

export async function linkPromotionTarget(
    apiContext: APIRequestContext,
    resourceType: PromotionResourceType,
    sourceId: number | string,
    targetId: number | string
): Promise<void> {
    await graphql(
        apiContext,
        'mutation linkEnvironmentPromotionTarget($input: LinkEnvironmentPromotionTargetInput!) { linkEnvironmentPromotionTarget(input: $input) }',
        {
            input: {
                resourceType,
                sourceEnvironmentId: DEVELOPMENT_ENVIRONMENT_ID,
                sourceId: String(sourceId),
                targetId: String(targetId),
            },
        }
    );
}

export async function countDataTableRows(
    apiContext: APIRequestContext,
    workspaceId: string,
    environment: EnvironmentType,
    baseName: string
): Promise<number> {
    const [tableId] = await findDataTableIds(apiContext, workspaceId, environment, baseName);

    const {dataTableRows} = await graphql<{dataTableRows: {id: string}[]}>(
        apiContext,
        'query dataTableRows($environmentId: ID!, $tableId: ID!) { dataTableRows(environmentId: $environmentId, tableId: $tableId) { id } }',
        {environmentId: String(ENVIRONMENT_IDS[environment]), tableId}
    );

    return dataTableRows.length;
}
