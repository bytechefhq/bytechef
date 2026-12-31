/* eslint-disable react-hooks/rules-of-hooks, no-empty-pattern -- Playwright fixtures use 'use' callback, not React hooks */
import {type APIRequestContext, type Page, expect, test as base} from '@playwright/test';
import {readFileSync} from 'fs';
import {join} from 'path';

import getRandomString from '../utils/getRandomString';
import {PROMOTE_TO_ENVIRONMENT_MUTATION} from '../utils/promotionUtils';
import {ENVIRONMENT_IDS, createAdminApiContext, getXsrfToken, graphql, internalApi} from '../utils/rbacUtils';

const APPS_DIRECTORY = join(__dirname, 'apps');

const DEVELOPMENT_ENVIRONMENT_ID = String(ENVIRONMENT_IDS.DEVELOPMENT);

const PHASE_0_ATTACKER_ORIGINS = ['127.0.0.1:8792', '127.0.0.1:8892'];

const PRODUCTION_ENVIRONMENT_ID = String(ENVIRONMENT_IDS.PRODUCTION);

export type ByteChefAppFileType = 'equipmentRequests' | 'evil7' | 'exfil' | 'floodcall' | 'floodui' | 'focus';

export interface AppListItemI {
    id: string;
    instances: {environmentId: string; id: string}[];
    name: string;
}

export interface DataTableColumnI {
    name: string;
    type: 'BOOLEAN' | 'DATE' | 'DATE_TIME' | 'INTEGER' | 'NUMBER' | 'STRING';
}

export interface PromotionChangeI {
    assetType: string;
    kind: string;
    name: string;
}

export type ByteChefAppFixturesType = {
    cleanUpAfterwards: (name: string, action: () => Promise<unknown>) => void;
    createByteChefApp: (source: string) => Promise<{instanceId: string}>;
};

export type ByteChefAppWorkerFixturesType = {
    adminApi: APIRequestContext;
    workspaceId: string;
};

export function readByteChefAppSource(appFile: ByteChefAppFileType): string {
    return readFileSync(join(APPS_DIRECTORY, `${appFile}.tsx.txt`), 'utf-8');
}

export function readAttackingAppSource(appFile: ByteChefAppFileType, attackerOrigin: string): string {
    const source = PHASE_0_ATTACKER_ORIGINS.reduce(
        (replacedSource, phase0Origin) => replacedSource.replaceAll(phase0Origin, attackerOrigin),
        readByteChefAppSource(appFile)
    );

    expect(source, `${appFile} attacks the recording server`).toContain(`http://${attackerOrigin}/`);

    return source;
}

export function createCompileBombSource(nesting: number, sizeInBytes: number): string {
    let source = '';
    let index = 0;

    while (source.length < sizeInBytes) {
        source += `const value${index++} = () => { return a${'<a'.repeat(nesting)}>(1); };\n`;
    }

    return `${source}export default function App(){ return null; }\n`;
}

function toViewerPath(instanceId: string, preview = false): string {
    return `/app-viewer.html?instance=${instanceId}${preview ? '&mode=preview' : ''}`;
}

export async function openViewer(page: Page, instanceId: string, preview = false): Promise<void> {
    await expect(async () => {
        await page.goto(toViewerPath(instanceId, preview));
    }).toPass({timeout: 30000});
}

export async function uploadAssetFile(
    apiContext: APIRequestContext,
    workspaceId: string,
    fileName: string,
    content: string
): Promise<string> {
    const response = await apiContext.post('/api/automation/internal/asset-files/upload', {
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

export async function findApps(
    apiContext: APIRequestContext,
    workspaceId: string,
    name: string
): Promise<AppListItemI[]> {
    const {apps} = await graphql<{apps: AppListItemI[]}>(
        apiContext,
        'query apps($workspaceId: ID!) { apps(workspaceId: $workspaceId) { id name instances { id environmentId } } }',
        {workspaceId}
    );

    return apps.filter((app) => app.name === name);
}

export async function updateAppInstanceStatus(
    apiContext: APIRequestContext,
    instanceId: string,
    status: 'ACTIVE' | 'TERMINATED'
): Promise<void> {
    await graphql(
        apiContext,
        'mutation updateAppInstanceStatus($id: ID!, $status: AppInstanceStatus!) { updateAppInstanceStatus(id: $id, status: $status) { id } }',
        {id: instanceId, status}
    );
}

export async function deleteApps(apiContext: APIRequestContext, workspaceId: string, name: string): Promise<void> {
    for (const app of await findApps(apiContext, workspaceId, name)) {
        for (const instance of app.instances) {
            await updateAppInstanceStatus(apiContext, instance.id, 'TERMINATED');
        }

        await graphql(apiContext, 'mutation deleteApp($id: ID!) { deleteApp(id: $id) }', {id: app.id});
    }
}

export async function createDataTable(
    apiContext: APIRequestContext,
    workspaceId: string,
    baseName: string,
    columns: DataTableColumnI[]
): Promise<string> {
    await graphql(
        apiContext,
        'mutation createDataTable($input: CreateDataTableInput!) { createDataTable(input: $input) }',
        {input: {baseName, columns, environmentId: DEVELOPMENT_ENVIRONMENT_ID, workspaceId}}
    );

    const dataTableIds = await findDataTableIds(apiContext, workspaceId, DEVELOPMENT_ENVIRONMENT_ID, baseName);

    expect(dataTableIds, `data table ${baseName}`).toHaveLength(1);

    return dataTableIds[0];
}

export async function dropDataTables(
    apiContext: APIRequestContext,
    workspaceId: string,
    baseName: string
): Promise<void> {
    for (const environmentId of [PRODUCTION_ENVIRONMENT_ID, DEVELOPMENT_ENVIRONMENT_ID]) {
        for (const tableId of await findDataTableIds(apiContext, workspaceId, environmentId, baseName)) {
            await graphql(
                apiContext,
                'mutation dropDataTable($input: RemoveTableInput!) { dropDataTable(input: $input) }',
                {input: {environmentId, tableId}}
            );
        }
    }
}

async function findDataTableIds(
    apiContext: APIRequestContext,
    workspaceId: string,
    environmentId: string,
    baseName: string
): Promise<string[]> {
    const {dataTables} = await graphql<{dataTables: {baseName: string; id: string}[]}>(
        apiContext,
        'query dataTables($environmentId: ID!, $workspaceId: ID!) { dataTables(environmentId: $environmentId, workspaceId: $workspaceId) { id baseName } }',
        {environmentId, workspaceId}
    );

    return dataTables.filter((dataTable) => dataTable.baseName === baseName).map((dataTable) => dataTable.id);
}

export async function promoteToProduction(
    apiContext: APIRequestContext,
    resourceType: 'APP_INSTANCE' | 'DATA_TABLE',
    sourceId: string
): Promise<{changes: PromotionChangeI[]; targetId: string}> {
    const environments = {
        sourceEnvironmentId: DEVELOPMENT_ENVIRONMENT_ID,
        targetEnvironmentId: PRODUCTION_ENVIRONMENT_ID,
    };

    const {environmentPromotionPreview} = await graphql<{
        environmentPromotionPreview: {changes: PromotionChangeI[]; destructiveChangesHash: string};
    }>(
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
                        kind
                        name
                    }
                    destructiveChangesHash
                }
            }
        `,
        {...environments, resourceType, sourceId}
    );

    const {promoteToEnvironment} = await graphql<{promoteToEnvironment: {targetId: string}}>(
        apiContext,
        PROMOTE_TO_ENVIRONMENT_MUTATION,
        {
            input: {
                ...environments,
                connectionMappings: [],
                expectedDestructiveChangesHash: environmentPromotionPreview.destructiveChangesHash,
                resourceType,
                sourceId,
            },
        }
    );

    return {changes: environmentPromotionPreview.changes, targetId: promoteToEnvironment.targetId};
}

async function createAcceptedApp(
    apiContext: APIRequestContext,
    workspaceId: string,
    name: string,
    assetFileId: string
): Promise<string> {
    const {createApp} = await graphql<{createApp: {appInstance: {app: {id: string}; id: string}}}>(
        apiContext,
        `
            mutation createApp($workspaceId: ID!, $environmentId: ID!, $input: AppInput!) {
                createApp(workspaceId: $workspaceId, environmentId: $environmentId, input: $input) {
                    appInstance {
                        id
                        app {
                            id
                        }
                    }
                }
            }
        `,
        {environmentId: DEVELOPMENT_ENVIRONMENT_ID, input: {hostingTarget: 'BYTECHEF', name}, workspaceId}
    );

    const appId = createApp.appInstance.app.id;

    await graphql(
        apiContext,
        'mutation setByteChefAppSourceDraft($appId: ID!, $assetFileId: ID!) { setByteChefAppSourceDraft(appId: $appId, assetFileId: $assetFileId) }',
        {appId, assetFileId}
    );

    const {byteChefAppSourceDiff} = await graphql<{byteChefAppSourceDiff: {currentSha256: string}}>(
        apiContext,
        'query byteChefAppSourceDiff($appId: ID!) { byteChefAppSourceDiff(appId: $appId) { currentSha256 } }',
        {appId}
    );

    await graphql(
        apiContext,
        'mutation acceptByteChefAppSource($appId: ID!, $sha256: String!) { acceptByteChefAppSource(appId: $appId, sha256: $sha256) }',
        {appId, sha256: byteChefAppSourceDiff.currentSha256}
    );

    return createApp.appInstance.id;
}

export const byteChefAppTest = base.extend<ByteChefAppFixturesType, ByteChefAppWorkerFixturesType>({
    adminApi: [
        async ({}, use, workerInfo) => {
            const adminApi = await createAdminApiContext(workerInfo.project.use.baseURL!);

            await use(adminApi);

            await adminApi.dispose();
        },
        {scope: 'worker'},
    ],
    channel: [
        async ({browserName}, use) => {
            await use(browserName === 'chromium' ? 'chromium' : undefined);
        },
        {scope: 'worker'},
    ],
    cleanUpAfterwards: async ({}, use) => {
        const steps: {action: () => Promise<unknown>; name: string}[] = [];

        await use((name, action) => {
            steps.push({action, name});
        });

        const failures: string[] = [];

        for (const {action, name} of steps.reverse()) {
            await action().catch((error: unknown) => failures.push(`${name}: ${String(error)}`));
        }

        expect(failures, 'steps of the clean-up that failed').toEqual([]);
    },
    createByteChefApp: async ({adminApi, cleanUpAfterwards, workspaceId}, use) => {
        await use(async (source) => {
            const name = `e2e_app_${getRandomString().slice(0, 8)}`;

            const assetFileId = await uploadAssetFile(adminApi, workspaceId, `${name}.tsx`, source);

            cleanUpAfterwards(`delete the file of ${name}`, () => deleteAssetFile(adminApi, assetFileId));
            cleanUpAfterwards(`delete the app ${name}`, () => deleteApps(adminApi, workspaceId, name));

            return {instanceId: await createAcceptedApp(adminApi, workspaceId, name, assetFileId)};
        });
    },
    workspaceId: [
        async ({adminApi}, use) => {
            const workspaces = await internalApi<{id: number; name: string}[]>(adminApi, 'GET', '/workspaces');

            const workspace = workspaces.find((candidate) => candidate.name === 'Default') || workspaces[0];

            expect(workspace, 'the admin has a workspace').toBeTruthy();

            await use(String(workspace.id));
        },
        {scope: 'worker'},
    ],
});
