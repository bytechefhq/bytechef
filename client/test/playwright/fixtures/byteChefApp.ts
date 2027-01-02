/* eslint-disable react-hooks/rules-of-hooks, no-empty-pattern -- Playwright fixtures use 'use' callback, not React hooks */
import {type APIRequestContext, type Page, expect, test as base} from '@playwright/test';
import {readFileSync} from 'fs';
import {join} from 'path';

import {
    type AppProjectI,
    acceptAppDraft,
    createApp,
    createAppProject,
    deleteAppProject,
    deleteAssetFile,
    getAppPreviewInstanceId,
    setAppSource,
    uploadAssetFile,
} from '../utils/appUtils';
import getRandomString from '../utils/getRandomString';
import {createAdminApiContext, internalApi} from '../utils/rbacUtils';

const APPS_DIRECTORY = join(__dirname, 'apps');

const PHASE_0_ATTACKER_ORIGINS = ['127.0.0.1:8792', '127.0.0.1:8892'];

export type ByteChefAppFileType =
    | 'askWorkflow'
    | 'charts'
    | 'chat'
    | 'equipmentRequests'
    | 'evil7'
    | 'exfil'
    | 'fileField'
    | 'files'
    | 'floodcall'
    | 'floodui'
    | 'focus'
    | 'forgedRequests'
    | 'hostileChart'
    | 'hostileFiles'
    | 'hostileLinks'
    | 'links'
    | 'linksAndDownloads'
    | 'openFileForm'
    | 'photoRequests'
    | 'pictures'
    | 'summaries';

export type ByteChefAppFixturesType = {
    cleanUpAfterwards: (name: string, action: () => Promise<unknown>) => void;
    createByteChefApp: (source: string) => Promise<{appId: string; instanceId: string; projectId: number}>;
    createProjectForApps: (name: string) => Promise<AppProjectI>;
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

export function replaceInSource(source: string, replacements: Record<string, string>): string {
    return Object.entries(replacements).reduce((replacedSource, [text, replacement]) => {
        expect(replacedSource.split(text), `the source contains "${text}" once`).toHaveLength(2);

        return replacedSource.replace(text, () => replacement);
    }, source);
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
    createByteChefApp: async ({adminApi, cleanUpAfterwards, createProjectForApps, workspaceId}, use) => {
        await use(async (source) => {
            const name = `e2e_app_${getRandomString().slice(0, 8)}`;

            const assetFileId = await uploadAssetFile(adminApi, workspaceId, `${name}.tsx`, source);

            cleanUpAfterwards(`delete the file of ${name}`, () => deleteAssetFile(adminApi, assetFileId));

            const project = await createProjectForApps(name);

            const appId = await createApp(adminApi, project.id, name);

            await setAppSource(adminApi, appId, assetFileId);

            await acceptAppDraft(adminApi, appId);

            return {appId, instanceId: await getAppPreviewInstanceId(adminApi, appId), projectId: project.id};
        });
    },
    createProjectForApps: async ({adminApi, cleanUpAfterwards, workspaceId}, use) => {
        await use(async (name) => {
            const project = await createAppProject(adminApi, workspaceId, name);

            cleanUpAfterwards(`delete the project ${name}`, () => deleteAppProject(adminApi, workspaceId, project.id));

            return project;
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
