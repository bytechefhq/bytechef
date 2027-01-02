/* eslint-disable react-hooks/rules-of-hooks -- Playwright fixtures use 'use' callback, not React hooks */
import {type APIRequestContext, type Page, expect, mergeTests} from '@playwright/test';
import * as ts from 'typescript';

import {loginTest} from '../../fixtures';
import {byteChefAppTest, openViewer} from '../../fixtures/byteChefApp';
import {ByteChefAppBuilderPage, clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    type AiHubChatRefI,
    calledToolNames,
    deleteAiHubChatThroughApi,
    prepareAiHub,
    readChatArtifacts,
    readChatToolEvents,
    trackCreatedAiHubChats,
} from '../../utils/aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import {getField} from '../../utils/appFileUtils';
import {
    type AppTableNeedInputI,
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

const BUILD_TOOL_NAME = 'buildByteChefAppUi';

const LIVE_TEST_TIMEOUT = 3600000;

const LIVE_TURN_TIMEOUT = 900000;

const MAX_ANSWERS = 8;

const MAX_REPAIR_ROUNDS = 2;

const OUTDATED_CARD = 'The project changed after this card was made.';

const OLLAMA_MODEL = process.env.PLAYWRIGHT_OLLAMA_MODEL;

const OLLAMA_URL = process.env.PLAYWRIGHT_OLLAMA_URL || 'http://127.0.0.1:11434';

const PREVIEW_SETTLE_TIME = 3000;

const REHEARSAL = process.env.PLAYWRIGHT_LIVE_REHEARSAL as RehearsalType | undefined;

const LIVE_APP = process.env.PLAYWRIGHT_LIVE_APP;

if (LIVE_APP !== undefined && LIVE_APP !== 'damageReports') {
    throw new Error(`PLAYWRIGHT_LIVE_APP is '${LIVE_APP}'. Leave it out or set it to 'damageReports'.`);
}

const DAMAGE_REPORTS = LIVE_APP === 'damageReports';

const DAMAGE_REPORTS_PROMPT =
    'A page where people on site report damage. They write what is broken, add a photo and press Report. Below it, ' +
    'show the reports of everyone with the photo, newest first.';

const REPAIR_QUOTES_PROMPT = 'Let people also attach a repair quote, and let everyone save it from the list.';

const EQUIPMENT_REQUESTS_PROMPT =
    'A page where my team requests equipment and sees the status. People fill in Item and Reason and press Submit ' +
    'request. Below it, show their own requests with the status, newest first, and let them filter by status.';

interface ElementI {
    attributes: Record<string, string>;
    name: string;
}

interface LiveAppI {
    appId: string;
    projectId: number;
}

interface LiveChatI {
    countBuilds: () => Promise<number>;
    getApp: () => LiveAppI;
    readSourceSha256: () => Promise<string | null | undefined>;
    recordedAssistant?: RecordedAssistantI;
    talkUntil: (message: string, isReached: () => Promise<boolean>) => Promise<void>;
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

async function getAcceptedAppSource(adminApi: APIRequestContext, appId: string): Promise<string> {
    const {byteChefAppPublishSource} = await graphql<{byteChefAppPublishSource: {acceptedSource: string}}>(
        adminApi,
        'query byteChefAppPublishSource($appId: ID!) { byteChefAppPublishSource(appId: $appId) { acceptedSource } }',
        {appId}
    );

    return byteChefAppPublishSource.acceptedSource;
}

function getWritableFileColumns({columns, writableColumns}: AppTableNeedInputI): string[] {
    return columns.filter(({name, type}) => type === 'FILE' && writableColumns.includes(name)).map(({name}) => name);
}

function readAttributeValue(initializer?: ts.JsxAttributeValue): string {
    if (!initializer) {
        return 'true';
    }

    const value = ts.isJsxExpression(initializer) ? initializer.expression : initializer;

    if (!value) {
        return '';
    }

    return ts.isStringLiteralLike(value) ? value.text : value.getText();
}

function readElements(source: string): ElementI[] {
    const elements: ElementI[] = [];

    const visit = (node: ts.Node) => {
        if (ts.isJsxOpeningElement(node) || ts.isJsxSelfClosingElement(node)) {
            const attributes = node.attributes.properties
                .filter(ts.isJsxAttribute)
                .map(({initializer, name}) => [name.getText(), readAttributeValue(initializer)]);

            elements.push({attributes: Object.fromEntries(attributes), name: node.tagName.getText()});
        }

        ts.forEachChild(node, visit);
    };

    visit(ts.createSourceFile('App.tsx', source, ts.ScriptTarget.Latest, true, ts.ScriptKind.TSX));

    return elements;
}

function expectPictureField(source: string): void {
    const elements = readElements(source);

    const pictureFields = elements.filter(
        ({attributes, name}) => name === 'FileInput' && 'pictures' in attributes && attributes.pictures !== 'false'
    );

    expect(pictureFields, 'the field of the photo takes pictures').not.toHaveLength(0);

    expect(elements.map(({name}) => name)).toContain('Picture');
}

function expectFieldAndButtonOfColumn(source: string, column: string): void {
    const columnElementNames = readElements(source)
        .filter(({attributes}) => attributes.column === column)
        .map(({name}) => name);

    expect(columnElementNames, `a field for '${column}'`).toContain('FileInput');
    expect(columnElementNames, `a button that saves '${column}'`).toContain('FileButton');
}

async function expectWorkingPreview(page: Page, instanceId: string): Promise<void> {
    const viewerPage = await page.context().newPage();

    await openViewer(viewerPage, instanceId, true);

    const app = viewerPage.frameLocator('iframe');

    await expect(getField(app).first(), 'the form is shown').toBeVisible({timeout: 30000});

    await expect(app.getByRole('button', {name: /^Report\b/}).first()).toBeVisible();

    await viewerPage.waitForTimeout(PREVIEW_SETTLE_TIME);

    await expect(viewerPage.getByText(/^The app reported /), 'the app reported no problem').toBeHidden();
    await expect(viewerPage.locator('main'), 'the app still runs').toHaveCount(0);

    await expect(app.getByRole('alert'), 'the app shows no error').toHaveCount(0);

    await expect(getField(app).first(), 'the form is still shown').toBeVisible();

    await viewerPage.close();
}

const test = mergeTests(loginTest(), byteChefAppTest).extend<{liveChat: LiveChatI}>({
    liveChat: async ({adminApi, authenticatedPage: page, cleanUpAfterwards, workspaceId}, use, testInfo) => {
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

            await use({
                countBuilds: async () => {
                    let buildCount = 0;

                    for (const chat of chats) {
                        const toolNames = calledToolNames(await readChatToolEvents(page, chat));

                        buildCount += toolNames.filter((toolName) => toolName === BUILD_TOOL_NAME).length;
                    }

                    return buildCount;
                },
                getApp: () => liveApp!,
                readSourceSha256,
                recordedAssistant,
                talkUntil,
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
    },
});

const equipmentRequestsTest = DAMAGE_REPORTS ? test.skip : test;

const damageReportsTest = DAMAGE_REPORTS && !REHEARSAL ? test : test.skip;

test.describe('@live Building an app run by ByteChef in an AI Hub chat', () => {
    test.skip(
        !process.env.PLAYWRIGHT_LIVE && !REHEARSAL,
        'Set PLAYWRIGHT_LIVE=1 to run against a live server and model, or PLAYWRIGHT_LIVE_REHEARSAL to rehearse it'
    );

    test.describe.configure({timeout: LIVE_TEST_TIMEOUT});

    equipmentRequestsTest(
        'goes from a sentence over one change to a published app that keeps the status to the server',
        async ({
            adminApi,
            authenticatedPage: page,
            liveChat: {getApp, readSourceSha256, recordedAssistant, talkUntil},
        }) => {
            await test.step('the assistant builds the app', async () => {
                await talkUntil(EQUIPMENT_REQUESTS_PROMPT, async () => !!(await readSourceSha256()));

                if (recordedAssistant) {
                    expect(
                        recordedAssistant.requests[0].offeredToolNames,
                        'a rehearsal needs a server with tool search, like the one of a live run'
                    ).toContain(TOOL_SEARCH_TOOL_NAME);
                }
            });

            const {appId} = getApp();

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
        }
    );

    damageReportsTest(
        'plans photos of damage for everyone, and then a file that everyone can save',
        async ({adminApi, authenticatedPage: page, liveChat: {countBuilds, getApp, readSourceSha256, talkUntil}}) => {
            await test.step('the assistant builds a page with a photo in each report', async () => {
                await talkUntil(DAMAGE_REPORTS_PROMPT, async () => !!(await readSourceSha256()));
            });

            const {appId} = getApp();

            const firstTables = (await getAppNeeds(adminApi, appId)).tables;

            const reportTable = firstTables.find((table) => getWritableFileColumns(table).length > 0)!;

            const firstBuildCount = await countBuilds();

            await test.step('everyone sees the photos that people add', async () => {
                expect(reportTable, 'a table has a file column that people fill').toBeDefined();

                expect(reportTable.operations).toEqual(expect.arrayContaining(['READ', 'CREATE']));

                expect(reportTable.ownerColumn ?? null, 'the reports of everyone are shown').toBeNull();

                expectPictureField(await getAcceptedAppSource(adminApi, appId));

                expect(firstBuildCount, 'builds of the first page').toBeLessThanOrEqual(1 + MAX_REPAIR_ROUNDS);
            });

            const instanceId = await getAppPreviewInstanceId(adminApi, appId);

            await test.step('the first page runs', async () => expectWorkingPreview(page, instanceId));

            const firstSourceSha256 = await readSourceSha256();

            await test.step('the assistant adds the repair quote', async () => {
                await talkUntil(REPAIR_QUOTES_PROMPT, async () => (await readSourceSha256()) !== firstSourceSha256);
            });

            await test.step('the quote is a new column of the same table, and everyone can save it', async () => {
                const {tables} = await getAppNeeds(adminApi, appId);

                const getTableNames = (tableNeeds: AppTableNeedInputI[]) =>
                    tableNeeds.map(({tableName}) => tableName).sort();

                expect(getTableNames(tables)).toEqual(getTableNames(firstTables));

                const changedTable = tables.find(({tableName}) => tableName === reportTable.tableName)!;

                const firstFileColumns = getWritableFileColumns(reportTable);
                const fileColumns = getWritableFileColumns(changedTable);

                expect(fileColumns).toEqual(expect.arrayContaining(firstFileColumns));
                expect(fileColumns).toHaveLength(firstFileColumns.length + 1);

                const newColumn = fileColumns.find((column) => !firstFileColumns.includes(column))!;

                expectFieldAndButtonOfColumn(await getAcceptedAppSource(adminApi, appId), newColumn);

                expect((await countBuilds()) - firstBuildCount, 'builds of the change').toBeLessThanOrEqual(
                    1 + MAX_REPAIR_ROUNDS
                );
            });

            await test.step('the changed page runs', async () => expectWorkingPreview(page, instanceId));
        }
    );
});
