import {type Page} from '@playwright/test';

import {
    AUTOMATION_API_PATH,
    DEVELOPMENT_ENVIRONMENT_ID,
    type GraphqlResponseI,
    apiJson,
    graphqlData,
    graphqlRequest,
} from './apiUtils';
import {TEST_DATABASE} from './databaseUtils';
import {getProjectVersionWorkflows, publishProject} from './deploymentUtils';
import getRandomString from './getRandomString';

const COMPONENT_VERSION = 1;

const DATA_SYNC_FIELDS =
    'draftWorkflowId elements { componentName connectionId id kind operationName parameters } id lastPublishedVersion ' +
    'projectId title triggerParameters triggerType';

export type DataSyncElementKindType = 'DESTINATION' | 'PROCESSOR' | 'SOURCE';

export interface DataSyncElementI {
    componentName: string;
    connectionId: string | null;
    id: string;
    kind: DataSyncElementKindType;
    operationName: string;
    parameters: Record<string, unknown> | null;
}

export interface DataSyncI {
    draftWorkflowId: string;
    elements: DataSyncElementI[];
    id: string;
    lastPublishedVersion: number;
    projectId: string;
    title: string;
    triggerParameters: Record<string, unknown> | null;
    triggerType: 'MANUAL' | 'SCHEDULE';
}

export interface FieldMappingI {
    defaultValue?: string;
    destinationField: string;
    sourceField: string;
}

interface DataSyncElementInputI {
    componentName: string;
    connectionId?: number | null;
    kind: DataSyncElementKindType;
    operationName: string;
    parameters?: Record<string, unknown>;
}

export async function createDatabaseConnection(
    page: Page,
    workspaceId: number,
    {componentName = 'postgresql', parameters = {}}: {componentName?: string; parameters?: Record<string, unknown>} = {}
): Promise<{id: number; name: string}> {
    const name = `playwright-${componentName}-${getRandomString()}`;

    const id = await apiJson<number>({
        body: {
            componentName,
            connectionVersion: COMPONENT_VERSION,
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            name,
            parameters: {...TEST_DATABASE, ...parameters},
            workspaceId,
        },
        method: 'POST',
        page,
        path: `${AUTOMATION_API_PATH}/connections`,
    });

    return {id, name};
}

export async function createDataSyncViaApi(page: Page, workspaceId: number, projectId: string): Promise<DataSyncI> {
    const {createDataSync} = await graphqlData<{createDataSync: DataSyncI}>(
        page,
        `mutation createDataSync($input: CreateDataSyncInput!) { createDataSync(input: $input) { ${DATA_SYNC_FIELDS} } }`,
        {input: {projectId, title: `sync_${getRandomString()}`, workspaceId: String(workspaceId)}}
    );

    return createDataSync;
}

export async function getDataSync(page: Page, dataSyncId: string): Promise<DataSyncI> {
    const {dataSync} = await graphqlData<{dataSync: DataSyncI}>(
        page,
        `query dataSync($id: ID!) { dataSync(id: $id) { ${DATA_SYNC_FIELDS} } }`,
        {id: dataSyncId}
    );

    return dataSync;
}

export async function listProjectDataSyncs(
    page: Page,
    workspaceId: number,
    projectId: string
): Promise<Pick<DataSyncI, 'id' | 'projectId'>[]> {
    const {dataSyncs} = await graphqlData<{dataSyncs: Pick<DataSyncI, 'id' | 'projectId'>[]}>(
        page,
        'query dataSyncs($workspaceId: ID!) { dataSyncs(workspaceId: $workspaceId) { id projectId } }',
        {workspaceId: String(workspaceId)}
    );

    return dataSyncs.filter((dataSync) => dataSync.projectId === String(projectId));
}

export async function getDataSyncElement(
    page: Page,
    dataSyncId: string,
    kind: DataSyncElementKindType
): Promise<DataSyncElementI | undefined> {
    const dataSync = await getDataSync(page, dataSyncId);

    return dataSync.elements.find((element) => element.kind === kind);
}

export async function setDataSyncElement(
    page: Page,
    dataSyncId: string,
    element: DataSyncElementInputI
): Promise<DataSyncElementI> {
    const {setDataSyncElement: savedElement} = await graphqlData<{setDataSyncElement: DataSyncElementI}>(
        page,
        `mutation setDataSyncElement($input: SetDataSyncElementInput!) {
            setDataSyncElement(input: $input) { componentName connectionId id kind operationName parameters }
        }`,
        {input: {...element, componentVersion: COMPONENT_VERSION, dataSyncId}}
    );

    return savedElement;
}

export async function setFieldMappings(page: Page, dataSyncId: string, mappings: FieldMappingI[]): Promise<void> {
    await setDataSyncElement(page, dataSyncId, {
        componentName: 'dataStreamProcessor',
        kind: 'PROCESSOR',
        operationName: 'fieldMapper',
        parameters: {mappings},
    });
}

export async function configureDatabaseSync({
    columns,
    connectionId,
    dataSyncId,
    destinationTable,
    mappings,
    page,
    schema,
    source = {},
    sourceTable,
}: {
    columns?: string[];
    connectionId: number;
    dataSyncId: string;
    destinationTable: string;
    mappings?: Record<string, string>;
    page: Page;
    schema: string;
    source?: Record<string, unknown>;
    sourceTable: string;
}): Promise<void> {
    await setDataSyncElement(page, dataSyncId, {
        componentName: 'postgresql',
        connectionId,
        kind: 'SOURCE',
        operationName: 'reader',
        parameters: {...source, schema, table: sourceTable},
    });

    await setDataSyncElement(page, dataSyncId, {
        componentName: 'postgresql',
        connectionId,
        kind: 'DESTINATION',
        operationName: 'writer',
        parameters: {
            ...(columns ? {columns: columns.map((name) => ({name, type: 'STRING'}))} : {}),
            schema,
            table: destinationTable,
        },
    });

    if (mappings) {
        await setFieldMappings(
            page,
            dataSyncId,
            Object.entries(mappings).map(([sourceField, destinationField]) => ({destinationField, sourceField}))
        );
    }
}

export async function updateDataSyncTrigger(
    page: Page,
    dataSyncId: string,
    triggerType: DataSyncI['triggerType'],
    triggerParameters: Record<string, unknown> | null = null
): Promise<void> {
    await graphqlData(
        page,
        'mutation updateDataSyncTrigger($input: UpdateDataSyncTriggerInput!) { updateDataSyncTrigger(input: $input) }',
        {input: {id: dataSyncId, triggerParameters, triggerType}}
    );
}

export async function deleteDataSyncViaApi(
    page: Page,
    dataSyncId: string
): Promise<GraphqlResponseI<{deleteDataSync: boolean}>> {
    return graphqlRequest(page, 'mutation deleteDataSync($id: ID!) { deleteDataSync(id: $id) }', {id: dataSyncId});
}

export interface DataSyncDeploymentI {
    deploymentId: number;
    workflowId: string;
}

export async function deployDataSyncProject(
    page: Page,
    dataSync: Pick<DataSyncI, 'id' | 'projectId'>,
    connectionIds: {destination: number; source: number}
): Promise<DataSyncDeploymentI> {
    const projectVersion = await publishProject(page, dataSync.projectId);

    const [workflow] = await getProjectVersionWorkflows(page, dataSync.projectId, projectVersion);

    const connections = (workflow.tasks ?? [])
        .flatMap((task) => task.connections ?? [])
        .map((connection) => ({
            connectionId: connection.key.startsWith('source') ? connectionIds.source : connectionIds.destination,
            workflowConnectionKey: connection.key,
            workflowNodeName: connection.workflowNodeName,
        }));

    const deploymentId = await apiJson<number>({
        body: {
            enabled: false,
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            name: `deployment_${getRandomString()}`,
            projectDeploymentWorkflows: [{connections, enabled: true, inputs: {}, workflowId: workflow.id}],
            projectId: Number(dataSync.projectId),
            projectVersion,
        },
        method: 'POST',
        page,
        path: `${AUTOMATION_API_PATH}/project-deployments`,
    });

    await apiJson({
        method: 'PATCH',
        page,
        path: `${AUTOMATION_API_PATH}/project-deployments/${deploymentId}/enable/true`,
    });

    return {deploymentId, workflowId: workflow.id};
}

export async function runDataSyncDeployment(page: Page, dataSyncId: string, deploymentId: number): Promise<string> {
    const {runDataSyncDeployment: jobId} = await graphqlData<{runDataSyncDeployment: string}>(
        page,
        `mutation runDataSyncDeployment($id: ID!, $projectDeploymentId: ID!) {
            runDataSyncDeployment(id: $id, projectDeploymentId: $projectDeploymentId)
        }`,
        {id: dataSyncId, projectDeploymentId: String(deploymentId)}
    );

    return jobId;
}
