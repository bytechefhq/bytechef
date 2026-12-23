import {type APIRequestContext, type Page, expect, mergeTests} from '@playwright/test';

import {loginTest} from '../../fixtures';
import {byteChefAppTest, openViewer} from '../../fixtures/byteChefApp';
import {ByteChefAppBuilderPage} from '../../pages/byteChefAppBuilderPage';
import {
    type RecordedToolEventI,
    deleteAiHubChatThroughApi,
    listWorkspaceProjects,
    prepareAiHub,
    readChatToolEvents,
    trackCreatedAiHubChats,
} from '../../utils/aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import {
    deleteAppProject,
    dropDataTables,
    getAppDraft,
    getAppNeeds,
    getAppPreviewInstanceId,
    getProjectApps,
} from '../../utils/appUtils';
import {hideReactQueryDevtools, lastUsedModelStorageKey} from '../../utils/copilotUtils';
import getRandomString from '../../utils/getRandomString';
import {graphql, sendInternalApi} from '../../utils/rbacUtils';
import {type ScriptedHubModelI, pointOllamaAt} from '../../utils/scriptedHubModel';

const test = mergeTests(loginTest(), byteChefAppTest);

const LIVE_TEST_TIMEOUT = 3600000;

const LIVE_TURN_TIMEOUT = 900000;

const MAX_ANSWERS = 8;

const OLLAMA_MODEL = process.env.PLAYWRIGHT_OLLAMA_MODEL;

const OLLAMA_URL = process.env.PLAYWRIGHT_OLLAMA_URL || 'http://127.0.0.1:11434';

const EQUIPMENT_REQUESTS_PROMPT =
    'A page where my team requests equipment and sees the status. People fill in Item and Reason and press Submit ' +
    'request. Below it, show their own requests with the status, newest first, and let them filter by status.';

interface LiveAppI {
    appId: string;
    projectId: number;
}

async function prepareOllamaModel(page: Page, workspaceId: string, modelName: string): Promise<() => Promise<void>> {
    const model = {model: modelName, provider: 'ai.provider.ollama'};

    await page.addInitScript(({key, value}) => window.localStorage.setItem(key, value), {
        key: lastUsedModelStorageKey(Number(workspaceId)),
        value: JSON.stringify(model),
    });

    await prepareAiHub(page, {
        defaultModel: model,
        providerCatalog: [
            {
                componentName: 'ollama',
                enabled: true,
                icon: null,
                key: model.provider,
                models: [
                    {
                        label: modelName,
                        name: modelName,
                        supportsReasoningEffort: false,
                        supportsReasoningEffortOff: false,
                    },
                ],
                name: 'Ollama',
                reasoningEffortLevels: [],
                supportsModelById: false,
            },
        ],
    });

    return pointOllamaAt(page, OLLAMA_URL, DEVELOPMENT_ENVIRONMENT_ID);
}

const getAppIdsOfToolCalls = (toolEvents: RecordedToolEventI[]) =>
    toolEvents
        .filter((toolEvent) => toolEvent.kind === 'call')
        .map((toolEvent) => String(JSON.parse(toolEvent.arguments || '{}').appId));

async function findNewApp(
    adminApi: APIRequestContext,
    page: Page,
    workspaceId: string,
    previousProjectIds: number[],
    appIdsOfChat: string[]
): Promise<LiveAppI | undefined> {
    const projects = await listWorkspaceProjects(page, Number(workspaceId));

    for (const {id} of projects.filter((project) => !previousProjectIds.includes(project.id))) {
        const app = (await getProjectApps(adminApi, id)).find((projectApp) => appIdsOfChat.includes(projectApp.id));

        if (app) {
            return {appId: app.id, projectId: id};
        }
    }

    return undefined;
}

async function getPublishedVersions(adminApi: APIRequestContext, appId: string): Promise<number[]> {
    const {appVersions} = await graphql<{appVersions: {projectVersion: number}[]}>(
        adminApi,
        'query appVersions($appId: ID!) { appVersions(appId: $appId) { projectVersion } }',
        {appId}
    );

    return appVersions.map(({projectVersion}) => projectVersion);
}

test.describe('@live Building an app run by ByteChef in an AI Hub chat', () => {
    test.skip(!process.env.PLAYWRIGHT_LIVE, 'Set PLAYWRIGHT_LIVE=1 to run against a live server and model');

    test.describe.configure({timeout: LIVE_TEST_TIMEOUT});

    test('goes from a sentence over one change to a published app that keeps the status to the server', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }, testInfo) => {
        const {chats} = trackCreatedAiHubChats(page);

        const restoreProvider = OLLAMA_MODEL
            ? await prepareOllamaModel(page, workspaceId, OLLAMA_MODEL)
            : async () => hideReactQueryDevtools(page);

        const previousProjectIds = (await listWorkspaceProjects(page, Number(workspaceId))).map(({id}) => id);

        const builderPage = new ByteChefAppBuilderPage(page, {} as ScriptedHubModelI);

        const {aiHubPage, allowButton} = builderPage;

        let answerCount = 0;

        const talkUntil = async (message: string, isReached: () => Promise<boolean>) => {
            await aiHubPage.sendAndWaitForTurnEnd(message, LIVE_TURN_TIMEOUT);

            for (let round = 0; round < MAX_ANSWERS; round++) {
                if (await allowButton.isVisible()) {
                    await expect(allowButton).toBeEnabled({timeout: 60000});

                    await allowButton.click();

                    await expect(allowButton).toBeHidden({timeout: 60000});

                    await aiHubPage.waitForTurnEnd(LIVE_TURN_TIMEOUT);

                    continue;
                }

                if (await isReached()) {
                    return;
                }

                answerCount++;

                await aiHubPage.sendAndWaitForTurnEnd(
                    `Use your best judgement and go on (${answerCount}).`,
                    LIVE_TURN_TIMEOUT
                );
            }

            expect(await isReached(), `the assistant did what "${message}" asks for`).toBe(true);
        };

        let liveApp: LiveAppI | undefined;

        const findAppOfChat = async () => {
            const toolEvents = await Promise.all(chats.map((chat) => readChatToolEvents(page, chat)));

            return findNewApp(adminApi, page, workspaceId, previousProjectIds, getAppIdsOfToolCalls(toolEvents.flat()));
        };

        const readSourceSha256 = async () => {
            liveApp = liveApp ?? (await findAppOfChat());

            return liveApp ? (await getAppDraft(adminApi, liveApp.appId)).sourceSha256 : undefined;
        };

        try {
            await builderPage.goto();

            await test.step('the assistant builds the app', async () => {
                await talkUntil(EQUIPMENT_REQUESTS_PROMPT, async () => !!(await readSourceSha256()));
            });

            const {appId} = liveApp!;

            const firstSourceSha256 = await readSourceSha256();

            await test.step('the assistant changes the app', async () => {
                await talkUntil(
                    'Change the heading of the page to "Equipment desk".',
                    async () => (await readSourceSha256()) !== firstSourceSha256
                );
            });

            await test.step('the assistant publishes the app', async () => {
                const previousVersions = await getPublishedVersions(adminApi, appId);

                await talkUntil(
                    'Publish the app.',
                    async () => (await getPublishedVersions(adminApi, appId)).length > previousVersions.length
                );
            });

            const {tables} = await getAppNeeds(adminApi, appId);

            const instanceId = await getAppPreviewInstanceId(adminApi, appId);

            await test.step('a request is submitted and waits for a decision', async () => {
                const viewerPage = await page.context().newPage();

                await openViewer(viewerPage, instanceId, true);

                const app = viewerPage.frameLocator('iframe');

                const item = `Monitor ${getRandomString().slice(0, 8)}`;

                await expect(app.getByRole('heading', {name: 'Equipment desk'})).toBeVisible({timeout: 30000});

                await app.getByLabel('Item').fill(item);
                await app.getByLabel('Reason').fill('For my desk');

                await app.getByRole('button', {name: 'Submit request'}).click();

                await expect(app.getByText(item).first()).toBeVisible({timeout: 30000});
                await expect(app.getByRole('cell', {exact: true, name: 'Waiting'}).first()).toBeVisible();

                await viewerPage.close();
            });

            await test.step('a request that brings its own status is refused', async () => {
                expect(tables, 'the app needs one table').toHaveLength(1);

                const [{key, writableColumns}] = tables;

                const values = Object.fromEntries(writableColumns.map((columnName) => [columnName, 'Forged']));

                const response = await sendInternalApi(
                    adminApi,
                    'POST',
                    `/api/automation/internal/bytechef-app-instances/${instanceId}/calls`,
                    {key, method: 'insert', values: {...values, status: 'Approved'}}
                );

                expect(response.status(), await response.text()).toBe(400);
                expect(await response.text()).toContain("The app may not write the column 'status'");
            });
        } finally {
            const newApp = liveApp ?? (await findAppOfChat());

            for (const chat of chats) {
                await testInfo.attach(`tool events of chat ${chat.id}`, {
                    body: JSON.stringify(await readChatToolEvents(page, chat), null, 2),
                    contentType: 'application/json',
                });

                await deleteAiHubChatThroughApi(page, chat);
            }

            if (newApp) {
                for (const {tableName} of (await getAppNeeds(adminApi, newApp.appId)).tables) {
                    cleanUpAfterwards(`drop the data tables ${tableName}`, () =>
                        dropDataTables(adminApi, workspaceId, tableName)
                    );
                }

                cleanUpAfterwards(`delete the project ${newApp.projectId}`, () =>
                    deleteAppProject(adminApi, workspaceId, newApp.projectId)
                );
            }

            await restoreProvider();
        }
    });
});
