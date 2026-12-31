import {type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest} from '../../fixtures/byteChefApp';
import {createDataTable, dropDataTables, importDataTableRows} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';

const test = mergeTests(loginTest(), byteChefAppTest);

const SOURCE = `import {useTable} from '@bytechef/app';

export default function App() {
    const {rows} = useTable('requests');

    return <ul>{rows.map((row: any) => <li key={row.id}>{row.title}</li>)}</ul>;
}
`;

interface AppI {
    needsAccepted: boolean;
    needsSha256: string;
    planSha256: string;
    preview: {address: string};
    wantedNeeds: {agents: unknown[]; tables: unknown[]; workflows: unknown[]};
}

interface ProposedAppI {
    appId: number;
    waitsForPerson: boolean;
}

async function openNeedsTab(page: Page, projectId: number, appId: number): Promise<void> {
    await page.goto(`/automation/projects/${projectId}/apps/${appId}`);

    await page.getByRole('tab', {name: 'Needs'}).click();
}

test.describe('Create an app that ByteChef runs over MCP', () => {
    test('uses proposed needs only after the person accepted them, and drops a discarded proposal', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createProjectForApps,
        request,
        workspaceId,
    }) => {
        test.setTimeout(120000);

        const suffix = getRandomString().slice(0, 8);

        const appName = `e2e_mcp_needs_${suffix}`;
        const tableName = `e2e_requests_${suffix}`;

        cleanUpAfterwards('drop the data table', () => dropDataTables(adminApi, workspaceId, tableName));

        const dataTableId = await createDataTable(adminApi, workspaceId, tableName, [{name: 'title', type: 'STRING'}]);

        await importDataTableRows(adminApi, dataTableId, ['title', 'New laptop']);

        const project = await createProjectForApps(appName);

        const apiKeyName = `e2e_app_needs_${suffix}`;

        cleanUpAfterwards('delete the API key', () => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const callTool = (name: string, toolArguments: Record<string, unknown>) =>
            mcpClient.callTool(name, {
                environment: 'DEVELOPMENT',
                workspaceId: Number(workspaceId),
                ...toolArguments,
            });

        const {appId, waitsForPerson} = readStructuredResult<ProposedAppI>(
            await callTool('createApp', {
                name: appName,
                projectId: project.id,
                tables: [
                    {
                        columns: ['title'],
                        dataTableId: Number(dataTableId),
                        key: 'requests',
                        operations: ['READ'],
                        writableColumns: [],
                    },
                ],
            })
        );

        expect(waitsForPerson).toBe(true);

        const earlySave = await callTool('saveAppSource', {appId, source: SOURCE});

        expect(toolResultText(earlySave)).toContain('Ask the person to decide about the proposed needs first.');

        await page.goto(`/automation/projects/${project.id}/apps/${appId}`);

        const proposal = page.getByRole('region', {name: 'Proposed needs'});

        await expect(proposal).toContainText('Proposed over MCP by');

        await proposal.getByRole('button', {name: 'Review needs'}).click();

        await expect(proposal.getByRole('button', {name: 'Discard proposal'})).toBeVisible();

        await page.getByRole('button', {name: 'Save and accept needs'}).click();

        await expect(page.getByText('The needs are saved and accepted.')).toBeVisible();
        await expect(proposal).toBeHidden();

        readStructuredResult(await callTool('saveAppSource', {appId, source: SOURCE}));

        const app = readStructuredResult<AppI>(await callTool('getApp', {appId}));

        expect(app.needsAccepted).toBe(true);

        await page.goto(app.preview.address.slice(app.preview.address.indexOf('/app-viewer.html')));

        await expect(page.frameLocator('iframe').getByText('New laptop')).toBeVisible();

        readStructuredResult(
            await callTool('proposeAppNeeds', {
                agents: app.wantedNeeds.agents,
                appId,
                expectedNeedsSha256: app.needsSha256,
                expectedPlanSha256: app.planSha256,
                tables: [],
                workflows: app.wantedNeeds.workflows,
            })
        );

        await openNeedsTab(page, project.id, appId);

        await expect(page.getByRole('region', {name: 'What saving accepts'})).toContainText('requests');

        await proposal.getByRole('button', {name: 'Discard proposal'}).click();

        await page
            .getByRole('alertdialog', {name: 'Discard proposal?'})
            .getByRole('button', {exact: true, name: 'Discard'})
            .click();

        await expect(page.getByText('The proposal was discarded.')).toBeVisible();

        const appAfterDiscard = readStructuredResult<AppI>(await callTool('getApp', {appId}));

        expect(appAfterDiscard.needsAccepted).toBe(true);
        expect(appAfterDiscard.needsSha256).toBe(app.needsSha256);
    });
});
