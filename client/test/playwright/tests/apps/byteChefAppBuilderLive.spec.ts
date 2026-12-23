import {type APIRequestContext, type Page, expect, mergeTests} from '@playwright/test';

import {loginTest} from '../../fixtures';
import {byteChefAppTest, openViewer} from '../../fixtures/byteChefApp';
import {ByteChefAppBuilderPage, clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    type AiHubChatRefI,
    deleteAiHubChatThroughApi,
    prepareAiHub,
    readChatArtifacts,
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
} from '../../utils/appUtils';
import {hideReactQueryDevtools, lastUsedModelStorageKey} from '../../utils/copilotUtils';
import getRandomString from '../../utils/getRandomString';
import {graphql, sendInternalApi} from '../../utils/rbacUtils';
import {type RecordedAssistantI, type RehearsalType, startRecordedAssistant} from '../../utils/recordedAssistant';
import {
    SCRIPTED_MODEL_SELECTION,
    type ScriptedHubModelI,
    TOOL_SEARCH_TOOL_NAME,
    pointOllamaAt,
} from '../../utils/scriptedHubModel';

const test = mergeTests(loginTest(), byteChefAppTest);

const LIVE_TEST_TIMEOUT = 3600000;

const LIVE_TURN_TIMEOUT = 900000;

const MAX_ANSWERS = 8;

const OUTDATED_CARD = 'The project changed after this card was made.';

const OLLAMA_MODEL = process.env.PLAYWRIGHT_OLLAMA_MODEL;

const OLLAMA_URL = process.env.PLAYWRIGHT_OLLAMA_URL || 'http://127.0.0.1:11434';

const REHEARSAL = process.env.PLAYWRIGHT_LIVE_REHEARSAL as RehearsalType | undefined;

const EQUIPMENT_REQUESTS_PROMPT =
    'A page where my team requests equipment and sees the status. People fill in Item and Reason and press Submit ' +
    'request. Below it, show their own requests with the status, newest first, and let them filter by status.';

interface LiveAppI {
    appId: string;
    projectId: number;
}

async function prepareOllamaModel(
    page: Page,
    workspaceId: string,
    modelName: string,
    ollamaUrl: string
): Promise<() => Promise<void>> {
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

    return pointOllamaAt(page, ollamaUrl, DEVELOPMENT_ENVIRONMENT_ID);
}

async function findCreatedApp(
    adminApi: APIRequestContext,
    chats: Omit<AiHubChatRefI, 'threadId'>[],
    page: Page
): Promise<LiveAppI | undefined> {
    for (const chat of chats) {
        const createdApp = (await readChatArtifacts(page, chat)).find(
            ({action, type}) => action === 'CREATED' && type === 'APP'
        );

        if (createdApp) {
            const {app} = await graphql<{app: {projectId: string}}>(
                adminApi,
                'query app($id: ID!) { app(id: $id) { projectId } }',
                {id: createdApp.artifactId}
            );

            return {appId: createdApp.artifactId, projectId: Number(app.projectId)};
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
    test.skip(
        !process.env.PLAYWRIGHT_LIVE && !REHEARSAL,
        'Set PLAYWRIGHT_LIVE=1 to run against a live server and model, or PLAYWRIGHT_LIVE_REHEARSAL to rehearse it'
    );

    test.describe.configure({timeout: LIVE_TEST_TIMEOUT});

    test('goes from a sentence over one change to a published app that keeps the status to the server', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }, testInfo) => {
        const {chats} = trackCreatedAiHubChats(page);

        const recordedAssistant: RecordedAssistantI | undefined = REHEARSAL
            ? await startRecordedAssistant(REHEARSAL, workspaceId)
            : undefined;

        const modelName = recordedAssistant ? SCRIPTED_MODEL_SELECTION.model : OLLAMA_MODEL;

        const restoreProvider = modelName
            ? await prepareOllamaModel(page, workspaceId, modelName, recordedAssistant?.model.baseUrl ?? OLLAMA_URL)
            : async () => hideReactQueryDevtools(page);

        const builderPage = new ByteChefAppBuilderPage(page, {} as ScriptedHubModelI);

        const {aiHubPage, allowButton, approvalCard, denyButton} = builderPage;

        let answerCount = 0;

        const decide = async () => {
            const allowable = await builderPage.openUnreadSources().then(
                () => true,
                () => false
            );

            const cardText = await approvalCard.innerText();

            if (!allowable) {
                expect(cardText, 'only an outdated card may stay closed').toContain(OUTDATED_CARD);
            }

            const decisionButton = allowable ? allowButton : denyButton;

            const cardCount = await aiHubPage.toolApprovalCards.count();

            const decidedCard = aiHubPage.toolApprovalCards.nth(cardCount - 1);

            await decisionButton.click();

            await expect(decidedCard.getByRole('button', {exact: true, name: 'Allow'})).toBeHidden({timeout: 60000});

            await aiHubPage.stopGeneratingButton.waitFor({timeout: 10000}).catch(() => undefined);

            await aiHubPage.waitForTurnEnd(LIVE_TURN_TIMEOUT);
        };

        const talkUntil = async (message: string, isReached: () => Promise<boolean>) => {
            await aiHubPage.sendAndWaitForTurnEnd(message, LIVE_TURN_TIMEOUT);

            for (let round = 0; round < MAX_ANSWERS; round++) {
                if (await allowButton.isVisible()) {
                    await decide();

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

        const readSourceSha256 = async () => {
            liveApp = liveApp ?? (await findCreatedApp(adminApi, chats, page));

            return liveApp ? (await getAppDraft(adminApi, liveApp.appId)).sourceSha256 : undefined;
        };

        try {
            await builderPage.goto();

            await test.step('the assistant builds the app', async () => {
                await talkUntil(EQUIPMENT_REQUESTS_PROMPT, async () => !!(await readSourceSha256()));

                if (recordedAssistant) {
                    expect(
                        recordedAssistant.requests[0].offeredToolNames,
                        'a rehearsal needs a server with tool search, like the one of a live run'
                    ).toContain(TOOL_SEARCH_TOOL_NAME);
                }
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

            const requestTable = tables.find(({operations}) => operations.includes('CREATE'))!;

            expect(requestTable, 'the app stores the requests in a table').toBeDefined();

            const {key, serverSetValues, writableColumns} = requestTable;

            const statusValue = serverSetValues.find(({type}) => type === 'CONSTANT')!;

            expect(statusValue, 'the server sets the first status').toBeDefined();

            const instanceId = await getAppPreviewInstanceId(adminApi, appId);

            await test.step('a request is submitted and waits for a decision', async () => {
                const viewerPage = await page.context().newPage();

                await openViewer(viewerPage, instanceId, true);

                const app = viewerPage.frameLocator('iframe');

                const item = `Monitor ${getRandomString().slice(0, 8)}`;

                await expect(app.getByRole('heading', {name: 'Equipment desk'}).first()).toBeVisible({timeout: 30000});

                await app
                    .getByRole('textbox', {name: /^Item\b/})
                    .first()
                    .fill(item);
                await app
                    .getByRole('textbox', {name: /^Reason\b/})
                    .first()
                    .fill('For my desk');

                await clickWhenPointerArrives(app.getByRole('button', {name: 'Submit request'}).first());

                const request = app
                    .locator(':is(article, div, li, tr):not(:has(select))')
                    .filter({hasText: item})
                    .filter({hasText: String(statusValue.value)});

                await expect(request.last()).toBeVisible({timeout: 30000});

                await viewerPage.close();
            });

            await test.step('a request that brings its own status is refused', async () => {
                const values = Object.fromEntries(writableColumns.map((columnName) => [columnName, 'Forged']));

                const response = await sendInternalApi(
                    adminApi,
                    'POST',
                    `/api/automation/internal/bytechef-app-instances/${instanceId}/calls`,
                    {key, method: 'insert', values: {...values, [statusValue.column]: 'Approved'}}
                );

                expect(response.status(), await response.text()).toBe(400);
                expect(await response.text()).toContain(`The app may not write the column '${statusValue.column}'`);
            });
        } finally {
            const newApp = liveApp ?? (await findCreatedApp(adminApi, chats, page));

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

            if (recordedAssistant) {
                await testInfo.attach('requests to the recorded assistant', {
                    body: JSON.stringify(recordedAssistant.requests, null, 2),
                    contentType: 'application/json',
                });

                await recordedAssistant.model.close();
            }
        }
    });
});
