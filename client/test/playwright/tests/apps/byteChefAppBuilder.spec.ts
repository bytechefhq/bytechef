import {type APIRequestContext, type FrameLocator, type Page, expect, mergeTests} from '@playwright/test';
import {readFileSync} from 'fs';
import {join} from 'path';

import {aiHubChatsTest, loginTest, scriptedAssistantTest} from '../../fixtures';
import {byteChefAppTest, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {
    ByteChefAppBuilderPage,
    type ByteChefAppBuilderStateI,
    clickWhenPointerArrives,
    toolCall,
} from '../../pages/byteChefAppBuilderPage';
import {
    deleteAiHubChatThroughApi,
    prepareAiHub,
    readChatArtifacts,
    trackCreatedAiHubChats,
} from '../../utils/aiHubUtils';
import {type TestFileI, chooseThroughWindow, clickButton, createPhoto, getField} from '../../utils/appFileUtils';
import {openProjectTab, openPublishDialog} from '../../utils/appPageUtils';
import {
    activateApp,
    confirmAppNeeds,
    deleteAppProject,
    deleteAssetFile,
    dropDataTables,
    enableAppInstance,
    enableProjectDeployment,
    findDataTableIds,
    getDataTableRows,
    getDeployedApps,
    getProjectDeployments,
    promote,
    showAppInPortal,
} from '../../utils/appUtils';
import {TEST_DATABASE, executeSql} from '../../utils/databaseUtils';
import getRandomString from '../../utils/getRandomString';
import {login} from '../../utils/login';
import {ENVIRONMENT_IDS, graphql, internalApi} from '../../utils/rbacUtils';
import {
    SCRIPTED_MODEL_SELECTION,
    SCRIPTED_PROVIDER_CATALOG,
    type ScriptedHubModelI,
} from '../../utils/scriptedHubModel';
import {type ScriptedToolCallI} from '../../utils/scriptedModel';

const test = mergeTests(loginTest(), scriptedAssistantTest, byteChefAppTest, aiHubChatsTest);

const SECOND_USER = {
    email: process.env.PLAYWRIGHT_SECOND_USER_EMAIL || 'user@localhost.com',
    password: process.env.PLAYWRIGHT_SECOND_USER_PASSWORD || 'user',
};

const AFTER_EARLY_TIME = 800;

const EXEMPT_MODE = 1;

const FILE_TEXTS_LABEL = 'What this use of the table opens';

const OPEN_FILES_SENTENCE = 'Everyone who can see a row can also open its file.';

const PHOTO_REQUESTS_CALLS = join(__dirname, '../../fixtures/apps/photoRequestsCalls.json');

const RECEIPT_FIELD = `
                            <FileInput
                                tableKey="requests"
                                column="receipt"
                                label="Receipt"
                                value={receipt}
                                onChange={setReceipt}
                                disabled={sending}
                            />
`;

const RECEIPT_COLUMN = `
                                {
                                    key: 'receipt',
                                    title: 'Receipt',
                                    render: (row: any) =>
                                        row.receipt && (
                                            <FileButton tableKey="requests" column="receipt" rowId={row.id}>
                                                Save {row.receipt.name}
                                            </FileButton>
                                        ),
                                },`;

const SERVER_DATABASE = process.env.PLAYWRIGHT_DB_NAME || '';

const STATUS_FILTER = /\s*<Select\s+label="Status"[\s\S]*?\/>/;

const ITEM_SCHEMA = JSON.stringify({
    additionalProperties: false,
    properties: {item: {type: 'string'}},
    required: ['item'],
    type: 'object',
});

const CHECK_SCHEMA = JSON.stringify({
    additionalProperties: false,
    properties: {checked: {type: 'string'}},
    type: 'object',
});

const CHECK_REQUEST_WORKFLOW = {
    description: 'Checks the item of a request',
    label: 'checkRequest',
    tasks: [
        {
            name: 'workflow_1',
            parameters: {outputSchema: CHECK_SCHEMA, response: {checked: '${trigger_1.item}'}},
            type: 'workflow/v1/responseToWorkflowCall',
        },
    ],
    triggers: [{name: 'trigger_1', parameters: {inputSchema: ITEM_SCHEMA}, type: 'workflow/v1/newWorkflowCall'}],
};

interface PublishReviewI {
    apps: {name: string; state: string}[];
    publishArguments: {contentKeys: string[]; projectId: number; unreadKeys: string[]};
}

interface PublishResultI {
    development: string;
    nextStep: string;
    publishedVersion: number;
}

interface WorkflowDeploymentI {
    outcome: string;
    state: ByteChefAppBuilderStateI;
}

interface PreviewErrorsI {
    errors: {line: number | null; place: string; textFromApp: string}[];
    status: string;
}

interface AppChangeConsentI {
    appId: number;
    changeAllowed: boolean;
    name: string;
    nextStep: string;
}

interface BuiltAppI {
    appId: number;
    appName: string;
    projectId: number;
    sourceFileId: string;
    sourceSha256: string;
}

interface DataTableSummaryI {
    id: number;
    name: string;
}

interface PlanReviewI {
    changes: string[];
    fileColumnNames: Record<string, string[]>;
    problems: string[];
}

interface BuilderToolsI {
    adminApi: APIRequestContext;
    cleanUpAfterwards: (name: string, action: () => Promise<unknown>) => void;
    workspaceId: string;
}

const replaceOnce = (source: string, searched: RegExp | string, replacement: string) => {
    const replacedSource = source.replace(searched, replacement);

    expect(replacedSource, `the source holds ${searched}`).not.toBe(source);

    return replacedSource;
};

const readRequestsSource = () => {
    const source = readByteChefAppSource('equipmentRequests');

    const importedSource = replaceOnce(source, 'useTable}', 'useTable, useWorkflow}');

    const checkedSource = replaceOnce(
        importedSource,
        "    const requests = useTable('requests', {",
        "    const check = useWorkflow('checkrequest');\n\n    const requests = useTable('requests', {"
    );

    return replaceOnce(
        checkedSource,
        '            await requests.insert(',
        '            await check.run({item: item.trim()});\n\n            await requests.insert('
    );
};

const readRequestsSourceWithoutFilter = () => replaceOnce(readRequestsSource(), STATUS_FILTER, '');

const readPhotoRequestsSourceWithReceipt = () =>
    [
        ['FileInput, Form', 'FileButton, FileInput, Form'],
        ['    const [sending,', '    const [receipt, setReceipt] = useState<any>(null);\n    const [sending,'],
        ['photo});', 'photo, receipt});'],
        ['            setPhoto(null);\n', '            setPhoto(null);\n            setReceipt(null);\n'],
        [
            '\n                            {sendError && (',
            `${RECEIPT_FIELD}\n                            {sendError && (`,
        ],
        [
            "\n                                {key: 'createdat'",
            `${RECEIPT_COLUMN}\n                                {key: 'createdat'`,
        ],
    ].reduce(
        (source, [searched, replacement]) => replaceOnce(source, searched, replacement),
        readByteChefAppSource('photoRequests')
    );

const readPhotoRequestsCalls = (appName: string, tableName: string) => {
    const calls = JSON.parse(
        readFileSync(PHOTO_REQUESTS_CALLS, 'utf-8')
            .replaceAll('Photo Requests', appName)
            .replaceAll('photo_requests', tableName)
    ) as ScriptedToolCallI[][];

    return (toolName: string, values: Record<string, number | string> = {}): ScriptedToolCallI => {
        const [call] = calls.shift()!;

        expect(call.name, 'the next call of the assistant').toBe(toolName);

        return JSON.parse(JSON.stringify(call), (key, value) => {
            const currentValue = values[key] ?? value;

            return typeof value === 'number' ? Number(currentValue) : currentValue;
        }) as ScriptedToolCallI;
    };
};

const simpleSource = (title: string) =>
    `import {Page} from '@bytechef/app';\n\nexport default function App() {\n    return <Page title="${title}">Hello</Page>;\n}\n`;

async function skipUnlessApprovalRulesAreReachable(): Promise<void> {
    test.skip(
        !process.env.PLAYWRIGHT_DB_HOST || !process.env.PLAYWRIGHT_DB_PORT || !process.env.PLAYWRIGHT_DB_NAME,
        'this test changes rows in the database of the server: set PLAYWRIGHT_DB_HOST, PLAYWRIGHT_DB_PORT and ' +
            'PLAYWRIGHT_DB_NAME to it'
    );

    const tableName = await executeSql("SELECT to_regclass('ai_hub_tool_approval_rule')", SERVER_DATABASE).catch(
        () => ''
    );

    test.skip(
        !tableName,
        `psql finds no table ai_hub_tool_approval_rule in the database ${SERVER_DATABASE} at ${TEST_DATABASE.host}:` +
            `${TEST_DATABASE.port} (set PLAYWRIGHT_DB_HOST, PLAYWRIGHT_DB_PORT, PLAYWRIGHT_DB_USER, ` +
            'PLAYWRIGHT_DB_PASSWORD, PLAYWRIGHT_DB_NAME to the database of the server)'
    );
}

async function findSourceFileId(adminApi: APIRequestContext, workspaceId: string, appName: string): Promise<string> {
    const {assetFiles} = await graphql<{assetFiles: {id: string; name: string}[]}>(
        adminApi,
        'query assetFiles($workspaceId: ID!, $environment: Int) { assetFiles(workspaceId: $workspaceId, environment: $environment) { id name } }',
        {environment: ENVIRONMENT_IDS.DEVELOPMENT, workspaceId}
    );

    const sourceFiles = assetFiles.filter(({name}) => name === `${appName}.tsx`);

    expect(sourceFiles, `the files named after ${appName}`).toHaveLength(1);

    return sourceFiles[0].id;
}

async function buildFirstScreen(
    builderPage: ByteChefAppBuilderPage,
    {adminApi, cleanUpAfterwards, workspaceId}: BuilderToolsI,
    {appId, name}: ByteChefAppBuilderStateI,
    source: string
): Promise<{sourceFileId: string; sourceSha256: string}> {
    const {saved, sourceSha256} = await builderPage.buildScreen(`Write the page of app ${appId}`, appId, source, null);

    expect(saved).toBe(true);

    const sourceFileId = await findSourceFileId(adminApi, workspaceId, name);

    cleanUpAfterwards(`delete the source file of ${name}`, () => deleteAssetFile(adminApi, sourceFileId));

    return {sourceFileId, sourceSha256: sourceSha256!};
}

async function allowAppCreation(
    builderPage: ByteChefAppBuilderPage,
    {adminApi, cleanUpAfterwards, workspaceId}: BuilderToolsI,
    projectId?: number
): Promise<ByteChefAppBuilderStateI> {
    const state = await builderPage.allowAndRead<ByteChefAppBuilderStateI>('createByteChefApp');

    if (!projectId) {
        cleanUpAfterwards(`delete the project of ${state.name}`, () =>
            deleteAppProject(adminApi, workspaceId, state.projectId)
        );
    }

    return state;
}

async function buildSimpleApp(
    builderPage: ByteChefAppBuilderPage,
    tools: BuilderToolsI,
    title: string,
    existingProjectId?: number
): Promise<BuiltAppI> {
    const appName = `Notes ${getRandomString().slice(0, 8)}`;

    await builderPage.requestApproval(
        `Build the app ${appName}`,
        toolCall('createByteChefApp', {
            plan: {
                name: appName,
                projectId: existingProjectId,
                screens: ['One page with a greeting'],
                tables: [],
                workflows: [],
            },
        })
    );

    const state = await allowAppCreation(builderPage, tools, existingProjectId);

    const {appId, projectId} = state;

    const {sourceFileId, sourceSha256} = await buildFirstScreen(builderPage, tools, state, simpleSource(title));

    await builderPage.send(
        `Open the app ${appName}`,
        toolCall('openByteChefAppTab', {appId: String(appId), name: appName})
    );

    await expect(builderPage.app(appName).getByRole('heading', {name: title})).toBeVisible({timeout: 30000});

    return {appId, appName, projectId, sourceFileId, sourceSha256};
}

async function allowChangesInThisChat(builderPage: ByteChefAppBuilderPage, appId: number, request: string) {
    await builderPage.requestApproval(
        `I mean app ${appId}. ${request}`,
        toolCall('requestByteChefAppChange', {appId, request})
    );

    return builderPage.allowAndRead<AppChangeConsentI>('requestByteChefAppChange');
}

async function requestPublishing(
    builderPage: ByteChefAppBuilderPage,
    projectId: number,
    description = 'Published from the chat'
): Promise<PublishReviewI> {
    const publishReview = await builderPage.runTool<PublishReviewI>(
        `Is the project ready for "${description}"?`,
        toolCall('getProjectPublishReview', {projectId})
    );

    await builderPage.requestApproval(
        `Publish the project: ${description}`,
        toolCall('publishProjectWithApps', {...publishReview.publishArguments, description})
    );

    return publishReview;
}

async function submitRequest(page: Page, appFrame: ReturnType<ByteChefAppBuilderPage['app']>, item: string) {
    await appFrame.getByLabel('Item').fill(item);

    await appFrame.getByLabel('Reason').fill('For my desk');

    await clickWhenPointerArrives(appFrame.getByRole('button', {name: 'Submit request'}));

    await expect(appFrame.getByText('Your request was sent. It is now waiting for a decision.')).toBeVisible({
        timeout: 30000,
    });

    const requestRow = appFrame.getByRole('row').filter({has: page.locator('td', {hasText: item})});

    await expect(requestRow.getByRole('cell', {exact: true, name: 'Waiting'})).toBeVisible();
}

test.describe('Building an app run by ByteChef in an AI Hub chat with a scripted model', () => {
    test.describe.configure({timeout: 300000});

    let builderPage: ByteChefAppBuilderPage;
    let model: ScriptedHubModelI;

    test.beforeEach(async ({authenticatedPage, scriptedAssistant}) => {
        model = scriptedAssistant;

        builderPage = new ByteChefAppBuilderPage(authenticatedPage, model);

        await builderPage.goto();
    });

    test('goes from a sentence to a published app that a second person uses in Production', async ({
        adminApi,
        authenticatedPage: page,
        baseURL,
        browser,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        test.setTimeout(600000);

        const {chats} = trackCreatedAiHubChats(page);

        const suffix = getRandomString().slice(0, 8).toLowerCase();

        const appName = `Equipment ${suffix}`;
        const tableName = `equipment_requests_${suffix}`;

        const app = builderPage.app(appName);

        let appId = 0;
        let projectDeploymentId = 0;
        let projectId = 0;
        let sourceSha256 = '';
        let state: ByteChefAppBuilderStateI;

        const readPreviewErrors = (message: string) =>
            builderPage.runTool<PreviewErrorsI>(
                message,
                toolCall('getByteChefAppPreviewErrors', {appId, sourceSha256})
            );

        const plan = {
            description: 'My team requests equipment and sees the status',
            name: appName,
            screens: ['A form for a new request and the list of my requests'],
            tables: [
                {
                    key: 'requests',
                    newColumns: [
                        {name: 'item', type: 'STRING'},
                        {name: 'reason', type: 'STRING'},
                        {name: 'status', type: 'STRING'},
                        {name: 'createdat', type: 'DATE_TIME'},
                        {name: 'requester', type: 'STRING'},
                    ],
                    newTableName: tableName,
                    operations: ['READ', 'CREATE'],
                    ownerColumn: 'requester',
                    serverSetValues: {createdat: {type: 'NOW'}, status: {type: 'CONSTANT', value: 'Waiting'}},
                    writableColumns: ['item', 'reason'],
                },
            ],
            workflows: [{key: 'checkrequest', purpose: 'Checks the item of a request'}],
        };

        await test.step('the plan card shows the new project, table and workflow', async () => {
            const {problems} = await builderPage.runTool<{problems: string[]}>(
                'A page where my team requests equipment and sees the status.',
                toolCall('reviewByteChefAppPlan', {plan})
            );

            expect(problems).toEqual([]);

            await builderPage.requestApproval('Build it', toolCall('createByteChefApp', {plan}));

            const {approvalCard} = builderPage;

            await expect(approvalCard).toContainText('New project with the name of the app');

            const tableEntry = approvalCard.getByRole('listitem', {name: 'Data table requests'});

            await expect(tableEntry).toContainText(tableName);
            await expect(tableEntry.getByText('New', {exact: true})).toBeVisible();

            const workflowEntry = approvalCard.getByRole('listitem', {name: 'Workflow checkrequest'});

            await expect(workflowEntry).toContainText('Checks the item of a request');
            await expect(workflowEntry.getByText('New', {exact: true})).toBeVisible();

            cleanUpAfterwards(`drop the data tables ${tableName}`, () =>
                dropDataTables(adminApi, workspaceId, tableName)
            );

            state = await allowAppCreation(builderPage, {adminApi, cleanUpAfterwards, workspaceId});

            expect(state.pendingWorkflowKeys).toEqual(['checkrequest']);

            ({appId, projectId} = state);

            const chatArtifacts = await readChatArtifacts(page, chats[0]);

            expect(chatArtifacts.filter(({type}) => type === 'APP')).toEqual([
                {action: 'CREATED', artifactId: String(appId), type: 'APP'},
            ]);
        });

        await test.step('the workflow is built and deployed without another card', async () => {
            const answer = await builderPage.buildWorkflow(
                'Build a callable workflow that checks a request.',
                projectId,
                CHECK_REQUEST_WORKFLOW
            );

            expect(answer).toContain("The saved workflow passed the editor's validation.");

            const [{workflow_uuid: workflowUuid}] = await builderPage.runTool<{workflow_uuid: string}[]>(
                'Which workflows are there?',
                toolCall('listWorkflows', {projectId})
            );

            const {outcome, state: deployedState} = await builderPage.runTool<WorkflowDeploymentI>(
                'Deploy the workflow',
                toolCall('deployByteChefAppWorkflows', {appId, workflowUuids: {checkrequest: workflowUuid}})
            );

            expect(outcome).toBe('DEPLOYED');
            expect(deployedState.missingNeeds).toEqual([]);

            await expect(builderPage.allowButton).toHaveCount(0);

            const [projectDeployment] = await getProjectDeployments(adminApi, workspaceId, projectId, 'DEVELOPMENT');

            expect(projectDeployment).toMatchObject({enabled: true, projectVersion: 1});

            projectDeploymentId = projectDeployment.id;
        });

        await test.step('the screen is written, and a request in the preview is waiting', async () => {
            ({sourceSha256} = await buildFirstScreen(
                builderPage,
                {adminApi, cleanUpAfterwards, workspaceId},
                state,
                readRequestsSourceWithoutFilter()
            ));

            await builderPage.send(
                'Open the app',
                toolCall('openByteChefAppTab', {appId: String(appId), name: appName})
            );

            await expect(builderPage.aiHubPage.resourceTab(appName)).toBeVisible();
            await expect(app.getByRole('heading', {name: 'Equipment requests'})).toBeVisible({timeout: 30000});

            await submitRequest(page, app, `Admin monitor ${suffix}`);

            expect((await readPreviewErrors('Does the first page run?')).status).toBe('RUNNING');
        });

        await test.step('a broken source is reported with its line, and the next save clears it', async () => {
            const brokenSource = replaceOnce(readRequestsSourceWithoutFilter(), '</Page>', '</Pages>');

            const brokenBuild = await builderPage.buildScreen('Make it nicer', appId, brokenSource, sourceSha256);

            sourceSha256 = brokenBuild.sourceSha256!;

            const {errors, status} = await readPreviewErrors('Does the nicer page run?');

            expect(status).toBe('ERRORS');
            expect(errors[0].line).toBe(brokenSource.split('\n').findIndex((line) => line.includes('</Pages>')) + 1);

            const repairedBuild = await builderPage.buildScreen(
                'Repair it',
                appId,
                readRequestsSourceWithoutFilter(),
                sourceSha256
            );

            sourceSha256 = repairedBuild.sourceSha256!;

            expect(await readPreviewErrors('Does the repaired page run?')).toMatchObject({
                errors: [],
                status: 'RUNNING',
            });

            await expect(app.getByRole('heading', {name: 'Equipment requests'})).toBeVisible();
        });

        await test.step('a status filter appears, and Undo removes it', async () => {
            await expect(app.getByLabel('Status', {exact: true})).toHaveCount(0);

            const {saved} = await builderPage.buildScreen(
                'Add a status filter',
                appId,
                readRequestsSource(),
                sourceSha256
            );

            expect(saved).toBe(true);

            await expect(app.getByLabel('Status', {exact: true})).toBeVisible({timeout: 30000});

            await builderPage.undoButton.click();

            await expect(app.getByRole('heading', {name: 'Equipment requests'})).toBeVisible({timeout: 30000});
            await expect(app.getByLabel('Status', {exact: true})).toHaveCount(0);

            const {acceptedSourceSha256} = await builderPage.runTool<ByteChefAppBuilderStateI>(
                'What does the app hold now?',
                toolCall('getByteChefApp', {appId})
            );

            expect(acceptedSourceSha256).toBe(sourceSha256);
        });

        await test.step('publishProject is refused for a source nobody has read', async () => {
            await builderPage.requestApproval('Publish it', toolCall('publishProject', {projectId}));

            const message = await builderPage.allow('publishProject');

            expect(message).toContain('approved but the tool failed');
            expect(message).toContain('publishProjectWithApps');
        });

        await test.step('the card with the source appears, and allowing it publishes the app', async () => {
            const {apps} = await requestPublishing(builderPage, projectId);

            expect(apps).toMatchObject([{name: appName, state: 'SOURCE_UNREAD'}]);

            const {approvalCard} = builderPage;

            await expect(approvalCard).toContainText('The assistant wrote this source and nobody has read it yet.');
            await expect(approvalCard).toContainText('The app was never published, so all of it is new.');
            await expect(approvalCard.locator('.editor.modified .view-lines:not(.line-delete)')).toContainText(
                'useState',
                {
                    timeout: 30000,
                }
            );

            const diffEditorWidth = (await approvalCard.locator('.monaco-diff-editor').boundingBox())!.width;
            const sourceWidth = (await approvalCard.locator('.editor.modified .editor-scrollable').boundingBox())!
                .width;

            expect(sourceWidth / diffEditorWidth, 'share of the source in the width of the card').toBeGreaterThan(0.65);

            const result = await builderPage.allowAndRead<PublishResultI>('publishProjectWithApps');

            expect(result).toMatchObject({development: 'BEHIND', publishedVersion: 2});
            expect(result.nextStep).toContain('rollbackProjectDeployment');
        });

        await test.step('Development moves to the new version from the chat', async () => {
            await builderPage.requestApproval(
                'Move Development to the new version',
                toolCall('rollbackProjectDeployment', {
                    projectDeploymentId: String(projectDeploymentId),
                    projectVersion: 2,
                })
            );

            expect(await builderPage.allow('rollbackProjectDeployment')).toContain('approved and executed');

            const [projectDeployment] = await getProjectDeployments(adminApi, workspaceId, projectId, 'DEVELOPMENT');

            expect(projectDeployment).toMatchObject({enabled: true, id: projectDeploymentId, projectVersion: 2});

            expect(await getDeployedApps(adminApi, projectDeploymentId)).toMatchObject([
                {app: {name: appName}, inVersion: true},
            ]);
        });

        await test.step('a second person uses the app in Production and sees only their own row', async () => {
            const [dataTableId] = await findDataTableIds(adminApi, workspaceId, 'DEVELOPMENT', tableName);

            await promote(adminApi, 'DATA_TABLE', dataTableId, 'PRODUCTION');

            const {targetId} = await promote(adminApi, 'PROJECT_DEPLOYMENT', projectDeploymentId, 'PRODUCTION');

            const [productionInstance] = await getDeployedApps(adminApi, Number(targetId));

            const [productionTableId] = await findDataTableIds(adminApi, workspaceId, 'PRODUCTION', tableName);

            await confirmAppNeeds(adminApi, productionInstance.id, 2, {
                tables: [{id: productionTableId, key: 'requests'}],
            });

            await enableAppInstance(adminApi, productionInstance.id, true);
            await enableProjectDeployment(adminApi, Number(targetId));
            await activateApp(adminApi, String(appId));
            await showAppInPortal(adminApi, String(appId));

            const context = await browser.newContext({baseURL});

            try {
                await context.addInitScript(
                    ({environmentId, selectedWorkspaceId}) => {
                        window.localStorage.setItem(
                            'bytechef.workspace',
                            JSON.stringify({state: {currentWorkspaceId: selectedWorkspaceId}, version: 0})
                        );

                        window.localStorage.setItem(
                            'bytechef.environment',
                            JSON.stringify({state: {currentEnvironmentId: environmentId}, version: 0})
                        );
                    },
                    {environmentId: ENVIRONMENT_IDS.PRODUCTION, selectedWorkspaceId: Number(workspaceId)}
                );

                const adminViewerPage = await page.context().newPage();

                await adminViewerPage.goto(`/app-viewer.html?instance=${productionInstance.id}`);

                await submitRequest(
                    adminViewerPage,
                    adminViewerPage.frameLocator('iframe'),
                    `Production monitor ${suffix}`
                );

                await adminViewerPage.close();

                const secondUserPage = await context.newPage();

                await login(secondUserPage, SECOND_USER.email, SECOND_USER.password);

                const openButton = secondUserPage.getByRole('button', {name: `Open ${appName}`});

                await expect(async () => {
                    await secondUserPage.goto('/automation/portal');

                    await expect(openButton).toBeVisible({timeout: 5000});
                }).toPass({timeout: 30000});

                const viewerPagePromise = context.waitForEvent('page');

                await openButton.click();

                const viewerPage = await viewerPagePromise;

                const viewerApp = viewerPage.frameLocator('iframe');

                await submitRequest(viewerPage, viewerApp, `Laptop stand ${suffix}`);

                await expect(viewerApp.getByRole('cell', {exact: true, name: 'Waiting'})).toHaveCount(1);
                await expect(viewerApp.getByText(`Production monitor ${suffix}`)).toHaveCount(0);
            } finally {
                await context.close();
            }
        });
    });

    test('plans photos, then adds a file column to the table, and a person saves files with both versions', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const suffix = getRandomString().slice(0, 8).toLowerCase();

        const appName = `Photos ${suffix}`;
        const tableName = `photo_requests_${suffix}`;

        const app = builderPage.app(appName);
        const nextCall = readPhotoRequestsCalls(appName, tableName);
        const {approvalCard} = builderPage;

        const tableEntry = approvalCard.getByRole('listitem', {name: 'Data table requests'});

        const fileTexts = tableEntry.getByRole('list', {name: FILE_TEXTS_LABEL}).getByRole('listitem');

        const getPlanItem = (label: string, name: string) =>
            tableEntry
                .locator('dl > div')
                .filter({has: page.getByText(label, {exact: true})})
                .getByRole('listitem')
                .filter({hasText: name});

        const getRequestRow = (item: string) =>
            app.getByRole('row').filter({has: page.getByRole('cell', {exact: true, name: item})});

        let appId = 0;
        let dataTableId = '';
        let sourceSha256 = '';
        let state: ByteChefAppBuilderStateI;

        const expectRunningPreview = async (message: string) =>
            expect(
                await builderPage.runTool<PreviewErrorsI>(
                    message,
                    nextCall('getByteChefAppPreviewErrors', {appId, sourceSha256})
                )
            ).toMatchObject({errors: [], status: 'RUNNING'});

        const sendRequest = async (item: string, photo: TestFileI, receipt?: TestFileI) => {
            await app.getByLabel('Item').fill(item);

            await chooseThroughWindow(page, app, photo, () => clickWhenPointerArrives(getField(app).first()));

            await expect(app.getByText(`${photo.name}, `)).toBeVisible({timeout: 30000});

            if (receipt) {
                await chooseThroughWindow(page, app, receipt, () => clickWhenPointerArrives(getField(app).last()));

                await expect(app.getByText(`${receipt.name}, `)).toBeVisible({timeout: 30000});
            }

            await clickButton(app, 'Send request');

            await expect(app.getByText('Your request was sent.')).toBeVisible({timeout: 30000});

            const drawing = getRequestRow(item).locator('canvas');

            await drawing.scrollIntoViewIfNeeded({timeout: 30000});

            await expect(drawing).toHaveAccessibleName(`Photo of ${item}`);
        };

        const photo = await createPhoto(page);

        await test.step('the card of the first plan says who can open and add photos', async () => {
            const {fileColumnNames, problems} = await builderPage.runTool<PlanReviewI>(
                'A page where people request things with a photo.',
                nextCall('reviewByteChefAppPlan')
            );

            expect(problems).toEqual([]);
            expect(fileColumnNames).toEqual({requests: ['photo']});

            await builderPage.requestApproval('Build it', nextCall('createByteChefApp'));

            await expect(builderPage.allowButton).toBeEnabled({timeout: 30000});

            await expect(getPlanItem('New columns, all readable', 'photo')).toHaveText('photo (File)');
            await expect(getPlanItem('Writable columns', 'photo')).toHaveText('photo (File)');

            await expect(fileTexts).toHaveText([
                OPEN_FILES_SENTENCE,
                "People can add a file to 'photo'. Files are not checked for viruses.",
            ]);

            cleanUpAfterwards(`drop the data tables ${tableName}`, () =>
                dropDataTables(adminApi, workspaceId, tableName)
            );

            state = await allowAppCreation(builderPage, {adminApi, cleanUpAfterwards, workspaceId});

            ({appId} = state);
        });

        await test.step('a person saves a photo and sees it in the list', async () => {
            const {request} = nextCall('buildByteChefAppUi', {appId}).arguments;

            const {saved, sourceSha256: savedSha256} = await builderPage.buildScreen(
                String(request),
                appId,
                readByteChefAppSource('photoRequests'),
                null
            );

            expect(saved).toBe(true);

            sourceSha256 = savedSha256!;

            const sourceFileId = await findSourceFileId(adminApi, workspaceId, appName);

            cleanUpAfterwards(`delete the source file of ${appName}`, () => deleteAssetFile(adminApi, sourceFileId));

            await builderPage.send('Open the app', nextCall('openByteChefAppTab', {appId}));

            await expect(app.getByRole('heading', {name: 'Photo requests'})).toBeVisible({timeout: 30000});

            await sendRequest('Chair', photo);

            await expectRunningPreview('Does the page run?');
        });

        await test.step('the assistant adds a file column to the table that exists', async () => {
            const dataTables = await builderPage.runTool<DataTableSummaryI[]>(
                'Let people also attach a receipt.',
                nextCall('listDataTables')
            );

            dataTableId = String(dataTables.find(({name}) => name === tableName)!.id);

            expect(
                await builderPage.runTool('Add a column for the receipt', nextCall('addDataTableColumn', {dataTableId}))
            ).toEqual({added: true, columnName: 'receipt'});
        });

        await test.step('the card of the changed plan says what the new column opens up', async () => {
            const {plan, planSha256, projectId} = await builderPage.runTool<ByteChefAppBuilderStateI>(
                'Which plan does the app have?',
                nextCall('getByteChefApp', {appId})
            );

            expect(plan).toMatchObject({
                tables: [{columns: ['item', 'photo', 'createdat'], dataTableId: Number(dataTableId)}],
            });

            const values = {appId, dataTableId, expectedPlanSha256: planSha256, projectId};

            const {changes, fileColumnNames, problems} = await builderPage.runTool<PlanReviewI>(
                'Is the changed plan right?',
                nextCall('reviewByteChefAppPlan', values)
            );

            expect(problems).toEqual([]);
            expect(fileColumnNames).toEqual({requests: ['photo', 'receipt']});
            expect(changes).toHaveLength(2);

            await builderPage.requestApproval('Change the plan', nextCall('updateByteChefAppPlan', values));

            await expect(builderPage.allowButton).toBeEnabled({timeout: 30000});

            const changeItems = approvalCard
                .getByRole('list', {name: 'What this change opens up or takes away'})
                .getByRole('listitem');

            await expect(changeItems).toHaveText([
                /the app can now also open the files in 'receipt'/,
                /people can now also add files to 'receipt'/,
            ]);

            for (const label of ['Readable columns', 'Writable columns']) {
                await expect(getPlanItem(label, 'photo')).toHaveText('photo (File)');
                await expect(getPlanItem(label, 'receipt')).toHaveText('receipt (File)Added');
            }

            await expect(fileTexts).toHaveText([
                OPEN_FILES_SENTENCE,
                "People can add a file to 'photo'. Files are not checked for viruses.",
                "People can add a file to 'receipt'. Files are not checked for viruses.",
            ]);

            await builderPage.allowAndRead<ByteChefAppBuilderStateI>('updateByteChefAppPlan');
        });

        await test.step('a person saves a photo with a receipt and gets the receipt back', async () => {
            const {request} = nextCall('buildByteChefAppUi', {appId}).arguments;

            const {saved, sourceSha256: savedSha256} = await builderPage.buildScreen(
                String(request),
                appId,
                readPhotoRequestsSourceWithReceipt(),
                sourceSha256
            );

            expect(saved).toBe(true);

            sourceSha256 = savedSha256!;

            await expect(getField(app)).toHaveCount(2, {timeout: 30000});

            const receipt = {content: Buffer.from('%PDF-1.7\n%%EOF\n'), name: 'receipt.pdf'};

            await sendRequest('Desk', photo, receipt);

            await expectRunningPreview('Does the changed page run?');

            await expect(getRequestRow('Chair').getByRole('button')).toHaveCount(0);

            await clickWhenPointerArrives(getRequestRow('Desk').getByRole('button', {name: 'Save receipt.pdf'}));

            const saveButton = builderPage
                .previewFrame(appName)
                .contentFrame()
                .getByRole('button', {exact: true, name: 'Save receipt.pdf'});

            await expect(saveButton).toBeVisible({timeout: 30000});

            await page.waitForTimeout(AFTER_EARLY_TIME);

            const downloadPromise = page.waitForEvent('download');

            await clickWhenPointerArrives(saveButton);

            const download = await downloadPromise;

            expect(readFileSync(await download.path()).equals(receipt.content)).toBe(true);

            const rows = await getDataTableRows(adminApi, dataTableId);

            expect(rows.map(({values}) => values)).toEqual(
                expect.arrayContaining([
                    expect.objectContaining({item: 'Chair', receipt: null}),
                    expect.objectContaining({
                        item: 'Desk',
                        photo: expect.objectContaining({isPicture: true, name: photo.name, type: 'image/jpeg'}),
                        receipt: expect.objectContaining({name: 'receipt.pdf', type: 'application/pdf'}),
                    }),
                ])
            );
        });
    });

    test('the publish card appears in spite of a rule that exempts it', async ({
        adminApi,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        await skipUnlessApprovalRulesAreReachable();

        const {appName, projectId} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        const ruleCondition = `workspace_id = ${Number(workspaceId)} AND tool_name = 'publishProjectWithApps'`;

        try {
            await executeSql(
                `INSERT INTO ai_hub_tool_approval_rule (workspace_id, tool_name, mode, created_by, created_date, version)
                 VALUES (${Number(workspaceId)}, 'publishProjectWithApps', ${EXEMPT_MODE}, 'e2e', now(), 0)`,
                SERVER_DATABASE
            );

            const {apps} = await requestPublishing(builderPage, projectId);

            expect(apps).toMatchObject([{name: appName, state: 'SOURCE_UNREAD'}]);

            await expect(builderPage.approvalCard).toContainText(
                'The assistant wrote this source and nobody has read it yet.'
            );

            const {publishedVersion} = await builderPage.allowAndRead<PublishResultI>('publishProjectWithApps');

            expect(publishedVersion).toBe(1);
        } finally {
            await executeSql(`DELETE FROM ai_hub_tool_approval_rule WHERE ${ruleCondition}`, SERVER_DATABASE);
        }
    });

    test('an edit of the draft in Files stops the assistant until a person accepts it', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const {appId, appName, sourceFileId, sourceSha256} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        await graphql(
            adminApi,
            'mutation updateAssetFileTextContent($id: ID!, $content: String!) { updateAssetFileTextContent(id: $id, content: $content) { id } }',
            {content: simpleSource('Edited in Files'), id: sourceFileId}
        );

        await builderPage.send(
            'Change the greeting',
            toolCall('buildByteChefAppUi', {appId, request: 'Change the greeting'})
        );

        expect(model.lastMessage()).toMatch(/review/i);
        expect(model.lastMessage()).not.toContain('"saved":true');

        const acceptButton = page.getByRole('button', {exact: true, name: 'Accept'});

        await expect(page.getByText(/^Not accepted\. Review the/)).toBeVisible({timeout: 30000});
        await expect(builderPage.previewFrame(appName)).toHaveCount(0);

        await acceptButton.click({timeout: 30000});

        await expect(builderPage.app(appName).getByRole('heading', {name: 'Edited in Files'})).toBeVisible({
            timeout: 30000,
        });

        const {acceptedSourceSha256} = await builderPage.runTool<ByteChefAppBuilderStateI>(
            'What does the app hold now?',
            toolCall('getByteChefApp', {appId})
        );

        expect(acceptedSourceSha256).not.toBe(sourceSha256);

        const {saved} = await builderPage.buildScreen(
            'Now change the greeting',
            appId,
            simpleSource('Second greeting'),
            acceptedSourceSha256
        );

        expect(saved).toBe(true);

        await expect(builderPage.app(appName).getByRole('heading', {name: 'Second greeting'})).toBeVisible({
            timeout: 30000,
        });
    });

    test('a rebuild behind another app tab answers whether the new source runs', async ({
        adminApi,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const tools = {adminApi, cleanUpAfterwards, workspaceId};

        const {appId, appName, sourceSha256} = await buildSimpleApp(builderPage, tools, 'First greeting');

        await buildSimpleApp(builderPage, tools, 'Other greeting');

        await expect(builderPage.previewFrame(appName)).toBeHidden();

        const hiddenBuild = await builderPage.buildScreen(
            'Change the app behind this one',
            appId,
            simpleSource('Second greeting'),
            sourceSha256
        );

        expect(
            await builderPage.runTool<PreviewErrorsI>(
                'Does the changed app run?',
                toolCall('getByteChefAppPreviewErrors', {appId, sourceSha256: hiddenBuild.sourceSha256})
            )
        ).toMatchObject({errors: [], status: 'RUNNING'});

        const brokenBuild = await builderPage.buildScreen(
            'Change it once more',
            appId,
            replaceOnce(simpleSource('Third greeting'), '</Page>', '</Pages>'),
            hiddenBuild.sourceSha256
        );

        const {errors, status} = await builderPage.runTool<PreviewErrorsI>(
            'Does it still run?',
            toolCall('getByteChefAppPreviewErrors', {appId, sourceSha256: brokenBuild.sourceSha256})
        );

        expect(status).toBe('ERRORS');
        expect(errors[0].line).toBe(4);

        await expect(builderPage.previewFrame(appName)).toBeHidden();
    });

    test('Undo waits for a running build, also after a reload, and then takes back the last version', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const {appId, appName, sourceSha256} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        await expect(builderPage.undoButton).toBeDisabled();

        await builderPage.buildScreen('Change the greeting', appId, simpleSource('Second greeting'), sourceSha256);

        await expect(builderPage.undoButton).toBeEnabled({timeout: 30000});

        const releaseAnswer = model.holdAnswer('Slow greeting');

        try {
            model.callTools(
                toolCall('buildByteChefAppUi', {appId, request: 'Slow greeting'}),
                toolCall('getAppContext', {})
            );

            await builderPage.aiHubPage.send('Take your time');

            await expect(builderPage.undoButton).toBeDisabled({timeout: 30000});

            await page.reload();

            await expect(builderPage.app(appName).getByRole('heading', {name: 'Second greeting'})).toBeVisible({
                timeout: 30000,
            });

            await expect(builderPage.undoButton).toBeDisabled();
        } finally {
            releaseAnswer();
        }

        await expect(builderPage.undoButton).toBeEnabled({timeout: 60000});

        await builderPage.undoButton.click();

        await expect(builderPage.app(appName).getByRole('heading', {name: 'First greeting'})).toBeVisible({
            timeout: 30000,
        });

        await expect(builderPage.undoButton).toBeDisabled();
    });

    test('a pending publish card is still there after a reload and publishes the project', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const {appName, projectId} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        await requestPublishing(builderPage, projectId);

        await page.reload();

        await expect(builderPage.approvalCard).toContainText(appName, {timeout: 30000});
        await expect(builderPage.app(appName).getByRole('heading', {name: 'First greeting'})).toBeVisible({
            timeout: 30000,
        });

        const {publishedVersion} = await builderPage.allowAndRead<PublishResultI>('publishProjectWithApps');

        expect(publishedVersion).toBe(1);

        await page.reload();

        await expect(page.getByText('Published from the chat').first()).toBeVisible({timeout: 30000});
        await expect(builderPage.allowButton).toHaveCount(0);
    });

    test('a publish card for two apps with lists sent as text is allowed once both sources were opened', async ({
        adminApi,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const tools = {adminApi, cleanUpAfterwards, workspaceId};

        const {appName, projectId} = await buildSimpleApp(builderPage, tools, 'First greeting');

        const {appName: otherAppName} = await buildSimpleApp(builderPage, tools, 'Other greeting', projectId);

        const {publishArguments} = await builderPage.runTool<PublishReviewI>(
            'Are both apps ready?',
            toolCall('getProjectPublishReview', {projectId})
        );

        await builderPage.requestApproval(
            'Publish both apps',
            toolCall('publishProjectWithApps', {
                contentKeys: '[]',
                projectId: String(projectId),
                unreadKeys: JSON.stringify(publishArguments.unreadKeys),
            })
        );

        await expect(builderPage.approvalCard).toContainText(/Still to be opened: Notes /, {timeout: 30000});
        await expect(builderPage.approvalCard).toContainText(appName);
        await expect(builderPage.approvalCard).toContainText(otherAppName);
        await expect(builderPage.allowButton).toBeDisabled();

        await builderPage.openUnreadSources();

        const {publishedVersion} = await builderPage.allowAndRead<PublishResultI>('publishProjectWithApps');

        expect(publishedVersion).toBe(1);
    });

    test('a save while the publish card is open turns Allow off', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const {appId, projectId, sourceSha256} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        await requestPublishing(builderPage, projectId);

        await expect(builderPage.allowButton).toBeEnabled({timeout: 30000});

        const saveInAnotherChat = async (title: string, currentSha256: string) => {
            const otherPage = await page.context().newPage();

            const {chats} = trackCreatedAiHubChats(otherPage);

            await prepareAiHub(otherPage, {
                defaultModel: SCRIPTED_MODEL_SELECTION,
                providerCatalog: SCRIPTED_PROVIDER_CATALOG,
            });

            const otherBuilderPage = new ByteChefAppBuilderPage(otherPage, model);

            await otherBuilderPage.goto();

            await allowChangesInThisChat(otherBuilderPage, appId, `Replace the title with ${title}`);

            const {saved, sourceSha256: savedSha256} = await otherBuilderPage.buildScreen(
                'Change the greeting',
                appId,
                simpleSource(title),
                currentSha256
            );

            expect(saved).toBe(true);

            for (const chat of chats) {
                await deleteAiHubChatThroughApi(otherPage, chat);
            }

            await otherPage.close();

            return savedSha256!;
        };

        const secondSha256 = await saveInAnotherChat('Second greeting', sourceSha256);

        await test.step('the card is blocked when the person comes back to it', async () => {
            await page.evaluate(() => document.dispatchEvent(new Event('visibilitychange', {bubbles: true})));

            await expect(builderPage.allowButton).toBeDisabled({timeout: 30000});
            await expect(builderPage.approvalCard).toContainText(
                'The project changed after this card was made. Ask the assistant to publish again.'
            );

            await builderPage.denyButton.click();

            expect(await builderPage.waitForDecision('publishProjectWithApps')).toContain('rejected');
        });

        await test.step('Allow on a card that does not know the change yet publishes nothing', async () => {
            await requestPublishing(builderPage, projectId, 'Published after the change');

            await expect(builderPage.allowButton).toBeEnabled({timeout: 30000});

            await saveInAnotherChat('Third greeting', secondSha256);

            const message = await builderPage.allow('publishProjectWithApps');

            expect(message).toContain('approved but the tool failed');

            const {lastProjectVersion} = await internalApi<{lastProjectVersion: number}>(
                adminApi,
                'GET',
                `/projects/${projectId}`
            );

            expect(lastProjectVersion, 'the draft is still the first version').toBe(1);
        });
    });

    test('a chat that has not worked on an app asks once before it changes the app', async ({
        adminApi,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const {appId, appName, projectId, sourceFileId, sourceSha256} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        await builderPage.goto();

        await builderPage.send(
            `Open the app ${appName}`,
            toolCall('openByteChefAppTab', {appId: String(appId), name: appName})
        );

        await expect(builderPage.app(appName).getByRole('heading', {name: 'First greeting'})).toBeVisible({
            timeout: 30000,
        });

        const buildRequest = 'Change the greeting';

        await test.step('building on the open app is refused', async () => {
            await builderPage.send(buildRequest, toolCall('buildByteChefAppUi', {appId, request: buildRequest}));

            expect(builderPage.model.lastMessage()).toContain(`This chat has not worked on app ${appId} yet.`);
        });

        await test.step('Deny leaves it refused', async () => {
            await builderPage.requestApproval(
                'Ask me first',
                toolCall('requestByteChefAppChange', {appId, request: buildRequest})
            );

            await builderPage.denyButton.click();

            expect(await builderPage.waitForDecision('requestByteChefAppChange')).toContain('rejected');

            await builderPage.send(
                'Do it without asking',
                toolCall('buildByteChefAppUi', {appId, request: buildRequest})
            );

            expect(builderPage.model.lastMessage()).toContain(`This chat has not worked on app ${appId} yet.`);
        });

        await test.step('the card names the app and its project, and Allow allows the change', async () => {
            await builderPage.requestApproval(
                'I do mean this app',
                toolCall('requestByteChefAppChange', {appId, request: buildRequest})
            );

            await expect(builderPage.allowButton).toBeEnabled({timeout: 30000});
            await expect(builderPage.approvalCard).toContainText(`${appName} (app ${appId})`);
            await expect(builderPage.approvalCard).toContainText(`(project ${projectId})`);
            await expect(builderPage.approvalCard).toContainText(buildRequest);

            const consent = await builderPage.allowAndRead<AppChangeConsentI>('requestByteChefAppChange');

            expect(consent).toEqual({
                appId,
                changeAllowed: true,
                name: appName,
                nextStep: 'Continue with this app. If a tool refused it, call that tool again',
            });
        });

        await test.step('writing the source file directly stays refused in spite of the consent', async () => {
            await builderPage.send(
                'Write the file yourself',
                toolCall('updateAssetFileContent', {
                    assetFileId: Number(sourceFileId),
                    content: simpleSource('Written around the builder'),
                })
            );

            expect(builderPage.model.lastMessage()).toContain(`saveAppSource over MCP, with appId ${appId} instead.`);
        });

        await test.step('two changes in a row need no other card', async () => {
            const secondBuild = await builderPage.buildScreen(
                'Go on with it now',
                appId,
                simpleSource('Second greeting'),
                sourceSha256
            );

            expect(secondBuild.saved).toBe(true);

            const thirdBuild = await builderPage.buildScreen(
                'Change it once more',
                appId,
                simpleSource('Third greeting'),
                secondBuild.sourceSha256
            );

            expect(thirdBuild.saved).toBe(true);

            await expect(builderPage.allowButton).toHaveCount(0);
            await expect(builderPage.app(appName).getByRole('heading', {name: 'Third greeting'})).toBeVisible({
                timeout: 30000,
            });
        });
    });

    test('the builder gets the part selected in the panel or in the tab of the preview', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const {appId, appName, sourceSha256} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        const selectHeading = async (viewer: FrameLocator | Page) => {
            const heading = viewer.locator('iframe').contentFrame().getByRole('heading', {name: 'First greeting'});
            const layer = viewer.getByRole('application', {name: 'Select a part of the app'});

            await expect(heading).toBeVisible({timeout: 30000});

            const headingBox = (await heading.boundingBox())!;

            return {
                click: async () => {
                    await expect(layer).toBeVisible();

                    const layerBox = (await layer.boundingBox())!;

                    await layer.click({
                        position: {x: headingBox.x - layerBox.x + 10, y: headingBox.y - layerBox.y + 10},
                    });
                },
                layer,
            };
        };

        const getSelectedPart = (request: string) => {
            const buildRequest = builderPage.model
                .agentRequests()
                .find((agentRequest) => agentRequest.includes(request) && agentRequest.includes('"sourceLines"'));

            return buildRequest?.slice(buildRequest.indexOf('{"', buildRequest.indexOf(request)));
        };

        const selectButton = page.getByRole('button', {exact: true, name: 'Select'});
        const selectionChip = page.getByRole('button', {name: 'Remove the selected part'});
        const viewer = builderPage.previewFrame(appName).contentFrame();

        await test.step('the buttons are beside Undo and the viewer shows no bar', async () => {
            await expect(page.getByRole('button', {exact: true, name: 'Stop'})).toBeVisible();
            await expect(selectButton).toBeVisible();
            await expect(viewer.getByRole('banner')).toHaveCount(0);
        });

        await test.step('Escape in the preview gives the focus back to Select', async () => {
            const {layer} = await selectHeading(viewer);

            await selectButton.focus();
            await page.keyboard.press('Enter');

            await expect(layer).toBeFocused();
            await expect(selectButton).toHaveAttribute('aria-pressed', 'true');

            await page.keyboard.press('Escape');

            await expect(layer).toBeHidden();
            await expect(selectButton).toBeFocused();
        });

        await test.step('a part selected in the panel reaches the builder', async () => {
            const {click} = await selectHeading(viewer);

            await selectButton.click();
            await click();

            await expect(selectionChip).toBeVisible();

            await builderPage.buildScreen(
                'Keep this in the panel',
                appId,
                simpleSource('First greeting'),
                sourceSha256
            );

            expect(getSelectedPart('Keep this in the panel')).toContain('"line":4');

            await expect(selectionChip).toBeHidden();
        });

        await test.step('a part selected in the tab of the preview reaches the builder', async () => {
            const previewAddress = await builderPage.previewFrame(appName).getAttribute('src');

            const previewPage = await page.context().newPage();

            await previewPage.goto(previewAddress!);

            const {click} = await selectHeading(previewPage);

            await previewPage.getByRole('button', {name: 'Select'}).click();
            await click();

            await expect(previewPage.getByText('Now say in the AI Hub what should change.')).toBeVisible();

            await previewPage.close();

            await builderPage.buildScreen('Keep this in the tab', appId, simpleSource('First greeting'), sourceSha256);

            expect(getSelectedPart('Keep this in the tab')).toContain('"line":4');
        });
    });

    test('the publish dialog of Studio shows the unread source and publishes once it is confirmed', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        const {appName, projectId} = await buildSimpleApp(
            builderPage,
            {adminApi, cleanUpAfterwards, workspaceId},
            'First greeting'
        );

        const projectRow = await openProjectTab(page, projectId, 'Apps');

        const dialog = await openPublishDialog(page, projectRow);

        const publishButton = dialog.getByRole('button', {exact: true, name: 'Publish'});

        await expect(dialog).toContainText(appName);
        await expect(dialog).toContainText('The assistant wrote this source and nobody has read it yet.');
        await expect(dialog.getByText('First greeting').first()).toBeVisible({timeout: 30000});
        await expect(publishButton).toBeDisabled();

        await dialog.getByRole('checkbox', {name: 'I have read this source'}).check();

        await publishButton.click();

        await expect(dialog).toBeHidden();
        await expect(projectRow).toContainText(/V1\s*Published/i);
    });
});
