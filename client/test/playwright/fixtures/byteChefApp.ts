/* eslint-disable react-hooks/rules-of-hooks, no-empty-pattern -- Playwright fixtures use 'use' callback, not React hooks */
import {APIRequestContext, expect, request, test as base} from '@playwright/test';
import {readFileSync} from 'fs';
import {join} from 'path';

import {TEST_USER} from '../utils/constants';
import getRandomString from '../utils/getRandomString';
import {graphql} from '../utils/rbacUtils';

export const DEVELOPMENT_ENVIRONMENT_ID = '0';

export const PRODUCTION_ENVIRONMENT_ID = '2';

export const PHASE_0_ATTACKER_ORIGINS = ['127.0.0.1:8792', '127.0.0.1:8892'];

const APPS_DIRECTORY = join(__dirname, 'apps');

export type ByteChefAppFileType = 'equipmentRequests' | 'evil7' | 'exfil' | 'floodcall' | 'floodui' | 'focus';

export interface ByteChefAppI {
    appId: string;
    assetFileId: string;
    instanceId: string;
    name: string;
    sha256: string;
}

export interface CreateByteChefAppPropsI {
    accept?: boolean;
    environmentId?: string;
    portalDiscoverable?: boolean;
    source: string;
    sourceFileName?: string;
}

export interface DataTableColumnI {
    name: string;
    type: 'BOOLEAN' | 'DATE' | 'DATE_TIME' | 'INTEGER' | 'NUMBER' | 'STRING';
}

export type ByteChefAppFixturesType = {
    createByteChefApp: (props: CreateByteChefAppPropsI) => Promise<ByteChefAppI>;
};

export type ByteChefAppWorkerFixturesType = {
    adminApi: APIRequestContext;
    workspaceId: string;
};

export function readByteChefAppSource(appFile: ByteChefAppFileType, attackerOrigin?: string): string {
    const source = readFileSync(join(APPS_DIRECTORY, `${appFile}.tsx.txt`), 'utf-8');

    if (!attackerOrigin) {
        return source;
    }

    return PHASE_0_ATTACKER_ORIGINS.reduce(
        (replacedSource, phase0Origin) => replacedSource.replaceAll(phase0Origin, attackerOrigin),
        source
    );
}

export function createCompileBombSource(nesting = 1000, sizeInBytes = 32000): string {
    let source = '';
    let index = 0;

    while (source.length < sizeInBytes) {
        source += `const value${index++} = () => { return a${'<a'.repeat(nesting)}>(1); };\n`;
    }

    return `${source}export default function App(){ return null; }\n`;
}

export function toViewerPath(instanceId: string, preview = false): string {
    return `/app-viewer.html?instance=${instanceId}${preview ? '&mode=preview' : ''}`;
}

export async function getXsrfToken(apiContext: APIRequestContext): Promise<string> {
    await apiContext.get('/api/account');

    const storageState = await apiContext.storageState();

    return storageState.cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value || '';
}

export async function createSignedInApiContext(
    baseURL: string,
    email: string,
    password: string
): Promise<APIRequestContext> {
    const apiContext = await request.newContext({baseURL});

    const response = await apiContext.post('/api/authentication', {
        form: {password, 'remember-me': 'false', username: email},
        headers: {'X-XSRF-TOKEN': await getXsrfToken(apiContext)},
    });

    expect(response.ok(), `sign-in of ${email} answered ${response.status()}`).toBe(true);

    return apiContext;
}

export async function uploadAssetFile(
    apiContext: APIRequestContext,
    workspaceId: string,
    environmentId: string,
    fileName: string,
    content: string
): Promise<string> {
    const response = await apiContext.post('/api/automation/internal/asset-files/upload', {
        headers: {'X-XSRF-TOKEN': await getXsrfToken(apiContext)},
        multipart: {
            environment: environmentId,
            file: {buffer: Buffer.from(content, 'utf-8'), mimeType: 'text/plain', name: fileName},
            workspaceId,
        },
    });

    expect(response.ok(), `upload of ${fileName} failed: ${response.status()} ${await response.text()}`).toBe(true);

    const {id} = (await response.json()) as {id: number};

    return String(id);
}

export async function getSourceSha256(apiContext: APIRequestContext, appId: string): Promise<string> {
    const {byteChefAppSourceDiff} = await graphql<{byteChefAppSourceDiff: {currentSha256: string}}>(
        apiContext,
        'query byteChefAppSourceDiff($appId: ID!) { byteChefAppSourceDiff(appId: $appId) { currentSha256 } }',
        {appId}
    );

    return byteChefAppSourceDiff.currentSha256;
}

export async function createByteChefAppInstance(
    apiContext: APIRequestContext,
    workspaceId: string,
    {environmentId = DEVELOPMENT_ENVIRONMENT_ID, portalDiscoverable = false}: Partial<CreateByteChefAppPropsI> = {}
): Promise<{appId: string; instanceId: string; name: string}> {
    const name = `e2e_app_${getRandomString().slice(0, 8)}`;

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
        {environmentId, input: {hostingTarget: 'BYTECHEF', name, portalDiscoverable}, workspaceId}
    );

    return {appId: createApp.appInstance.app.id, instanceId: createApp.appInstance.id, name};
}

export async function setSourceDraft(
    apiContext: APIRequestContext,
    workspaceId: string,
    appId: string,
    fileName: string,
    source: string
): Promise<string> {
    const assetFileId = await uploadAssetFile(apiContext, workspaceId, DEVELOPMENT_ENVIRONMENT_ID, fileName, source);

    await graphql(
        apiContext,
        'mutation setByteChefAppSourceDraft($appId: ID!, $assetFileId: ID!) { setByteChefAppSourceDraft(appId: $appId, assetFileId: $assetFileId) }',
        {appId, assetFileId}
    );

    return assetFileId;
}

export async function acceptSource(apiContext: APIRequestContext, appId: string, sha256: string): Promise<void> {
    await graphql(
        apiContext,
        'mutation acceptByteChefAppSource($appId: ID!, $sha256: String!) { acceptByteChefAppSource(appId: $appId, sha256: $sha256) }',
        {appId, sha256}
    );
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

    return findDataTableId(apiContext, workspaceId, DEVELOPMENT_ENVIRONMENT_ID, baseName);
}

export async function findDataTableId(
    apiContext: APIRequestContext,
    workspaceId: string,
    environmentId: string,
    baseName: string
): Promise<string> {
    const {dataTables} = await graphql<{dataTables: {baseName: string; id: string}[]}>(
        apiContext,
        'query dataTables($environmentId: ID!, $workspaceId: ID!) { dataTables(environmentId: $environmentId, workspaceId: $workspaceId) { id baseName } }',
        {environmentId, workspaceId}
    );

    const dataTable = dataTables.find((candidate) => candidate.baseName === baseName);

    expect(dataTable, `data table ${baseName} in environment ${environmentId}`).toBeTruthy();

    return dataTable!.id;
}

export interface PromotionChangeI {
    assetType: string;
    kind: string;
    name: string;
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
        `
            mutation promoteToEnvironment($input: PromoteToEnvironmentInput!) {
                promoteToEnvironment(input: $input) {
                    targetId
                }
            }
        `,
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

export async function deleteDataTableQuietly(
    apiContext: APIRequestContext,
    environmentId: string,
    tableId: string
): Promise<void> {
    await graphql(apiContext, 'mutation dropDataTable($input: RemoveTableInput!) { dropDataTable(input: $input) }', {
        input: {environmentId, tableId},
    }).catch(() => undefined);
}

export async function deleteByteChefAppQuietly(apiContext: APIRequestContext, appId: string): Promise<void> {
    const {app} = await graphql<{app: {instances: {id: string}[]}}>(
        apiContext,
        'query app($id: ID!) { app(id: $id) { instances { id } } }',
        {id: appId}
    ).catch(() => ({app: {instances: []}}));

    for (const instance of app.instances) {
        await graphql(
            apiContext,
            'mutation updateAppInstanceStatus($id: ID!, $status: AppInstanceStatus!) { updateAppInstanceStatus(id: $id, status: $status) { id } }',
            {id: instance.id, status: 'TERMINATED'}
        ).catch(() => undefined);
    }

    await graphql(apiContext, 'mutation deleteApp($id: ID!) { deleteApp(id: $id) }', {id: appId}).catch(
        () => undefined
    );
}

export const byteChefAppTest = base.extend<ByteChefAppFixturesType, ByteChefAppWorkerFixturesType>({
    adminApi: [
        async ({}, use, workerInfo) => {
            const adminApi = await createSignedInApiContext(
                workerInfo.project.use.baseURL || 'http://127.0.0.1:5173',
                TEST_USER.email,
                TEST_USER.password
            );

            await use(adminApi);

            await adminApi.dispose();
        },
        {scope: 'worker'},
    ],
    createByteChefApp: async ({adminApi, workspaceId}, use) => {
        const appIds: string[] = [];

        await use(async ({accept = true, environmentId, portalDiscoverable, source, sourceFileName}) => {
            const {appId, instanceId, name} = await createByteChefAppInstance(adminApi, workspaceId, {
                environmentId,
                portalDiscoverable,
            });

            appIds.push(appId);

            const assetFileId = await setSourceDraft(
                adminApi,
                workspaceId,
                appId,
                sourceFileName || `${name}.tsx`,
                source
            );

            const sha256 = await getSourceSha256(adminApi, appId);

            if (accept) {
                await acceptSource(adminApi, appId, sha256);
            }

            return {appId, assetFileId, instanceId, name, sha256};
        });

        for (const appId of appIds) {
            await deleteByteChefAppQuietly(adminApi, appId);
        }
    },
    workspaceId: [
        async ({adminApi}, use) => {
            const response = await adminApi.get('/api/automation/internal/workspaces');

            const workspaces = (await response.json()) as {id: number; name: string}[];

            const workspace = workspaces.find((candidate) => candidate.name === 'Default') || workspaces[0];

            expect(workspace, 'the admin has a workspace').toBeTruthy();

            await use(String(workspace.id));
        },
        {scope: 'worker'},
    ],
});
