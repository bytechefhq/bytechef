import {expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest} from '../../fixtures/byteChefApp';
import getRandomString from '../../utils/getRandomString';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';

const test = mergeTests(loginTest(), byteChefAppTest);

const FIRST_SOURCE = 'export default function App() { return <h1>First text</h1>; }\n';
const SECOND_SOURCE = 'export default function App() { return <h1>Second text</h1>; }\n';
const BROKEN_SOURCE = 'export default function App() { throw new Error("Broken on purpose"); }\n';

interface AppI {
    preview: {address: string};
    sourceSha256: string;
}

interface PreviewErrorsI {
    status: string;
}

interface SavedSourceI {
    sourceSha256: string;
}

test.describe('Change an app that ByteChef runs over MCP', () => {
    test('starts every saved source in the open preview and reports its errors', async ({
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        request,
        workspaceId,
    }) => {
        test.setTimeout(120000);

        const {appId, instanceId} = await createByteChefApp(FIRST_SOURCE);

        const apiKeyName = `e2e_app_mcp_${getRandomString().slice(0, 8)}`;

        cleanUpAfterwards('delete the API key', () => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const callTool = (name: string, toolArguments: Record<string, unknown> = {}) =>
            mcpClient.callTool(name, {
                appId: Number(appId),
                environment: 'DEVELOPMENT',
                workspaceId: Number(workspaceId),
                ...toolArguments,
            });

        const {preview, sourceSha256} = readStructuredResult<AppI>(await callTool('getApp'));

        expect(preview.address).toContain(`/app-viewer.html?instance=${instanceId}&mode=preview`);

        await page.goto(preview.address.slice(preview.address.indexOf('/app-viewer.html')));

        const app = page.frameLocator('iframe');

        await expect(app.getByRole('heading', {name: 'First text'})).toBeVisible();

        const secondSource = readStructuredResult<SavedSourceI>(
            await callTool('saveAppSource', {expectedSha256: sourceSha256, source: SECOND_SOURCE})
        );

        await expect(app.getByRole('heading', {name: 'Second text'})).toBeVisible({timeout: 15000});

        const secondReport = readStructuredResult<PreviewErrorsI>(
            await callTool('getAppPreviewErrors', {sourceSha256: secondSource.sourceSha256})
        );

        expect(secondReport.status).toBe('RUNNING');

        const staleSave = await callTool('saveAppSource', {expectedSha256: sourceSha256, source: BROKEN_SOURCE});

        expect(toolResultText(staleSave)).toContain('Read it again with getAppSource.');

        const brokenSource = readStructuredResult<SavedSourceI>(
            await callTool('saveAppSource', {expectedSha256: secondSource.sourceSha256, source: BROKEN_SOURCE})
        );

        const brokenReport = await callTool('getAppPreviewErrors', {sourceSha256: brokenSource.sourceSha256});

        expect(readStructuredResult<PreviewErrorsI>(brokenReport).status).toBe('ERRORS');
        expect(toolResultText(brokenReport)).toContain('Broken on purpose');

        await callTool('undoAppSource', {expectedSha256: brokenSource.sourceSha256});

        await expect(app.getByRole('heading', {name: 'Second text'})).toBeVisible({timeout: 15000});
    });

    test('leaves an app alone that the person stopped', async ({
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        request,
        workspaceId,
    }) => {
        const {appId, instanceId} = await createByteChefApp(FIRST_SOURCE);

        const apiKeyName = `e2e_app_mcp_${getRandomString().slice(0, 8)}`;

        cleanUpAfterwards('delete the API key', () => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const toolArguments = {appId: Number(appId), environment: 'DEVELOPMENT', workspaceId: Number(workspaceId)};

        const {sourceSha256} = readStructuredResult<AppI>(await mcpClient.callTool('getApp', toolArguments));

        await page.goto(`/app-viewer.html?instance=${instanceId}&mode=preview`);

        await expect(page.frameLocator('iframe').getByRole('heading', {name: 'First text'})).toBeVisible();

        await page.getByRole('button', {name: 'Stop'}).click();

        readStructuredResult<SavedSourceI>(
            await mcpClient.callTool('saveAppSource', {
                ...toolArguments,
                expectedSha256: sourceSha256,
                source: SECOND_SOURCE,
            })
        );

        await page.waitForTimeout(7000);

        await expect(page.getByText('You stopped the app.')).toBeVisible();

        await page.getByRole('button', {name: 'Start again'}).click();

        await expect(page.frameLocator('iframe').getByRole('heading', {name: 'Second text'})).toBeVisible();
    });
});
