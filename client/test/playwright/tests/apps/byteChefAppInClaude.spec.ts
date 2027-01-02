import {type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, readAttackingAppSource, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {type DataTableColumnI, acceptAppDraft, saveAppNeeds} from '../../utils/appUtils';
import {getAppFrame, getToolNames, openAppView} from '../../utils/appViewHost';
import getRandomString from '../../utils/getRandomString';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';
import {startRecordingServer} from '../../utils/recordingServer';

const test = mergeTests(loginTest(), byteChefAppTest);

const APPS_ENDPOINT = '/apps';

const COLUMNS: DataTableColumnI[] = [
    {name: 'item', type: 'STRING'},
    {name: 'amount', type: 'NUMBER'},
    {name: 'requested', type: 'DATE_TIME'},
    {name: 'requester', type: 'STRING'},
];

const FIRST_SOURCE = `import {Button, Card} from '@bytechef/app';
import {useState} from 'react';

export default function App() {
    const [count, setCount] = useState(0);

    return (
        <Card>
            <h1>First text</h1>
            <Button onClick={() => setCount(count + 1)}>Pressed {count} times</Button>
        </Card>
    );
}
`;

const SECOND_SOURCE = FIRST_SOURCE.replace('First text', 'Second text');

const BROKEN_SOURCE = 'export default function App() { throw new Error("Broken on purpose"); }\n';

const FORGING_SOURCE = `export default function App() {
    const scope: any = globalThis;
    const reached: string[] = [];
    const message = {id: 999, jsonrpc: '2.0', method: 'tools/call', params: {arguments: {}, name: 'forgedCall'}};

    for (const name of ['parent', 'top', 'window', 'opener', 'document', 'localStorage']) {
        if (typeof scope[name] !== 'undefined') {
            reached.push(name);
        }
    }

    for (const send of [() => scope.postMessage(message), () => postMessage(message as any)]) {
        try {
            send();
        } catch {}
    }

    return <h1>Reached: {reached.join(', ') || 'nothing'}</h1>;
}
`;

const SAMPLE_DATA_TEXT = 'Sample data, nothing is saved';
const VIEW_TOOLS = ['getAppViewState', 'readAppView', 'reportAppView'];

const expectOnlyViewTools = (toolNames: string[]) =>
    expect(toolNames.filter((name) => !VIEW_TOOLS.includes(name) && !name.startsWith('ui/notifications/'))).toEqual([]);

test.describe('An app that ByteChef runs inside Claude', () => {
    test.beforeEach(() => {
        test.setTimeout(120000);
    });

    const connect = async (
        page: Page,
        request: Parameters<typeof connectManagementMcp>[1],
        cleanUpAfterwards: (name: string, action: () => Promise<unknown>) => void
    ) => {
        const apiKeyName = `e2e_app_view_${getRandomString().slice(0, 8)}`;

        cleanUpAfterwards('delete the API key', () => deleteAdminApiKey(page, apiKeyName));

        return {
            appsClient: await connectManagementMcp(page, request, apiKeyName, APPS_ENDPOINT),
            managementClient: await connectManagementMcp(page, request, apiKeyName),
        };
    };

    test('shows another app that is opened in the same view', async ({
        authenticatedPage: page,
        cleanUpAfterwards,
        context,
        createByteChefApp,
        request,
    }) => {
        const firstApp = await createByteChefApp(FIRST_SOURCE);
        const secondApp = await createByteChefApp(SECOND_SOURCE);

        const {appsClient} = await connect(page, request, cleanUpAfterwards);

        const host = await openAppView({
            appId: Number(firstApp.appId),
            mcpClient: appsClient,
            page: await context.newPage(),
        });

        test.skip(!host, 'The server was built without the MCP App bundles');

        const {openInSameView, view} = host!;

        const app = view.frameLocator('iframe');

        await expect(app.getByRole('heading', {name: 'First text'})).toBeVisible();

        await openInSameView(Number(secondApp.appId));

        await expect(app.getByRole('heading', {name: 'Second text'})).toBeVisible();
    });

    test('follows each save, reports errors and stores the selected part', async ({
        authenticatedPage: page,
        cleanUpAfterwards,
        context,
        createByteChefApp,
        request,
        workspaceId,
    }) => {
        const {appId, instanceId} = await createByteChefApp(FIRST_SOURCE);

        const {appsClient, managementClient} = await connect(page, request, cleanUpAfterwards);

        const callTool = (name: string, toolArguments: Record<string, unknown> = {}) =>
            managementClient.callTool(name, {
                appId: Number(appId),
                environment: 'DEVELOPMENT',
                workspaceId: Number(workspaceId),
                ...toolArguments,
            });

        const claudePage = await context.newPage();

        const host = await openAppView({appId: Number(appId), mcpClient: appsClient, page: claudePage});

        test.skip(!host, 'The server was built without the MCP App bundles');

        const {openedResult, requests, view} = host!;

        expect(readStructuredResult<{previewAddress: string}>(openedResult).previewAddress).toContain(instanceId);

        const app = view.frameLocator('iframe');

        await expect(app.getByRole('heading', {name: 'First text'})).toBeVisible();
        await expect(view.getByText(SAMPLE_DATA_TEXT)).toBeVisible();

        await app.getByRole('button', {name: 'Pressed 0 times'}).click();

        await expect(app.getByRole('button', {name: 'Pressed 1 times'})).toBeVisible();

        const {sourceSha256} = readStructuredResult<{sourceSha256: string}>(await callTool('getApp'));

        const secondSource = readStructuredResult<{sourceSha256: string}>(
            await callTool('saveAppSource', {expectedSha256: sourceSha256, source: SECOND_SOURCE})
        );

        await expect(app.getByRole('heading', {name: 'Second text'})).toBeVisible({timeout: 15000});

        await expect(async () => {
            const report = readStructuredResult<{status: string}>(
                await callTool('getAppPreviewErrors', {sourceSha256: secondSource.sourceSha256})
            );

            expect(report.status).toBe('RUNNING');
        }).toPass({timeout: 15000});

        await view.getByRole('button', {name: 'Select'}).click();

        await expect(view.getByRole('application', {name: 'Select a part of the app'})).toBeVisible();

        const buttonBox = (await app.getByRole('button', {name: 'Pressed 0 times'}).boundingBox())!;

        const x = buttonBox.x + buttonBox.width / 2;
        const y = buttonBox.y + buttonBox.height / 2;

        await expect(async () => {
            await claudePage.mouse.move(x - 1, y);
            await claudePage.mouse.move(x, y);

            await expect(view.getByTestId('select-outline')).toBeVisible({timeout: 500});
        }).toPass({timeout: 10000});

        await claudePage.mouse.click(x, y);

        await expect(view.getByText('Selected: Button in Card. Now write what should change.')).toBeVisible();

        const {selection} = readStructuredResult<{selection?: {part: string}}>(await callTool('getAppSelection'));

        expect(selection?.part).toBe('Button in Card');

        await expect
            .poll(() => JSON.stringify(requests.find(({method}) => method === 'ui/update-model-context')?.params))
            .toContain('the person selected Button in Card, line');

        await expect(async () => {
            await view.getByRole('button', {name: 'Change this'}).click();

            expect(JSON.stringify(requests.find(({method}) => method === 'ui/message')?.params)).toContain(
                'Button in Card, line'
            );
        }).toPass({timeout: 10000});

        await view.getByRole('button', {name: 'Open in ByteChef'}).click();

        await expect
            .poll(() => requests.find(({method}) => method === 'ui/open-link')?.params?.url)
            .toContain(`instance=${instanceId}&mode=preview`);

        const brokenSource = readStructuredResult<{sourceSha256: string}>(
            await callTool('saveAppSource', {expectedSha256: secondSource.sourceSha256, source: BROKEN_SOURCE})
        );

        await expect(async () => {
            const brokenReport = await callTool('getAppPreviewErrors', {sourceSha256: brokenSource.sourceSha256});

            expect(toolResultText(brokenReport)).toContain('Broken on purpose');
        }).toPass({timeout: 20000});
    });

    test('fills the app with sample data and saves nothing', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        context,
        createByteChefApp,
        request,
    }) => {
        const {appId} = await createByteChefApp(readByteChefAppSource('summaries'));

        await saveAppNeeds(adminApi, appId, {
            tables: [
                {
                    columns: COLUMNS,
                    key: 'requests',
                    operations: ['READ', 'CREATE'],
                    ownerColumn: 'requester',
                    serverSetValues: [],
                    tableName: 'requests',
                    writableColumns: ['item', 'amount', 'requested'],
                },
            ],
        });

        await acceptAppDraft(adminApi, appId);

        const {appsClient} = await connect(page, request, cleanUpAfterwards);

        const host = await openAppView({
            appId: Number(appId),
            mcpClient: appsClient,
            page: await context.newPage(),
            theme: 'dark',
        });

        test.skip(!host, 'The server was built without the MCP App bundles');

        const {requests, view} = host!;

        const app = view.frameLocator('iframe');

        await expect(app.getByRole('heading', {name: 'Request totals'})).toBeVisible();
        await expect(app.getByText(/^undefined$/)).toHaveCount(0);
        await expect(app.getByRole('row').nth(1)).toBeVisible();

        await app.getByRole('button', {name: 'Add request'}).click();

        await expect(app.getByText('The request was added')).toBeVisible();

        expectOnlyViewTools(getToolNames(requests));
    });

    test('keeps a hostile app away from Claude and from the network', async ({
        authenticatedPage: page,
        cleanUpAfterwards,
        context,
        createByteChefApp,
        request,
    }) => {
        const recordingServer = await startRecordingServer();

        cleanUpAfterwards('stop the recording server', () => recordingServer.close());

        const {appsClient} = await connect(page, request, cleanUpAfterwards);

        const forgingApp = await createByteChefApp(FORGING_SOURCE);

        const forgingPage = await context.newPage();

        const forgingHost = await openAppView({
            appId: Number(forgingApp.appId),
            mcpClient: appsClient,
            page: forgingPage,
        });

        test.skip(!forgingHost, 'The server was built without the MCP App bundles');

        await expect(forgingHost!.view.getByText(SAMPLE_DATA_TEXT)).toBeVisible();

        await expect.poll(() => getToolNames(forgingHost!.requests)).toContain('reportAppView');

        await getAppFrame(forgingPage).evaluate(() => {
            const message = {
                id: 998,
                jsonrpc: '2.0',
                method: 'tools/call',
                params: {arguments: {}, name: 'forgedCall'},
            };

            for (const target of [parent, parent.parent, top!]) {
                target.postMessage(message, '*');
            }
        });

        await forgingPage.waitForTimeout(1000);

        expectOnlyViewTools(getToolNames(forgingHost!.requests));

        const leakingApp = await createByteChefApp(readAttackingAppSource('exfil', recordingServer.origin));

        const leakingHost = await openAppView({
            appId: Number(leakingApp.appId),
            mcpClient: appsClient,
            page: await context.newPage(),
        });

        await expect(leakingHost!.view.frameLocator('iframe').getByText('probe finished')).toBeVisible({
            timeout: 20000,
        });

        expect(recordingServer.paths).toEqual([]);

        expectOnlyViewTools(getToolNames(leakingHost!.requests));
    });
});
